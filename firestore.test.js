const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_requester_1";
const BOB_UID = "bob_bidder_2";
const CAROL_UID = "carol_bidder_3";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function makePublicProfile(uid, name, created = pastDate(5000)) {
  return {
    userId: uid,
    displayName: name,
    bio: "Verified neighbor ready to help.",
    skills: ["Catering", "Cleaning"],
    cityArea: "Indiranagar",
    trustScore: 75,
    ratingSum: 0,
    reviewCount: 0,
    completedJobs: 0,
    postedJobs: 0,
    verifiedGoogle: true,
    createdAt: created,
    updatedAt: created,
  };
}

function makeBounty(requesterId, created = pastDate(5000)) {
  return {
    requesterId,
    requesterName: "Alice",
    requesterTrustScore: 82.5,
    title: "Need 2 catering servers for event",
    description: "Serve lunch for 80 guests at community hall",
    category: "CATERING",
    budgetAmount: 1200,
    slotsTotal: 2,
    slotsFilled: 0,
    scheduledSlot: "Today, 4:00 PM - 8:00 PM",
    areaName: "Indiranagar, 2nd Stage",
    latitude: 12.9784,
    longitude: 77.6408,
    status: "OPEN",
    bidCount: 0,
    lowestBidAmount: 0,
    acceptedBidderIds: [],
    acceptedBidIds: [],
    startOtp: "",
    finishOtp: "",
    workPhase: "NOT_STARTED",
    startOtpVerified: false,
    finishOtpVerified: false,
    agreedAmount: 0,
    paymentMethod: "UPI",
    paymentStatus: "UNFUNDED",
    advanceAmount: 0,
    paymentReference: "",
    createdAt: created,
    updatedAt: created,
  };
}

function makeBid(bountyId, requesterId, bidderId, bidAmount, created = pastDate(3000)) {
  return {
    bountyId,
    bountyTitle: "Need 2 catering servers for event",
    bountyCategory: "CATERING",
    bountyBudget: 1200,
    requesterId,
    bidderId,
    bidderName: "Bob",
    bidderTrustScore: 88.0,
    bidderCompletedJobs: 6,
    bidderRatingAvg: 4.8,
    bidderArea: "Domlur",
    bidderLatitude: 12.9609,
    bidderLongitude: 77.6387,
    bidAmount,
    pitch: "Experienced catering server, neat uniform ready.",
    availabilityNote: "Can arrive 20 mins early",
    status: "PENDING",
    createdAt: created,
    updatedAt: created,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("bounties").where("status", "==", "OPEN").get());
  await assertFails(unauthDb.collection("publicProfiles").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("bids").where("bidderId", "==", BOB_UID).get());
  await assertFails(unauthDb.collection("reviews").where("workerId", "==", BOB_UID).get());
});

test("PublicProfile & UserAccount PII isolation + trust score tamper protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  // Alice creates valid public profile (trustScore == 75) & private account
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set(makePublicProfile(ALICE_UID, "Alice", ts))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      preferredRadiusKm: 15,
      lastAreaName: "Indiranagar",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can read Alice's public trust profile (no PII), but CANNOT read Alice's private /users doc
  await assertSucceeds(bobDb.collection("publicProfiles").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("publicProfiles").get());

  // Trust score spoofing on signup (e.g., setting 100) must fail
  await assertFails(
    bobDb.collection("publicProfiles").doc(BOB_UID).set({
      ...makePublicProfile(BOB_UID, "Bob", ts),
      trustScore: 100,
    })
  );

  // Owner cannot inflate own trustScore or completedJobs
  await assertFails(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      trustScore: 99,
      updatedAt: pastDate(1000),
    })
  );

  // Owner CAN update bio/skills/cityArea
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      bio: "Updated bio",
      cityArea: "Koramangala",
      updatedAt: pastDate(1000),
    })
  );

  // Shadow field injection must fail
  await assertFails(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
});

test("Full reverse-auction lifecycle: post bounty -> lower bids -> select winner -> complete -> review boosts trust", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(10000);

  // Create profiles
  await assertSucceeds(aliceDb.collection("publicProfiles").doc(ALICE_UID).set(makePublicProfile(ALICE_UID, "Alice", ts)));
  await assertSucceeds(bobDb.collection("publicProfiles").doc(BOB_UID).set(makePublicProfile(BOB_UID, "Bob", ts)));

  // Alice creates a 1-slot bounty for ₹1200
  const bountyId = "bounty_catering_1";
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).set({
      ...makeBounty(ALICE_UID, ts),
      slotsTotal: 1,
    })
  );

  // Unfiltered bounties list fails; status == OPEN & requesterId == ALICE_UID succeed
  await assertFails(bobDb.collection("bounties").get());
  await assertSucceeds(bobDb.collection("bounties").where("status", "==", "OPEN").get());
  await assertSucceeds(aliceDb.collection("bounties").where("requesterId", "==", ALICE_UID).get());

  // Alice cannot self-bid on her own bounty
  await assertFails(
    aliceDb.collection("bids").doc(`${bountyId}_${ALICE_UID}`).set(
      makeBid(bountyId, ALICE_UID, ALICE_UID, 1100, pastDate(4000))
    )
  );

  // Bob cannot bid above the ₹1200 budget
  await assertFails(
    bobDb.collection("bids").doc(`${bountyId}_${BOB_UID}`).set(
      makeBid(bountyId, ALICE_UID, BOB_UID, 1500, pastDate(4000))
    )
  );

  // Bob places competitive ₹1000 bid atomically with bounty bidCount/lowestBidAmount update
  const bobBidId = `${bountyId}_${BOB_UID}`;
  const bidBatch = bobDb.batch();
  bidBatch.set(
    bobDb.collection("bids").doc(bobBidId),
    makeBid(bountyId, ALICE_UID, BOB_UID, 1000, pastDate(4000))
  );
  bidBatch.update(bobDb.collection("bounties").doc(bountyId), {
    bidCount: 1,
    lowestBidAmount: 1000,
    updatedAt: pastDate(4000),
  });
  await assertSucceeds(bidBatch.commit());

  // Carol cannot snoop on Bob's bid; Alice & Bob can query their own scoped bids
  await assertFails(carolDb.collection("bids").doc(bobBidId).get());
  await assertFails(carolDb.collection("bids").get());
  await assertSucceeds(aliceDb.collection("bids").where("requesterId", "==", ALICE_UID).get());
  await assertSucceeds(bobDb.collection("bids").where("bidderId", "==", BOB_UID).get());

  // Alice accepts Bob's bid atomically (fills 1/1 slot -> status ASSIGNED)
  const acceptBatch = aliceDb.batch();
  acceptBatch.update(aliceDb.collection("bids").doc(bobBidId), {
    status: "ACCEPTED",
    updatedAt: pastDate(3000),
  });
  acceptBatch.update(aliceDb.collection("bounties").doc(bountyId), {
    acceptedBidderIds: [BOB_UID],
    acceptedBidIds: [bobBidId],
    slotsFilled: 1,
    status: "ASSIGNED",
    updatedAt: pastDate(3000),
  });
  await assertSucceeds(acceptBatch.commit());

  // Bob can now query his assigned bounties via array-contains
  await assertSucceeds(
    bobDb.collection("bounties").where("acceptedBidderIds", "array-contains", BOB_UID).get()
  );

  // Alice marks bounty COMPLETED
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).update({
      status: "COMPLETED",
      updatedAt: pastDate(2000),
    })
  );

  // Terminal state lock: once COMPLETED, bounty cannot be mutated
  await assertFails(
    aliceDb.collection("bounties").doc(bountyId).update({
      status: "CANCELLED",
      updatedAt: pastDate(1000),
    })
  );

  // Alice atomically submits a 5-star review AND updates Bob's trustScore/completedJobs
  const reviewId = `${bountyId}_${BOB_UID}`;
  const reviewBatch = aliceDb.batch();
  reviewBatch.set(aliceDb.collection("reviews").doc(reviewId), {
    bountyId,
    bountyTitle: "Need 2 catering servers for event",
    reviewerId: ALICE_UID,
    reviewerName: "Alice",
    workerId: BOB_UID,
    rating: 5,
    comment: "Arrived early and served guests wonderfully!",
    tags: ["Punctual", "Reliable"],
    createdAt: pastDate(1000),
  });
  reviewBatch.update(aliceDb.collection("publicProfiles").doc(BOB_UID), {
    ratingSum: 5,
    reviewCount: 1,
    completedJobs: 1,
    trustScore: 91,
    lastReviewId: reviewId,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(reviewBatch.commit());

  // Reviews are immutable and scoped to worker/reviewer
  await assertFails(aliceDb.collection("reviews").doc(reviewId).delete());
  await assertSucceeds(bobDb.collection("reviews").where("workerId", "==", BOB_UID).get());
  await assertFails(carolDb.collection("reviews").doc(reviewId).get());
});

test("Rejects future tampered timestamps and @DocumentId id field injection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const future = new Date(Date.now() + 60000);

  await assertFails(
    aliceDb.collection("bounties").doc("bounty_future").set(makeBounty(ALICE_UID, future))
  );

  await assertFails(
    aliceDb.collection("bounties").doc("bounty_id_inject").set({
      id: "bounty_id_inject",
      ...makeBounty(ALICE_UID, pastDate(5000)),
    })
  );
});

test("Notifications: recipient-only read/mark-read, valid sender create, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(5000);

  const bountyId = "bounty_notif_1";
  await assertSucceeds(aliceDb.collection("bounties").doc(bountyId).set(makeBounty(ALICE_UID, ts)));

  // Bob sends a NEW_BID notification to Alice
  const notifId = "notif_1";
  await assertSucceeds(
    bobDb.collection("notifications").doc(notifId).set({
      recipientId: ALICE_UID,
      senderId: BOB_UID,
      senderName: "Bob",
      type: "NEW_BID",
      title: "New Bid ₹1,000",
      body: "Bob offered ₹1,000 for your catering request",
      bountyId,
      read: false,
      createdAt: pastDate(2000),
    })
  );

  // Alice can list her own notifications and mark read; Bob/Carol cannot read or unfiltered list
  await assertSucceeds(aliceDb.collection("notifications").where("recipientId", "==", ALICE_UID).get());
  await assertFails(carolDb.collection("notifications").doc(notifId).get());
  await assertFails(bobDb.collection("notifications").get());

  // Alice marks read (allowed), cannot alter title/body
  await assertSucceeds(aliceDb.collection("notifications").doc(notifId).update({ read: true }));
  await assertFails(
    aliceDb.collection("notifications").doc(notifId).update({ title: "Tampered", read: true })
  );
});

test("Quick Chat messages: 2-party participant isolation and immutable history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(5000);

  const bountyId = "bounty_chat_1";
  await assertSucceeds(aliceDb.collection("bounties").doc(bountyId).set(makeBounty(ALICE_UID, ts)));

  // Bob messages Alice about bounty_chat_1
  const msgId = "msg_1";
  await assertSucceeds(
    bobDb.collection("messages").doc(msgId).set({
      threadKey: `${bountyId}_${BOB_UID}`,
      bountyId,
      bountyTitle: "Need 2 catering servers for event",
      requesterId: ALICE_UID,
      bidderId: BOB_UID,
      participants: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "Bob",
      text: "I am nearby and can arrive in 15 mins!",
      createdAt: pastDate(2000),
    })
  );

  // Alice and Bob can query their own participant messages; Carol cannot snoop or list unfiltered
  await assertSucceeds(aliceDb.collection("messages").where("participants", "array-contains", ALICE_UID).get());
  await assertSucceeds(bobDb.collection("messages").where("participants", "array-contains", BOB_UID).get());
  await assertFails(carolDb.collection("messages").doc(msgId).get());
  await assertFails(carolDb.collection("messages").get());

  // Messages are immutable
  await assertFails(bobDb.collection("messages").doc(msgId).update({ text: "Edited" }));
  await assertFails(bobDb.collection("messages").doc(msgId).delete());
});

test("4-Digit OTP Start/Finish Handshake & Milestone/Escrow Payment Tracking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(10000);

  const bountyId = "bounty_otp_escrow_1";
  const bobBidId = `${bountyId}_${BOB_UID}`;

  // Alice creates a 1-slot bounty with initial OTP & payment fields
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).set({
      ...makeBounty(ALICE_UID, ts),
      slotsTotal: 1,
      startOtp: "",
      finishOtp: "",
      workPhase: "NOT_STARTED",
      startOtpVerified: false,
      finishOtpVerified: false,
      agreedAmount: 0,
      paymentMethod: "UPI",
      paymentStatus: "UNFUNDED",
      advanceAmount: 0,
      paymentReference: "",
    })
  );

  // Bob bids ₹1000
  const bidBatch = bobDb.batch();
  bidBatch.set(bobDb.collection("bids").doc(bobBidId), makeBid(bountyId, ALICE_UID, BOB_UID, 1000, pastDate(5000)));
  bidBatch.update(bobDb.collection("bounties").doc(bountyId), {
    bidCount: 1,
    lowestBidAmount: 1000,
    updatedAt: pastDate(5000),
  });
  await assertSucceeds(bidBatch.commit());

  // Alice accepts Bob's bid -> generates 4-digit Start & Finish OTPs and sets agreedAmount = 1000
  const acceptBatch = aliceDb.batch();
  acceptBatch.update(aliceDb.collection("bids").doc(bobBidId), {
    status: "ACCEPTED",
    updatedAt: pastDate(4000),
  });
  acceptBatch.update(aliceDb.collection("bounties").doc(bountyId), {
    acceptedBidderIds: [BOB_UID],
    acceptedBidIds: [bobBidId],
    slotsFilled: 1,
    status: "ASSIGNED",
    startOtp: "4829",
    finishOtp: "7315",
    workPhase: "NOT_STARTED",
    startOtpVerified: false,
    finishOtpVerified: false,
    agreedAmount: 1000,
    updatedAt: pastDate(4000),
  });
  await assertSucceeds(acceptBatch.commit());

  // Carol (not accepted) CANNOT verify Start OTP
  await assertFails(
    carolDb.collection("bounties").doc(bountyId).update({
      workPhase: "IN_PROGRESS",
      startOtpVerified: true,
      updatedAt: pastDate(3500),
    })
  );

  // Bob CANNOT skip directly to Finish OTP before Start OTP is verified
  await assertFails(
    bobDb.collection("bounties").doc(bountyId).update({
      workPhase: "FINISHED",
      finishOtpVerified: true,
      status: "COMPLETED",
      updatedAt: pastDate(3400),
    })
  );

  // Alice locks Escrow Commitment (UPI)
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).update({
      paymentMethod: "UPI",
      paymentStatus: "ESCROW_HELD",
      advanceAmount: 300,
      paymentReference: "ESCROW-LOCKED",
      updatedAt: pastDate(3300),
    })
  );

  // Bob verifies Start OTP -> IN_PROGRESS
  await assertSucceeds(
    bobDb.collection("bounties").doc(bountyId).update({
      workPhase: "IN_PROGRESS",
      startOtpVerified: true,
      updatedAt: pastDate(3000),
    })
  );

  // Alice pays Advance Milestone (₹300)
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).update({
      paymentMethod: "UPI",
      paymentStatus: "ADVANCE_PAID",
      advanceAmount: 300,
      paymentReference: "UPI-ADV-300",
      updatedAt: pastDate(2600),
    })
  );

  // Bob verifies Finish OTP -> FINISHED & COMPLETED
  await assertSucceeds(
    bobDb.collection("bounties").doc(bountyId).update({
      workPhase: "FINISHED",
      finishOtpVerified: true,
      status: "COMPLETED",
      updatedAt: pastDate(2200),
    })
  );

  // Bob CANNOT confirm payment before Alice releases it
  await assertFails(
    bobDb.collection("bounties").doc(bountyId).update({
      paymentStatus: "CONFIRMED",
      updatedAt: pastDate(2000),
    })
  );

  // Alice releases full payment even after COMPLETED
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).update({
      paymentMethod: "UPI",
      paymentStatus: "RELEASED",
      advanceAmount: 300,
      paymentReference: "UPI-FULL-998811",
      updatedAt: pastDate(1800),
    })
  );

  // Bob confirms full payment receipt -> CONFIRMED
  await assertSucceeds(
    bobDb.collection("bounties").doc(bountyId).update({
      paymentStatus: "CONFIRMED",
      updatedAt: pastDate(1400),
    })
  );

  // Once CONFIRMED, payment record is permanently locked
  await assertFails(
    aliceDb.collection("bounties").doc(bountyId).update({
      paymentStatus: "ESCROW_HELD",
      updatedAt: pastDate(1000),
    })
  );
});

test("Kotlin placeBid exact flow: pre-bid get() on non-existent bid + multi-bidder + revise + withdraw", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(10000);

  const bountyId = "bounty_multibid_1";
  await assertSucceeds(aliceDb.collection("bounties").doc(bountyId).set(makeBounty(ALICE_UID, ts)));

  // Exact Kotlin placeBid step 1: check non-existent bidRef.get() + fresh bountyRef.get()
  const bobBidId = `${bountyId}_${BOB_UID}`;
  const bobExistingSnap = await assertSucceeds(bobDb.collection("bids").doc(bobBidId).get());
  if (bobExistingSnap.exists) throw new Error("Expected Bob's bid to not exist yet");
  await assertSucceeds(bobDb.collection("bounties").doc(bountyId).get());

  // Bob places ₹1000 bid + increments bidCount + sets lowestBidAmount + sends NEW_BID notification
  const bobBatch = bobDb.batch();
  bobBatch.set(bobDb.collection("bids").doc(bobBidId), makeBid(bountyId, ALICE_UID, BOB_UID, 1000, pastDate(5000)));
  bobBatch.update(bobDb.collection("bounties").doc(bountyId), {
    bidCount: 1,
    lowestBidAmount: 1000,
    updatedAt: pastDate(5000),
  });
  bobBatch.set(bobDb.collection("notifications").doc("notif_bob_bid"), {
    recipientId: ALICE_UID,
    senderId: BOB_UID,
    senderName: "Bob",
    type: "NEW_BID",
    title: "New Bid ₹1,000",
    body: "Bob bid ₹1,000",
    bountyId,
    read: false,
    createdAt: pastDate(5000),
  });
  await assertSucceeds(bobBatch.commit());

  // Carol checks her own non-existent bid, still CANNOT read Bob's existing bid
  const carolBidId = `${bountyId}_${CAROL_UID}`;
  await assertSucceeds(carolDb.collection("bids").doc(carolBidId).get());
  await assertFails(carolDb.collection("bids").doc(bobBidId).get());

  // Carol bids ₹1100 (higher than Bob's ₹1000, so lowestBidAmount stays 1000)
  const carolBatch = carolDb.batch();
  carolBatch.set(carolDb.collection("bids").doc(carolBidId), makeBid(bountyId, ALICE_UID, CAROL_UID, 1100, pastDate(4000)));
  carolBatch.update(carolDb.collection("bounties").doc(bountyId), {
    bidCount: 2,
    lowestBidAmount: 1000,
    updatedAt: pastDate(4000),
  });
  await assertSucceeds(carolBatch.commit());

  // Carol revises her bid LOWER to ₹900 -> updates both bid and bounty lowestBidAmount
  const reviseBatch = carolDb.batch();
  reviseBatch.update(carolDb.collection("bids").doc(carolBidId), {
    bidAmount: 900,
    pitch: "Lowered my offer to ₹900!",
    availabilityNote: "Ready immediately",
    updatedAt: pastDate(3000),
  });
  reviseBatch.update(carolDb.collection("bounties").doc(bountyId), {
    lowestBidAmount: 900,
    updatedAt: pastDate(3000),
  });
  await assertSucceeds(reviseBatch.commit());

  // Non-lowest bidder (Bob at ₹1000) CANNOT inflate bounty lowestBidAmount to ₹1150
  const badBobBatch = bobDb.batch();
  badBobBatch.update(bobDb.collection("bids").doc(bobBidId), {
    bidAmount: 1150,
    updatedAt: pastDate(2800),
  });
  badBobBatch.update(bobDb.collection("bounties").doc(bountyId), {
    lowestBidAmount: 1150,
    updatedAt: pastDate(2800),
  });
  await assertFails(badBobBatch.commit());

  // Current lowest bidder (Carol at ₹900) RAISES her bid to ₹1150 -> bounty lowestBidAmount updates atomically
  const raiseBatch = carolDb.batch();
  raiseBatch.update(carolDb.collection("bids").doc(carolBidId), {
    bidAmount: 1150,
    pitch: "Updated scope to ₹1150",
    availabilityNote: "Ready today",
    updatedAt: pastDate(2600),
  });
  raiseBatch.update(carolDb.collection("bounties").doc(bountyId), {
    lowestBidAmount: 1150,
    updatedAt: pastDate(2600),
  });
  await assertSucceeds(raiseBatch.commit());

  // Requester (Alice) reconciles lowestBidAmount down to Bob's active ₹1000 bid
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).update({
      lowestBidAmount: 1000,
      updatedAt: pastDate(2400),
    })
  );

  // Bob withdraws his pending bid
  await assertSucceeds(
    bobDb.collection("bids").doc(bobBidId).update({
      status: "WITHDRAWN",
      updatedAt: pastDate(2000),
    })
  );
});

test("Bounty cancellation updates status to CANCELLED and blocks further bids/mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(8000);

  const bountyId = "bounty_cancel_1";
  await assertSucceeds(aliceDb.collection("bounties").doc(bountyId).set(makeBounty(ALICE_UID, ts)));

  // Non-owner Bob cannot cancel Alice's bounty
  await assertFails(
    bobDb.collection("bounties").doc(bountyId).update({
      status: "CANCELLED",
      updatedAt: pastDate(4000),
    })
  );

  // Alice cancels her OPEN bounty
  await assertSucceeds(
    aliceDb.collection("bounties").doc(bountyId).update({
      status: "CANCELLED",
      updatedAt: pastDate(3000),
    })
  );

  // Alice can still query her posted bounties and see status == CANCELLED
  const myPosts = await assertSucceeds(
    aliceDb.collection("bounties").where("requesterId", "==", ALICE_UID).get()
  );
  if (myPosts.size !== 1 || myPosts.docs[0].data().status !== "CANCELLED") {
    throw new Error("Expected cancelled bounty to appear in requester's posts with status CANCELLED");
  }

  // Bob CANNOT place a bid on a CANCELLED bounty
  await assertFails(
    bobDb.collection("bids").doc(`${bountyId}_${BOB_UID}`).set(
      makeBid(bountyId, ALICE_UID, BOB_UID, 1000, pastDate(2000))
    )
  );

  // Cancelled bounty is locked against reopening
  await assertFails(
    aliceDb.collection("bounties").doc(bountyId).update({
      status: "OPEN",
      updatedAt: pastDate(1000),
    })
  );
});

test("Chat message notification batch mark-read clears unread chat badge cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(8000);

  const bountyId = "bounty_chat_read_1";
  await assertSucceeds(aliceDb.collection("bounties").doc(bountyId).set(makeBounty(ALICE_UID, ts)));

  // Bob sends two quick messages to Alice, each creating an unread NEW_MESSAGE notification
  for (let i = 1; i <= 2; i++) {
    const batch = bobDb.batch();
    batch.set(bobDb.collection("messages").doc(`msg_${i}`), {
      threadKey: `${bountyId}_${BOB_UID}`,
      bountyId,
      bountyTitle: "Need 2 catering servers for event",
      requesterId: ALICE_UID,
      bidderId: BOB_UID,
      participants: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "Bob",
      text: `Message ${i}`,
      createdAt: pastDate(4000 - i * 500),
    });
    batch.set(bobDb.collection("notifications").doc(`notif_chat_${i}`), {
      recipientId: ALICE_UID,
      senderId: BOB_UID,
      senderName: "Bob",
      type: "NEW_MESSAGE",
      title: "Message from Bob",
      body: `Message ${i}`,
      bountyId,
      read: false,
      createdAt: pastDate(4000 - i * 500),
    });
    await assertSucceeds(batch.commit());
  }

  // Alice opens the chat -> batch marks both NEW_MESSAGE notifications as read: true
  const readBatch = aliceDb.batch();
  readBatch.update(aliceDb.collection("notifications").doc("notif_chat_1"), { read: true });
  readBatch.update(aliceDb.collection("notifications").doc("notif_chat_2"), { read: true });
  await assertSucceeds(readBatch.commit());

  // Verify unread chat notifications count for Alice is now 0
  const notifs = await assertSucceeds(
    aliceDb.collection("notifications").where("recipientId", "==", ALICE_UID).get()
  );
  const unreadChat = notifs.docs.filter((d) => !d.data().read && d.data().type === "NEW_MESSAGE");
  if (unreadChat.length !== 0) {
    throw new Error(`Expected 0 unread chat notifications, got ${unreadChat.length}`);
  }
});

test("AppConfig: signed-in user can get appConfig/android; unauthenticated and all client writes/lists are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("appConfig").doc("android").set({
      latestVersionCode: 2,
      latestVersionName: "1.1",
      minSupportedVersionCode: 1,
      forceUpdate: false,
      title: "Update Available",
      releaseNotes: "Simpler payment page and improved contrast.",
      downloadUrl: "https://example.com/nearbid-v1.1.apk",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const anonDb = testEnv.unauthenticatedContext().firestore();

  // Signed-in user can get single doc
  await assertSucceeds(aliceDb.collection("appConfig").doc("android").get());
  // Unauthenticated read denied
  await assertFails(anonDb.collection("appConfig").doc("android").get());
  // Collection list denied
  await assertFails(aliceDb.collection("appConfig").get());
  // Client create/update/delete denied
  await assertFails(
    aliceDb.collection("appConfig").doc("android").update({ latestVersionCode: 99 })
  );
  await assertFails(
    aliceDb.collection("appConfig").doc("other").set({ latestVersionCode: 2 })
  );
  await assertFails(aliceDb.collection("appConfig").doc("android").delete());
});

test("Bidirectional reviews: accepted worker rates task creator separately from work rating", async () => {
  const bountyId = "bounty_creator_review_1";
  const created = pastDate(10000);
  const now = pastDate(1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("publicProfiles").doc(ALICE_UID).set({
      ...makePublicProfile(ALICE_UID, "Alice", created),
      ratingSum: 10.0,
      reviewCount: 2,
      completedJobs: 2,
      postedJobs: 1,
      trustScore: 92.0,
      creatorRatingSum: 0.0,
      creatorReviewCount: 0,
      creatorTrustScore: 75.0,
      lastReviewId: "",
    });
    await db.collection("publicProfiles").doc(BOB_UID).set({
      ...makePublicProfile(BOB_UID, "Bob", created),
      completedJobs: 1,
      creatorRatingSum: 0.0,
      creatorReviewCount: 0,
      creatorTrustScore: 75.0,
      lastReviewId: "",
    });
    await db.collection("bounties").doc(bountyId).set({
      ...makeBounty(ALICE_UID, created),
      requesterRatingAvg: 0.0,
      requesterReviewCount: 0,
      title: "Deep kitchen cleanup",
      description: "Clean kitchen counters and stove",
      category: "CLEANING",
      budgetAmount: 800,
      lowestBidAmount: 700,
      bidCount: 1,
      slotsTotal: 1,
      slotsFilled: 1,
      acceptedBidderIds: [BOB_UID],
      status: "COMPLETED",
      workPhase: "FINISHED",
      agreedAmount: 700,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const creatorReviewId = `${bountyId}_creator_${BOB_UID}`;

  // Non-accepted user (Carol) cannot rate the task creator
  await assertFails(
    carolDb.collection("reviews").doc(`${bountyId}_creator_${CAROL_UID}`).set({
      bountyId,
      bountyTitle: "Deep kitchen cleanup",
      reviewerId: CAROL_UID,
      reviewerName: "Anonymous",
      workerId: ALICE_UID,
      reviewRole: "CREATOR",
      rating: 5,
      comment: "Unauthorized review",
      tags: [],
      createdAt: now,
    })
  );

  // Accepted worker (Bob) cannot tamper with Alice's WORK rating fields when submitting a CREATOR review
  {
    const badBatch = bobDb.batch();
    badBatch.set(bobDb.collection("reviews").doc(creatorReviewId), {
      bountyId,
      bountyTitle: "Deep kitchen cleanup",
      reviewerId: BOB_UID,
      reviewerName: "Anonymous",
      workerId: ALICE_UID,
      reviewRole: "CREATOR",
      rating: 5,
      comment: "Great instructions",
      tags: ["Clear Instructions"],
      createdAt: now,
    });
    badBatch.update(bobDb.collection("publicProfiles").doc(ALICE_UID), {
      ratingSum: 15.0,
      reviewCount: 3,
      lastReviewId: creatorReviewId,
      updatedAt: now,
    });
    await assertFails(badBatch.commit());
  }

  // Accepted worker (Bob) atomically creates CREATOR review and updates ONLY creator rating fields on Alice's profile
  {
    const goodBatch = bobDb.batch();
    goodBatch.set(bobDb.collection("reviews").doc(creatorReviewId), {
      bountyId,
      bountyTitle: "Deep kitchen cleanup",
      reviewerId: BOB_UID,
      reviewerName: "Anonymous",
      workerId: ALICE_UID,
      reviewRole: "CREATOR",
      rating: 4,
      comment: "Very polite and paid immediately after finish OTP.",
      tags: ["Prompt Payment", "Respectful"],
      createdAt: now,
    });
    goodBatch.update(bobDb.collection("publicProfiles").doc(ALICE_UID), {
      creatorRatingSum: 4.0,
      creatorReviewCount: 1,
      creatorTrustScore: 80.0,
      lastReviewId: creatorReviewId,
      updatedAt: now,
    });
    await assertSucceeds(goodBatch.commit());
  }

  // Verify Alice's Work Rating stayed intact (10.0 / 2) while Creator Rating updated independently (4.0 / 1)
  const aliceSnap = await assertSucceeds(bobDb.collection("publicProfiles").doc(ALICE_UID).get());
  const aliceData = aliceSnap.data();
  if (aliceData.ratingSum !== 10.0 || aliceData.reviewCount !== 2) {
    throw new Error(`Work rating was unexpectedly altered: ${aliceData.ratingSum}/${aliceData.reviewCount}`);
  }
  if (aliceData.creatorRatingSum !== 4.0 || aliceData.creatorReviewCount !== 1) {
    throw new Error(`Creator rating not updated: ${aliceData.creatorRatingSum}/${aliceData.creatorReviewCount}`);
  }

  // Duplicate creator review by Bob is rejected (reviews are immutable)
  await assertFails(
    bobDb.collection("reviews").doc(creatorReviewId).set({
      bountyId,
      bountyTitle: "Deep kitchen cleanup",
      reviewerId: BOB_UID,
      reviewerName: "Anonymous",
      workerId: ALICE_UID,
      reviewRole: "CREATOR",
      rating: 5,
      comment: "Duplicate attempt",
      tags: [],
      createdAt: now,
    })
  );
});




