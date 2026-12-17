const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OFFICIAL_UID = "official_shahroz";
const OFFICIAL_EMAIL = "shahrozmaher01@gmail.com";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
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

// ============================================================================
// 1. Unauthenticated Safety Net
// ============================================================================
test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("rooms").where("status", "==", "ACTIVE").get());
  await assertFails(unauthDb.collection("public_profiles").where("status", "==", "ACTIVE").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("gift_transactions").where("status", "==", "COMPLETED").get());
  await assertFails(unauthDb.collection("home_banners").where("isEnabled", "==", true).get());
  await assertFails(
    unauthDb.collection("rooms").doc("room_unauth").set({
      roomNumber: 842504,
      title: "Unauth Room",
      ownerId: ALICE_UID,
      ownerLivoId: 10000001,
      ownerName: "Alice",
      category: "CHAT",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 0,
      occupiedSeatsCount: 0,
      lastHeartbeatAt: Date.now(),
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

// ============================================================================
// 2. PII Isolation, Users, Public Profiles & Official Owner Bootstrap
// ============================================================================
test("Users & Public Profiles: PII isolation, role escalation prevention & email spoofing check", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", { email: OFFICIAL_EMAIL, email_verified: false }).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();

  const ts = pastDate(10000);

  // Alice creates her own private user account & public profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      livoId: 10002001,
      email: "alice@example.com",
      nickname: "AliceVoice",
      avatarUrl: "https://example.com/a.jpg",
      role: "USER",
      level: 1,
      experiencePoints: 0,
      wealthScore: 0,
      charmScore: 0,
      followersCount: 0,
      followingCount: 0,
      visitorsCount: 0,
      isOnline: true,
      isBanned: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      livoId: 10002001,
      nickname: "AliceVoice",
      avatarUrl: "https://example.com/a.jpg",
      role: "USER",
      level: 1,
      status: "ACTIVE",
      isOnline: true,
      isBanned: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice cannot self-escalate role to OFFICIAL or SUPER_ADMIN
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "OFFICIAL",
      updatedAt: pastDate(1000),
    })
  );

  // Alice cannot create an account with future timestamp
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      livoId: 10001002,
      email: "bob@example.com",
      nickname: "BobFuture",
      role: "USER",
      level: 1,
      createdAt: futureDate(),
      updatedAt: futureDate(),
    })
  );

  // Bob cannot read Alice's private PII document
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  // Bob CAN read Alice's non-PII public profile and query ACTIVE public profiles
  await assertSucceeds(bobDb.collection("public_profiles").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("public_profiles").where("status", "==", "ACTIVE").get());
  // Unfiltered list on users or public_profiles fails for non-official
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("public_profiles").get());

  // Spoofed official email with email_verified=false cannot bootstrap admin grant
  await assertFails(
    spoofedDb.collection("admins").doc("spoof_uid").set({
      userId: "spoof_uid",
      role: "OFFICIAL",
      hierarchyLevel: 1,
      email: OFFICIAL_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Verified Official Owner CAN bootstrap admin grant and create OFFICIAL user doc
  await assertSucceeds(
    officialDb.collection("admins").doc(OFFICIAL_UID).set({
      userId: OFFICIAL_UID,
      role: "OFFICIAL",
      hierarchyLevel: 1,
      email: OFFICIAL_EMAIL,
      grantedBy: "SYSTEM",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("users").doc(OFFICIAL_UID).set({
      userId: OFFICIAL_UID,
      livoId: 10000001,
      email: OFFICIAL_EMAIL,
      nickname: "SHAHROZ",
      role: "OFFICIAL",
      level: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

// ============================================================================
// 3. Wallet, Ledger Transactions & Notifications
// ============================================================================
test("Wallet & Ledger: owner-scoped access and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet").doc("primary").set({
      userId: ALICE_UID,
      balance: 800000,
      diamondBalance: 0,
      totalRecharged: 800000,
      totalSpent: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet").doc("primary").update({
      balance: 799000,
      totalSpent: 1000,
      updatedAt: pastDate(1000),
    })
  );

  // Reject negative wallet balance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet").doc("primary").update({
      balance: -10,
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot read or modify Alice's wallet
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wallet").doc("primary").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("coin_transactions").get());

  // Alice can list her own subcollections without filter
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("coin_transactions").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notifications").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("claimed_gifts").get());
});

// ============================================================================
// 4. Voice Rooms, Seats, Participants & Messages
// ============================================================================
test("Voice Rooms: create, seat management, participant presence, messages, and lifecycle", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);
  const roomId = "room_sherry_01";

  // Owner Alice creates active room (NO ghost `id` field)
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).set({
      roomNumber: 842504,
      title: "Sherry Lounge",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      ownerAvatar: "https://example.com/a.jpg",
      coverUrl: "https://example.com/cover.jpg",
      backgroundUrl: "",
      announcement: "Welcome to Sherry Lounge!",
      category: "CHAT",
      seatCount: 8,
      isLocked: false,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 1,
      occupiedSeatsCount: 1,
      popularityScore: 0,
      roomLevel: 1,
      themeId: "SPACE",
      wallpaperEffect: "STARFIELD",
      seatStyle: "CIRCLE_NEON",
      accessType: "PUBLIC",
      isChatEnabled: true,
      slowModeSeconds: 0,
      chatRestriction: "ALL",
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject create with @DocumentId ghost `id` field
  await assertFails(
    aliceDb.collection("rooms").doc("room_ghost_id").set({
      id: "room_ghost_id",
      roomNumber: 842505,
      title: "Ghost Room",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      category: "CHAT",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 0,
      occupiedSeatsCount: 0,
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query matches Kotlin listener; unfiltered fails
  await assertSucceeds(bobDb.collection("rooms").where("status", "==", "ACTIVE").get());
  await assertFails(bobDb.collection("rooms").get());

  // Owner creates seats 0..1
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("seats").doc("0").set({
      roomId,
      seatIndex: 0,
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceVoice",
      userAvatar: "https://example.com/a.jpg",
      userRole: "USER",
      isLocked: false,
      isMuted: false,
      isSpeaking: false,
      isHostOrModMuted: false,
      lastSpokeAt: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("seats").doc("1").set({
      roomId,
      seatIndex: 1,
      isLocked: false,
      isMuted: false,
      isSpeaking: false,
      isHostOrModMuted: false,
      lastSpokeAt: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob joins as participant and takes seat 1
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("participants").doc(BOB_UID).set({
      roomId,
      userId: BOB_UID,
      userLivoId: 10001002,
      userName: "BobListener",
      userAvatar: "",
      isConnected: true,
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("seats").doc("1").update({
      userId: BOB_UID,
      userLivoId: 10001002,
      userName: "BobListener",
      isMuted: false,
      isSpeaking: false,
      updatedAt: pastDate(1000),
    })
  );

  // Bob sends a chat message
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("messages").doc("msg_1").set({
      roomId,
      senderId: BOB_UID,
      senderName: "BobListener",
      senderAvatar: "",
      senderLivoId: 10001002,
      messageType: "TEXT",
      content: "Hello Livo!",
      isPinned: false,
      isDeleted: false,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot close Alice's room or delete it
  await assertFails(
    bobDb.collection("rooms").doc(roomId).update({
      status: "CLOSED",
      isActive: false,
      updatedAt: pastDate(100),
    })
  );
  await assertFails(bobDb.collection("rooms").doc(roomId).delete());

  // Filtered subcollection queries succeed
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("participants")
      .where("roomId", "==", roomId)
      .where("isConnected", "==", true)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("seats").where("roomId", "==", roomId).get()
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("messages").where("roomId", "==", roomId).get()
  );

  // Owner closes room -> subsequent non-owner seat take or join fails because room is CLOSED
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).update({
      status: "CLOSED",
      isActive: false,
      listenersCount: 0,
      occupiedSeatsCount: 0,
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc(roomId).collection("seats").doc("1").update({
      userId: BOB_UID,
      updatedAt: pastDate(10),
    })
  );
});

// ============================================================================
// 5. Gift Transactions, VIP, CP, Home Banners & Direct Messages
// ============================================================================
test("Gifts, VIP, CP, Home Banners, Conversations, Follows, Panels & Payouts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();
  const ts = pastDate(8000);

  // Gift transaction
  await assertSucceeds(
    aliceDb.collection("gift_transactions").doc("tx_gift_1").set({
      transactionId: "tx_gift_1",
      senderId: ALICE_UID,
      senderName: "AliceVoice",
      receiverId: BOB_UID,
      receiverName: "BobListener",
      roomId: "room_sherry_01",
      giftId: "gift_rose",
      giftName: "Rose",
      count: 2,
      totalCoins: 20,
      diamondReward: 20,
      status: "COMPLETED",
      timestampMillis: Date.now(),
      createdAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("gift_transactions").where("status", "==", "COMPLETED").get());
  await assertFails(bobDb.collection("gift_transactions").get());

  // VIP membership & CP profile
  await assertSucceeds(
    aliceDb.collection("vip_memberships").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userLivoId: 10002001,
      vipLevel: 3,
      status: "ACTIVE",
      startedAtMillis: Date.now() - 10000,
      expiresAtMillis: Date.now() + 86400000 * 30,
      lastPackageDurationDays: 30,
      lastPaidCoins: 280000,
      showEntryAnimation: true,
      showBadgeInRooms: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("vip_memberships").where("status", "==", "ACTIVE").get());

  await assertSucceeds(
    bobDb.collection("cp_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      userLivoId: 10001002,
      userName: "BobListener",
      userAvatar: "",
      totalCpPoints: 1200,
      cpLevel: 2,
      giftCpPoints: 1200,
      luckyGiftCpPoints: 0,
      adminAdjustmentPoints: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("cp_profiles").where("totalCpPoints", ">=", 0).get());

  // Home Banners: regular user denied, Official succeeds, everyone can list enabled banners
  await assertFails(
    aliceDb.collection("home_banners").doc("b1").set({
      title: "Fake Banner",
      badgeText: "VIP",
      actionType: "DETAILS",
      priorityOrder: 1,
      isEnabled: true,
      clickCount: 0,
      impressionCount: 0,
      createdByUserId: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("home_banners").doc("b1").set({
      title: "VIP Royalty",
      subtitle: "Exclusive frames",
      badgeText: "VIP CENTER",
      actionType: "INTERNAL_PAGE",
      targetValue: "vip_center",
      priorityOrder: 1,
      isEnabled: true,
      clickCount: 0,
      impressionCount: 0,
      createdByUserId: OFFICIAL_UID,
      createdByName: "SHAHROZ",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("home_banners").where("isEnabled", "==", true).get());

  // Conversations & Direct Messages: blocked before mutual follow, allowed after BOTH follow edges exist
  const convId = `${ALICE_UID}__${BOB_UID}`;
  // One-way follow (Alice -> Bob only) MUST still fail conversation creation
  await assertSucceeds(
    aliceDb.collection("follows").doc(`${ALICE_UID}__${BOB_UID}`).set({
      followerId: ALICE_UID,
      followingId: BOB_UID,
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("conversations").doc(convId).set({
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceVoice",
      senderAvatar: "",
      receiverId: BOB_UID,
      receiverName: "BobListener",
      receiverAvatar: "",
      lastMessage: "Blocked one-way!",
      lastTimestampMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob follows Alice back -> mutual friends -> conversation + TEXT/IMAGE/VOICE messages succeed
  await assertSucceeds(
    bobDb.collection("follows").doc(`${BOB_UID}__${ALICE_UID}`).set({
      followerId: BOB_UID,
      followingId: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceVoice",
      senderAvatar: "",
      receiverId: BOB_UID,
      receiverName: "BobListener",
      receiverAvatar: "",
      lastMessage: "Hey Bob!",
      lastTimestampMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("pm_1").set({
      conversationId: convId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      content: "Hey Bob!",
      mediaType: "TEXT",
      isRead: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("conversations").where("participantIds", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );

  // Payout requests
  await assertSucceeds(
    bobDb.collection("payout_requests").doc("wd_1").set({
      requestId: "WD-20261206-0001",
      userId: BOB_UID,
      userLivoId: 10001002,
      userName: "BobListener",
      diamondsAmount: 500000,
      payoutUsdAmount: 1.0,
      paymentMethod: "PAYPAL",
      accountDetails: "bob@example.com",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("payout_requests").doc("wd_1").update({
      status: "APPROVED",
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    officialDb.collection("payout_requests").doc("wd_1").update({
      status: "APPROVED",
      adminNote: "Dispatched",
      updatedAt: pastDate(100),
    })
  );

  // Enterprise Panels: Official creates Level 2 Manager panel for Alice; Bob cannot create
  await assertFails(
    bobDb.collection("enterprise_panels").doc("PNL-L2-TEST").set({
      panelId: "PNL-L2-TEST",
      accountId: "ACC-10002001",
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceVoice",
      panelType: "MANAGER",
      hierarchyLevel: 2,
      permissionsCsv: "VIEW",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("enterprise_panels").doc("PNL-L2-TEST").set({
      panelId: "PNL-L2-TEST",
      accountId: "ACC-10002001",
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceVoice",
      parentUserId: OFFICIAL_UID,
      departmentId: "GLOBAL",
      panelType: "MANAGER",
      hierarchyLevel: 2,
      permissionsCsv: "VIEW,CREATE,EDIT",
      status: "ACTIVE",
      coinInventoryLimit: 0,
      createdBy: OFFICIAL_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

// ============================================================================
// 6. Media Assets, Stories, Dynamic Gifts, Room Games & CP Config
// ============================================================================
test("Media Assets, Stories, Dynamic Gifts, Room Game Sessions & CP Configuration", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();
  const ts = pastDate(6000);

  // Chunked media asset creation & read
  await assertSucceeds(
    aliceDb.collection("media_assets").doc("asset_1").set({
      assetId: "asset_1",
      ownerId: ALICE_UID,
      mediaType: "VIDEO",
      mimeType: "video/mp4",
      totalChunks: 1,
      totalBytes: 1024,
      durationSec: 12,
      status: "READY",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("media_assets").doc("asset_1").collection("chunks").doc("0").set({
      assetId: "asset_1",
      index: 0,
      data: "AAAAIGZ0eXBpc29t",
    })
  );
  // Bob can read READY media & chunks, but cannot overwrite Alice's chunk
  await assertSucceeds(bobDb.collection("media_assets").doc("asset_1").collection("chunks").where("assetId", "==", "asset_1").get());
  await assertFails(
    bobDb.collection("media_assets").doc("asset_1").collection("chunks").doc("0").set({
      assetId: "asset_1",
      index: 0,
      data: "HACK",
    })
  );

  // Stories: public/private visibility + interactions + viewsCount update
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_pub").set({
      userId: ALICE_UID,
      userName: "AliceVoice",
      mediaUrl: "livo-media://asset_1",
      mediaAssetId: "asset_1",
      mediaType: "VIDEO",
      caption: "Hello Livo!",
      privacy: "PUBLIC",
      viewsCount: 0,
      reactionsCount: 0,
      isDeleted: false,
      expiresAtMillis: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_priv").set({
      userId: ALICE_UID,
      userName: "AliceVoice",
      mediaUrl: "livo-media://asset_1",
      mediaType: "IMAGE",
      privacy: "PRIVATE",
      viewsCount: 0,
      reactionsCount: 0,
      isDeleted: false,
      expiresAtMillis: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("stories").doc("story_pub").get());
  await assertFails(bobDb.collection("stories").doc("story_priv").get());
  await assertSucceeds(
    bobDb.collection("stories").doc("story_pub").collection("interactions").doc("view_bob").set({
      storyId: "story_pub",
      storyOwnerId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "BobListener",
      interactionType: "VIEW",
      payload: "",
      createdAt: pastDate(1000),
    })
  );

  // Dynamic Gifts: Official manages catalog, non-admin denied
  await assertFails(
    aliceDb.collection("gifts").doc("g_royal").set({
      id: "g_royal",
      name: "Royal Crown",
      categoryId: "vip",
      categoryName: "VIP",
      giftType: "VIP",
      coinPrice: 50000,
      status: "PUBLISHED",
      isAvailable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("gifts").doc("g_royal").set({
      id: "g_royal",
      name: "Royal Crown",
      categoryId: "vip",
      categoryName: "VIP",
      giftType: "VIP",
      coinPrice: 50000,
      status: "PUBLISHED",
      isAvailable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("gifts").where("isAvailable", "==", true).get());

  // Room Game Sessions & CP Configuration
  const roomId = "room_games_01";
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).set({
      roomNumber: 889900,
      title: "Games Party",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      category: "GAMING",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 2,
      occupiedSeatsCount: 2,
      areGamesEnabled: true,
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("game_sessions").doc("sess_1").set({
      sessionId: "sess_1",
      roomId,
      gameId: "dice_showdown",
      gameName: "Dice Showdown",
      hostUserId: ALICE_UID,
      hostUserName: "AliceVoice",
      status: "ACTIVE",
      playersJson: "[]",
      boardStateJson: "{}",
      rewardsDistributed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("game_sessions").where("roomId", "==", roomId).get()
  );
  await assertSucceeds(
    officialDb.collection("cpConfiguration").doc("current").set({
      id: "current",
      isCpEnabled: true,
      maximumLevel: 10,
      coinsPerCpPoint: 1,
      luckyGiftCpMultiplier: 1.5,
      countSelfGifts: false,
      reverseCpOnRefund: true,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("cpConfiguration").doc("current").set({
      id: "current",
      isCpEnabled: false,
      updatedAt: ts,
    })
  );
});

test("Platform Upgrade Security: unauthenticated denied, manager RBAC enforced, HTTPS games & auth PII isolated", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, {
    email: OFFICIAL_EMAIL,
    email_verified: true,
  }).firestore();
  const ts = pastDate(2000);

  // 1. Unauthenticated access rejected across all upgrade collections
  await assertFails(unauthDb.collection("custom_frames").get());
  await assertFails(unauthDb.collection("game_modules").get());
  await assertFails(unauthDb.collection("level_progress").get());
  await assertFails(unauthDb.collection("app_theme_presets").get());
  await assertFails(unauthDb.collection("auth_system_settings").doc("current").get());

  // 2. Regular user denied creating frames, themes, languages, or auth settings
  await assertFails(
    aliceDb.collection("custom_frames").doc("frame_hack").set({
      frameId: "frame_hack",
      name: "Hack Frame",
      category: "VIP",
      coinPrice: 0,
      isFree: true,
      isVipOnly: false,
      minVipLevel: 0,
      durationDays: -1,
      isEnabled: true,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("auth_system_settings").doc("current").set({
      id: "current",
      enableGoogleSignIn: true,
      enableGmailPassword: true,
      enableGmailCode: true,
      enableMobilePassword: true,
      enableMobileOtp: true,
      enableWhatsAppOtp: true,
      enableLivoIdPassword: true,
      otpExpirySeconds: 300,
      otpCooldownSeconds: 60,
      maxLoginAttempts: 5,
      lockoutMinutes: 15,
      otpWebhookUrl: "https://auth.livo.app/otp",
      updatedAt: ts,
    })
  );

  // 3. Official grants Manager RBAC to Alice for Frames & Games ONLY (not Auth or Themes)
  await assertSucceeds(
    officialDb.collection("manager_role_permissions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceManager",
      managerRole: "STUDIO_MANAGER",
      canManageFrames: true,
      canManageBubbles: true,
      canManageSoundWaves: false,
      canManageBadges: false,
      canManageMedia: true,
      canManageGames: true,
      canManageEmojis: true,
      canManageLevels: false,
      canManageThemes: false,
      canManageLanguages: false,
      canManageAuth: false,
      isEnabled: true,
      grantedBy: OFFICIAL_UID,
      updatedAt: ts,
    })
  );

  // Alice (Manager) can now publish Custom Frames and HTTPS Game Modules
  await assertSucceeds(
    aliceDb.collection("custom_frames").doc("frame_gold").set({
      frameId: "frame_gold",
      name: "Royal Gold Aura",
      description: "Animated PNG/WEBP frame",
      category: "ROYAL",
      mediaUrl: "livo-media://asset_1",
      mimeType: "image/webp",
      isAnimated: true,
      coinPrice: 1200,
      isFree: false,
      isVipOnly: true,
      minVipLevel: 3,
      durationDays: 30,
      isEnabled: true,
      sortOrder: 1,
      createdBy: ALICE_UID,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("game_modules").doc("game_html5").set({
      gameId: "game_html5",
      name: "Neon Ludo Pro",
      description: "HTML5 party board",
      category: "BOARD",
      gameTypeKey: "HTML5_WEB",
      html5PackageUrl: "https://games.livo.app/ludo/index.html",
      entryFeeCoins: 100,
      rewardCoins: 500,
      minPlayers: 2,
      maxPlayers: 4,
      isFeatured: true,
      isEnabled: true,
      displayOrder: 1,
      totalPlays: 0,
      updatedAt: ts,
    })
  );
  // Reject non-HTTPS HTML5 URL
  await assertFails(
    aliceDb.collection("game_modules").doc("game_insecure").set({
      gameId: "game_insecure",
      name: "Bad HTTP Game",
      category: "BOARD",
      gameTypeKey: "HTML5_WEB",
      html5PackageUrl: "http://evil.example.com/game.html",
      entryFeeCoins: 0,
      rewardCoins: 0,
      minPlayers: 1,
      maxPlayers: 4,
      isFeatured: false,
      isEnabled: true,
      totalPlays: 0,
      updatedAt: ts,
    })
  );
  // Alice still cannot modify Auth Settings or Themes (no capability)
  await assertFails(
    aliceDb.collection("app_theme_presets").doc("theme_dark").set({
      themeId: "theme_dark",
      name: "Midnight",
      baseMode: "BLACK",
      coinPrice: 0,
      isFree: true,
      isVipOnly: false,
      isEnabled: true,
      updatedAt: ts,
    })
  );

  // Official creates Theme Preset, Language, and Auth Settings
  await assertSucceeds(
    officialDb.collection("app_theme_presets").doc("theme_obsidian").set({
      themeId: "theme_obsidian",
      name: "Obsidian Gold",
      baseMode: "BLACK",
      coinPrice: 0,
      isFree: true,
      isVipOnly: false,
      isEnabled: true,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("app_languages").doc("ur").set({
      languageCode: "ur",
      englishName: "Urdu",
      nativeName: "اردو",
      isRtl: true,
      isEnabled: true,
      sortOrder: 2,
      completionPercent: 100,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("auth_system_settings").doc("current").set({
      id: "current",
      enableGoogleSignIn: true,
      enableGmailPassword: true,
      enableGmailCode: false,
      enableMobilePassword: true,
      enableMobileOtp: true,
      enableWhatsAppOtp: false,
      enableLivoIdPassword: true,
      otpExpirySeconds: 300,
      otpCooldownSeconds: 60,
      maxLoginAttempts: 5,
      lockoutMinutes: 15,
      otpWebhookUrl: "https://auth.livo.app/webhook",
      isWhatsAppProviderConfigured: false,
      updatedBy: OFFICIAL_UID,
      updatedAt: ts,
    })
  );

  // 4. Owner-isolated auth_methods, auth_sessions, and theme_prefs (Bob denied reading/writing Alice's)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("auth_methods").doc("m_pass").set({
      methodId: "m_pass",
      userId: ALICE_UID,
      livoId: 10002001,
      methodType: "LIVO_ID_PASSWORD",
      identifier: "10002001",
      passwordSalt: "c2FsdA==",
      passwordHash: "aGFzaA==",
      isVerified: true,
      isEnabled: true,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("auth_sessions").doc("sess_dev_1").set({
      sessionId: "sess_dev_1",
      userId: ALICE_UID,
      deviceLabel: "Pixel 9 Pro",
      authMethod: "GOOGLE",
      isActive: true,
      createdAt: Date.now() - 5000,
      lastSeenAt: Date.now() - 1000,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("theme_prefs").doc("current").set({
      userId: ALICE_UID,
      themeMode: "BLACK",
      activePresetId: "theme_obsidian",
      customBackgroundUrl: "",
      customBgType: "NONE",
      backgroundBrightness: 1.0,
      overlayAlpha: 0.35,
      blurIntensity: 0.0,
      imageFitMode: "FILL",
      applyScope: "WHOLE_APP",
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("auth_methods").doc("m_pass").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("auth_methods").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("auth_sessions").doc("sess_dev_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("theme_prefs").doc("current").get());

  // 5. Couple requests & relationships isolation + Level progress validation
  await assertSucceeds(
    aliceDb.collection("couple_requests").doc("cp_req_1").set({
      requestId: "cp_req_1",
      senderId: ALICE_UID,
      senderLivoId: 10002001,
      senderName: "AliceVoice",
      receiverId: BOB_UID,
      receiverLivoId: 10001002,
      receiverName: "BobListener",
      relationshipTitle: "Soulmate",
      message: "Be my CP!",
      status: "PENDING",
      createdAt: Date.now() - 3000,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("couple_requests").where("receiverId", "==", BOB_UID).get());
  // Alice cannot accept her own sent request; Bob CAN accept it
  await assertFails(
    aliceDb.collection("couple_requests").doc("cp_req_1").update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("couple_requests").doc("cp_req_1").update({
      status: "ACCEPTED",
      respondedAt: Date.now(),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("level_progress").doc(BOB_UID).set({
      userId: BOB_UID,
      userLivoId: 10001002,
      userName: "BobListener",
      charmPoints: 500,
      charmLevel: 3,
      charmDailyPoints: 500,
      charmWeeklyPoints: 500,
      charmMonthlyPoints: 500,
      charmYearlyPoints: 500,
      wealthPoints: 0,
      wealthLevel: 1,
      wealthDailyPoints: 0,
      wealthWeeklyPoints: 0,
      wealthMonthlyPoints: 0,
      wealthYearlyPoints: 0,
      lastUpdatedMillis: Date.now(),
      updatedAt: ts,
    })
  );
  // Out-of-bounds level (> 100) rejected
  await assertFails(
    aliceDb.collection("level_progress").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceVoice",
      charmPoints: 100,
      charmLevel: 105,
      charmDailyPoints: 100,
      charmWeeklyPoints: 100,
      charmMonthlyPoints: 100,
      charmYearlyPoints: 100,
      wealthPoints: 0,
      wealthLevel: 1,
      wealthDailyPoints: 0,
      wealthWeeklyPoints: 0,
      wealthMonthlyPoints: 0,
      wealthYearlyPoints: 0,
      updatedAt: ts,
    })
  );
});

// ============================================================================
// 7. System Overhaul Rules: Official ID 62378446, Country/Setup, Entry Effects, BD & CP Bind
// ============================================================================
test("System Overhaul Security: Official 62378446 lock, livo_id_auth_lookup, entry_effects, agencies, bd_profiles & CP coinSettled", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();
  const off623Uid = "official_livo_62378446_uid";
  const off623Db = testEnv.authenticatedContext(off623Uid, { email: "ops623@livo.app", email_verified: true }).firestore();
  const ts = pastDate(5000);

  // Regular user CANNOT claim Livo ID 62378446 on signup or in lookup
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      livoId: 62378446,
      email: "alice@example.com",
      nickname: "Spoof",
      role: "USER",
      level: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("official_livo_ids").doc("62378446").set({
      livoId: 62378446,
      userId: ALICE_UID,
      updatedAt: ts,
    })
  );

  // Official email allocates 62378446 -> off623Uid, then off623Uid inherits Official admin authority
  await assertSucceeds(
    officialDb.collection("official_livo_ids").doc("62378446").set({
      livoId: 62378446,
      userId: off623Uid,
      email: "ops623@livo.app",
      role: "OFFICIAL",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    off623Db.collection("admins").doc(off623Uid).set({
      userId: off623Uid,
      role: "OFFICIAL",
      hierarchyLevel: 1,
      livoId: 62378446,
      email: "ops623@livo.app",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Profile with countryName, countryFlag, profileCompleted, equippedEntryEffectId succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      livoId: 10002001,
      email: "alice@example.com",
      nickname: "AliceVoice",
      countryCode: "PK",
      countryName: "Pakistan",
      countryFlag: "\uD83C\uDDF5\uD83C\uDDF0",
      profileCompleted: true,
      equippedEntryEffectId: "entry_royal_dragon",
      role: "USER",
      level: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Livo ID auth lookup: single doc get allowed pre-login, list denied, owner write allowed
  await assertSucceeds(
    aliceDb.collection("livo_id_auth_lookup").doc("10002001").set({
      livoId: 10002001,
      userId: ALICE_UID,
      email: "alice@example.com",
      updatedAt: ts,
    })
  );
  await assertSucceeds(unauthDb.collection("livo_id_auth_lookup").doc("10002001").get());
  await assertFails(unauthDb.collection("livo_id_auth_lookup").get());

  // BD profile & Agency creation with BD + Country; owner cannot delete agency
  await assertSucceeds(
    off623Db.collection("bd_profiles").doc("BD-20001002").set({
      bdId: "BD-20001002",
      userId: BOB_UID,
      userLivoId: 20001002,
      name: "Bob BD",
      panelId: "PNL-BD-1",
      isLeader: false,
      assignedAdminUserId: off623Uid,
      departmentId: "GLOBAL",
      status: "ACTIVE",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("agencies").doc("ag_alice").set({
      agencyCode: "AG1001",
      name: "Starlight Voice",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      bdId: "BD-20001002",
      logoUrl: "https://example.com/logo.jpg",
      countryCode: "PK",
      countryName: "Pakistan",
      countryFlag: "\uD83C\uDDF5\uD83C\uDDF0",
      description: "Top agency",
      commissionRate: 0.15,
      status: "ACTIVE",
      totalMembers: 1,
      totalMonthlyDiamonds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("agencies").doc("ag_alice").delete());

  // Entry effects & Avatar decorations in user_decorations
  await assertSucceeds(
    off623Db.collection("entry_effects").doc("entry_royal_dragon").set({
      effectId: "entry_royal_dragon",
      name: "Royal Dragon",
      category: "VIP",
      coinPrice: 25000,
      isFree: false,
      isVipOnly: false,
      minVipLevel: 0,
      durationSeconds: 5,
      durationDays: 30,
      isEnabled: true,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("user_decorations").doc(`${ALICE_UID}_ENTRY_EFFECT_entry_royal_dragon`).set({
      userId: ALICE_UID,
      assetType: "ENTRY_EFFECT",
      assetId: "entry_royal_dragon",
      assetName: "Royal Dragon",
      isEquipped: true,
      acquiredAt: Date.now() - 1000,
      expiresAt: Date.now() + 86400000,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("user_decorations").doc(`${ALICE_UID}_AVATAR_DECORATION_dec_halo`).set({
      userId: ALICE_UID,
      assetType: "AVATAR_DECORATION",
      assetId: "dec_halo",
      assetName: "Halo Aura",
      isEquipped: false,
      acquiredAt: Date.now() - 1000,
      expiresAt: Date.now() + 86400000,
      updatedAt: ts,
    })
  );

  // CP Bind request -> Bob accepts -> Alice (sender) marks coinSettled=true
  await assertSucceeds(
    aliceDb.collection("couple_requests").doc("cp_bind_50k").set({
      requestId: "cp_bind_50k",
      senderId: ALICE_UID,
      senderLivoId: 10002001,
      senderName: "AliceVoice",
      receiverId: BOB_UID,
      receiverLivoId: 10001002,
      receiverName: "BobListener",
      relationshipTitle: "CP Partner",
      bindCostCoins: 50000,
      coinSettled: false,
      status: "PENDING",
      createdAt: Date.now() - 2000,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("couple_requests").doc("cp_bind_50k").update({
      status: "ACCEPTED",
      respondedAt: Date.now(),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("couple_requests").doc("cp_bind_50k").update({
      coinSettled: true,
      updatedAt: pastDate(500),
    })
  );
});

// ============================================================================
// 8. Super Official Admin ID 10001001: System Control, Anti-Escalation, Audit Logs & Finance
// ============================================================================
test("Super Official Admin 10001001: isolation, anti-escalation, system settings, immutable audit logs & wallet transactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();
  const off10001Uid = "super_official_10001001_uid";
  const off10001Db = testEnv.authenticatedContext(off10001Uid, { email: "root10001001@livo.app", email_verified: true }).firestore();
  const subAdminUid = "sub_admin_uid";
  const subAdminDb = testEnv.authenticatedContext(subAdminUid, { email: "subadmin@livo.app", email_verified: true }).firestore();
  const ts = pastDate(4000);

  // 1. Unauthenticated denied across all new collections
  await assertFails(unauthDb.collection("system_settings").doc("current").get());
  await assertFails(unauthDb.collection("admin_accounts").get());
  await assertFails(unauthDb.collection("admin_audit_logs").get());
  await assertFails(unauthDb.collection("financial_transactions").get());
  await assertFails(unauthDb.collection("user_wallets").get());
  await assertFails(unauthDb.collection("reports").get());

  // 2. Non-official CANNOT claim reserved Super Official ID 10001001
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      livoId: 10001001,
      email: "alice@example.com",
      nickname: "Spoof10001001",
      role: "USER",
      level: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("official_livo_ids").doc("10001001").set({
      livoId: 10001001,
      userId: ALICE_UID,
      updatedAt: ts,
    })
  );

  // Regular user CANNOT self-verify or self-set suspendedUntilMillis
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      livoId: 10002002,
      email: "bob@example.com",
      nickname: "BobVerifiedSpoof",
      role: "USER",
      level: 1,
      isVerified: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      livoId: 10002002,
      email: "bob@example.com",
      nickname: "BobNormal",
      role: "USER",
      level: 1,
      isVerified: false,
      suspendedUntilMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 3. Official email provisions Super Official ID 10001001 -> off10001Uid inherits full Super Official Root authority
  await assertSucceeds(
    officialDb.collection("official_livo_ids").doc("10001001").set({
      livoId: 10001001,
      userId: off10001Uid,
      email: "root10001001@livo.app",
      role: "OFFICIAL",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    off10001Db.collection("users").doc(off10001Uid).set({
      userId: off10001Uid,
      livoId: 10001001,
      email: "root10001001@livo.app",
      nickname: "Super Official",
      role: "OFFICIAL",
      level: 100,
      isVerified: true,
      suspendedUntilMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    off10001Db.collection("admin_accounts").doc(off10001Uid).set({
      userId: off10001Uid,
      livoId: 10001001,
      accountId: "SUPER-OFFICIAL-10001001",
      panelId: "panel_super_official_10001001",
      userName: "Super Official",
      email: "root10001001@livo.app",
      role: "OFFICIAL",
      hierarchyLevel: 1,
      permissionsCsv: "VIEW,CREATE,EDIT,DELETE,APPROVE,REJECT,ASSIGN,TRANSFER,MANAGE,EXPORT,VIEW_HISTORY",
      status: "ACTIVE",
      isPrimarySuperOfficial: true,
      coinInventoryLimit: 999999999,
      updatedAt: ts,
    })
  );

  // 4. Super Official 10001001 delegates Level 4 Sub-Admin; sub-admin CANNOT modify 10001001, edit permissions, or edit system_settings
  await assertSucceeds(
    off10001Db.collection("admins").doc(subAdminUid).set({
      userId: subAdminUid,
      role: "ADMIN",
      hierarchyLevel: 4,
      livoId: 20003003,
      email: "subadmin@livo.app",
      grantedBy: off10001Uid,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    subAdminDb.collection("users").doc(off10001Uid).update({
      isBanned: true,
      role: "USER",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    subAdminDb.collection("admin_accounts").doc(off10001Uid).update({
      status: "SUSPENDED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    subAdminDb.collection("admin_permissions").doc(subAdminUid).set({
      targetId: subAdminUid,
      userId: subAdminUid,
      role: "OFFICIAL",
      permissionsCsv: "VIEW,CREATE,EDIT,DELETE,MANAGE",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    subAdminDb.collection("system_settings").doc("current").set({
      id: "current",
      appName: "Hacked",
      maintenanceMode: true,
      maintenanceMessage: "Down",
      minSupportedVersionCode: 1,
      forceUpdateEnabled: false,
      forceUpdateMessage: "",
      registrationEnabled: false,
      roomCreationEnabled: false,
      minLevelForRoomCreation: 1,
      globalChatEnabled: false,
      giftSendingEnabled: false,
      vipStoreEnabled: false,
      vipPurchaseEnabled: false,
      updatedAt: pastDate(500),
    })
  );

  // 5. Super Official 10001001 writes System Settings, Admin Roles, Permissions, Atomic Wallet & Financial Ledger, Reports, and Append-Only Audit Logs
  await assertSucceeds(
    off10001Db.collection("system_settings").doc("current").set({
      id: "current",
      appName: "Livo",
      maintenanceMode: false,
      maintenanceMessage: "Scheduled maintenance",
      minSupportedVersionCode: 1,
      forceUpdateEnabled: false,
      forceUpdateMessage: "Please update Livo",
      registrationEnabled: true,
      roomCreationEnabled: true,
      minLevelForRoomCreation: 1,
      globalChatEnabled: true,
      giftSendingEnabled: true,
      vipStoreEnabled: true,
      vipPurchaseEnabled: true,
      promotionalNotice: "Welcome to Livo",
      updatedBy: "Super Official (10001001)",
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("system_settings").doc("current").get());

  await assertSucceeds(
    off10001Db.collection("admin_roles").doc("MANAGER").set({
      roleKey: "MANAGER",
      displayName: "Manager",
      hierarchyLevel: 2,
      defaultPermissionsCsv: "VIEW,CREATE,EDIT,APPROVE,VIEW_HISTORY",
      isImmutableMaster: false,
      updatedBy: off10001Uid,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    off10001Db.collection("admin_permissions").doc(subAdminUid).set({
      targetId: subAdminUid,
      userId: subAdminUid,
      role: "ADMIN",
      permissionsCsv: "VIEW,EDIT",
      viewEnabled: true,
      editEnabled: true,
      updatedBy: off10001Uid,
      updatedAt: ts,
    })
  );

  // Append-only Audit Logs: create succeeds, update & delete fail even for Super Official
  await assertSucceeds(
    off10001Db.collection("admin_audit_logs").doc("audit_1").set({
      id: "audit_1",
      actorId: off10001Uid,
      actorName: "Super Official",
      actorRole: "Super Official (10001001)",
      action: "VERIFY_USER",
      targetType: "USER",
      targetId: BOB_UID,
      reason: "Trusted host",
      details: "Verified Bob",
      timestampMillis: Date.now(),
      createdAt: ts,
    })
  );
  await assertFails(
    off10001Db.collection("admin_audit_logs").doc("audit_1").update({
      action: "TAMPERED",
    })
  );
  await assertFails(off10001Db.collection("admin_audit_logs").doc("audit_1").delete());

  // Wallet mirror + Financial Transaction + Report resolution + Room owner reassignment
  await assertSucceeds(
    off10001Db.collection("user_wallets").doc(BOB_UID).set({
      userId: BOB_UID,
      balance: 50000,
      diamondBalance: 1000,
      totalRecharged: 50000,
      totalSpent: 0,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    off10001Db.collection("financial_transactions").doc("TX-SA-001").set({
      transactionId: "TX-SA-001",
      userId: BOB_UID,
      currency: "COINS",
      amount: 50000,
      balanceBefore: 0,
      balanceAfter: 50000,
      type: "ADMIN_CREDIT",
      actorId: off10001Uid,
      reason: "Welcome bonus",
      status: "COMPLETED",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      id: "rep_1",
      reporterId: ALICE_UID,
      targetId: BOB_UID,
      targetType: "USER",
      reason: "Spam",
      status: "PENDING",
      createdAtMillis: Date.now() - 1000,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    off10001Db.collection("reports").doc("rep_1").update({
      status: "RESOLVED",
      resolvedAtMillis: Date.now(),
      updatedAt: pastDate(200),
    })
  );

  // Admin creates a room on behalf of Bob and reassigns owner to Alice
  await assertSucceeds(
    off10001Db.collection("rooms").doc("room_admin_created").set({
      roomNumber: 556677,
      title: "Official Featured Room",
      ownerId: BOB_UID,
      ownerLivoId: 10002002,
      ownerName: "BobNormal",
      category: "PARTY",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 0,
      occupiedSeatsCount: 0,
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    off10001Db.collection("rooms").doc("room_admin_created").update({
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      updatedAt: pastDate(100),
    })
  );
});

// ============================================================================
// 9. Base64 Media Fields, Theme Settings Isolation & Mutual-Follow Chat Media
// ============================================================================
test("Base64 Media, Theme Settings & Mutual-Follow Voice/Image Chat Enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = pastDate(5000);
  const sampleBase64Img = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/";

  // 1. User photoBase64 & Room dpBase64/coverBase64/ownerCountryFlag succeed within size limits
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      livoId: 10002001,
      email: "alice@example.com",
      nickname: "AliceBase64",
      avatarUrl: sampleBase64Img,
      photoBase64: sampleBase64Img,
      role: "USER",
      level: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      livoId: 10002001,
      nickname: "AliceBase64",
      avatarUrl: sampleBase64Img,
      photoBase64: sampleBase64Img,
      role: "USER",
      level: 1,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_base64").set({
      roomNumber: 901234,
      title: "Cover & DP Lounge",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceBase64",
      ownerAvatar: sampleBase64Img,
      ownerCountryFlag: "\uD83C\uDDF5\uD83C\uDDF0",
      dpBase64: sampleBase64Img,
      coverUrl: sampleBase64Img,
      coverBase64: sampleBase64Img,
      category: "MUSIC",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 1,
      occupiedSeatsCount: 0,
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-owner Bob cannot overwrite Alice's room DP or Cover
  await assertFails(
    bobDb.collection("rooms").doc("room_base64").update({
      coverBase64: sampleBase64Img,
      updatedAt: pastDate(1000),
    })
  );

  // 2. /users/{uid}/settings/theme owner-isolated and supports bgBase64/bgHash
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("theme").set({
      userId: ALICE_UID,
      themeMode: "CUSTOM",
      activePresetId: "preset_custom_bg",
      customBackgroundUrl: sampleBase64Img,
      bgBase64: sampleBase64Img,
      bgHash: "sha256_abc123",
      overlayAlpha: 0.45,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("theme").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("theme").set({
      userId: BOB_UID,
      themeMode: "BLACK",
      updatedAt: ts,
    })
  );

  // 3. Canonical follows ID check: mismatched doc ID rejected
  await assertFails(
    aliceDb.collection("follows").doc("arbitrary_id").set({
      followerId: ALICE_UID,
      followingId: BOB_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("follows").doc(`${ALICE_UID}__${BOB_UID}`).set({
      followerId: ALICE_UID,
      followingId: BOB_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("follows").doc(`${BOB_UID}__${ALICE_UID}`).set({
      followerId: BOB_UID,
      followingId: ALICE_UID,
      createdAt: ts,
    })
  );

  // 4. IMAGE & VOICE messages allowed for mutual friends; blocked immediately after unfollow
  const convId = `${ALICE_UID}__${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceBase64",
      senderAvatar: sampleBase64Img,
      receiverId: BOB_UID,
      receiverName: "Bob",
      receiverAvatar: "",
      lastMessage: "[Voice]",
      lastTimestampMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("pm_img").set({
      conversationId: convId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      content: "[Photo]",
      mediaType: "IMAGE",
      mediaData: sampleBase64Img,
      durationSec: 0,
      isRead: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("pm_voice").set({
      conversationId: convId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      receiverId: ALICE_UID,
      content: "[Voice 6s]",
      mediaType: "VOICE",
      mediaData: "AAAAIGZ0eXBNNEEg",
      durationSec: 6,
      isRead: false,
      createdAt: ts,
    })
  );

  // Alice unfollows Bob -> subsequent message from Bob is denied
  await assertSucceeds(
    aliceDb.collection("follows").doc(`${ALICE_UID}__${BOB_UID}`).delete()
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("pm_after_unfollow").set({
      conversationId: convId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      receiverId: ALICE_UID,
      content: "Should fail",
      mediaType: "TEXT",
      isRead: false,
      createdAt: pastDate(500),
    })
  );
});

// ============================================================================
// 10. Greedy Cat Mini-Game: Casual Skill Stats, Immutable Scores, Official Config
// ============================================================================
test("Greedy Cat Mini-Game: bounded stats, immutable scores, official-only achievements & owner-scoped progress", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();
  const ts = pastDate(3000);

  // 1. Unauthenticated denied
  await assertFails(unauthDb.collection("greedy_cat_stats").get());
  await assertFails(unauthDb.collection("greedy_cat_scores").get());
  await assertFails(unauthDb.collection("greedy_cat_achievements").get());

  // 2. Owner can write valid bounded stats; out-of-bounds score (> 25000) rejected
  await assertSucceeds(
    aliceDb.collection("greedy_cat_stats").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceVoice",
      gamesPlayed: 3,
      gamesWon: 2,
      bestScore: 1850,
      totalPoints: 4200,
      roundsCompleted: 14,
      maxComboAchieved: 5,
      dailyPoints: 1850,
      weeklyPoints: 4200,
      monthlyPoints: 4200,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("greedy_cat_stats").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceCheater",
      gamesPlayed: 1,
      gamesWon: 1,
      bestScore: 999999,
      totalPoints: 999999,
      roundsCompleted: 5,
      maxComboAchieved: 5,
      dailyPoints: 999999,
      weeklyPoints: 999999,
      monthlyPoints: 999999,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("greedy_cat_stats").get());

  // 3. Immutable create-only score record; updates denied; impersonation denied
  await assertSucceeds(
    aliceDb.collection("greedy_cat_scores").doc("gc_match_1").set({
      recordId: "gc_match_1",
      sessionId: "sess_gc_1",
      roomId: "",
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceVoice",
      score: 1850,
      pointsEarned: 1950,
      roundsCleared: 5,
      accuracyPercent: 100,
      maxCombo: 5,
      periodDayKey: "2026-12-12",
      periodWeekKey: "2026-W50",
      periodMonthKey: "2026-12",
      timestampMillis: Date.now() - 1000,
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("greedy_cat_scores").doc("gc_match_1").update({ score: 24000 })
  );
  await assertFails(
    bobDb.collection("greedy_cat_scores").doc("gc_match_fake").set({
      recordId: "gc_match_fake",
      userId: ALICE_UID,
      userName: "FakeAlice",
      score: 2000,
      pointsEarned: 2000,
      roundsCleared: 5,
      accuracyPercent: 100,
      maxCombo: 5,
      timestampMillis: Date.now() - 1000,
      createdAt: ts,
    })
  );

  // 4. Official creates achievement & updates games catalog; regular user denied
  await assertFails(
    aliceDb.collection("greedy_cat_achievements").doc("ach_custom").set({
      achievementId: "ach_custom",
      title: "Fake Ach",
      description: "Nope",
      targetType: "GAMES_PLAYED",
      targetValue: 1,
      freeRewardPoints: 500,
      isEnabled: true,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("greedy_cat_achievements").doc("ach_custom").set({
      achievementId: "ach_custom",
      title: "Whisker Legend",
      description: "Clear 20 Greedy Cat rounds",
      iconEmoji: "👑",
      targetType: "ROUNDS_CLEARED",
      targetValue: 20,
      freeRewardLabel: "Whisker Legend Badge",
      freeRewardPoints: 250,
      isEnabled: true,
      updatedAt: ts,
    })
  );

  // 5. Owner-scoped achievement progress & recoverable run isolation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("greedy_cat_progress").doc("ach_custom").set({
      userId: ALICE_UID,
      achievementId: "ach_custom",
      progressValue: 14,
      isUnlocked: false,
      isRewardClaimed: false,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("greedy_cat_progress").doc("ach_custom").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("greedy_cat_sessions").doc("run_active").set({
      runId: "run_active",
      userId: ALICE_UID,
      currentRound: 3,
      totalScore: 760,
      status: "ACTIVE",
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("greedy_cat_sessions").doc("run_active").get());
});

// ============================================================================
// 11. Followed/Recent Rooms, Room Music Sync, Panel Invitations, 5-Digit Agency Codes & VIP Ceiling
// ============================================================================
test("RoomsHub, Synced Music, Panel Invitations, Agency Codes, and VIP Ceiling rules enforce zero-trust isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();
  const ts = pastDate(2500);

  // 1. Followed Rooms & Recent Rooms isolation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("followedRooms").doc("room_alice").set({
      userId: ALICE_UID,
      roomId: "room_alice",
      roomName: "Alice Lounge",
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("followedRooms").doc("room_alice").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recentRooms").doc("room_alice").set({
      userId: ALICE_UID,
      roomId: "room_alice",
      roomName: "Alice Lounge",
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recentRooms").doc("room_alice").delete());

  // 2. Active Room + Synchronized Music State controller enforcement
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_music_1").set({
      roomNumber: 556677,
      title: "Music Room",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      category: "MUSIC",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 2,
      occupiedSeatsCount: 1,
      lastHeartbeatAt: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_music_1").collection("music").doc("state").set({
      roomId: "room_music_1",
      trackId: "track_1",
      trackTitle: "Midnight Vibe",
      isPlaying: true,
      authorizedControllerUidsCsv: BOB_UID,
      updatedAt: ts,
    })
  );
  // Bob is authorized to control playback, NOT to hijack authorizedControllerUidsCsv
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_music_1").collection("music").doc("state").update({
      isPlaying: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_music_1").collection("music").doc("state").update({
      authorizedControllerUidsCsv: "",
      updatedAt: pastDate(500),
    })
  );

  // 3. Panel Invitations workflow + enterprise_panels activation on acceptance
  await assertFails(
    bobDb.collection("panel_invitations").doc("inv_fake").set({
      invitationId: "inv_fake",
      senderUserId: BOB_UID,
      targetUserId: ALICE_UID,
      panelType: "ADMIN",
      hierarchyLevel: 4,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("panel_invitations").doc("inv_manager_1").set({
      invitationId: "inv_manager_1",
      senderUserId: OFFICIAL_UID,
      targetUserId: ALICE_UID,
      panelType: "MANAGER",
      hierarchyLevel: 2,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("panel_invitations").doc("inv_manager_1").get());
  await assertSucceeds(
    aliceDb.collection("panel_invitations").doc("inv_manager_1").update({
      status: "ACCEPTED",
      respondedAtMillis: Date.now(),
      updatedAt: pastDate(800),
    })
  );
  await assertSucceeds(
    aliceDb.collection("enterprise_panels").doc("inv_manager_1").set({
      panelId: "inv_manager_1",
      accountId: "MGR-10002001",
      userId: ALICE_UID,
      userLivoId: 10002001,
      userName: "AliceVoice",
      panelType: "MANAGER",
      hierarchyLevel: 2,
      permissionsCsv: "VIEW,EDIT",
      status: "ACTIVE",
      parentUserId: OFFICIAL_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. 5-digit Unique Agency Code Registry
  await assertFails(
    aliceDb.collection("agency_codes").doc("123").set({
      code: "123",
      agencyId: "ag_1",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("agency_codes").doc("48291").set({
      code: "48291",
      agencyId: "ag_1",
      createdAt: ts,
    })
  );

  // 5. VIP Ceiling Overrides (Super Official only)
  await assertFails(
    aliceDb.collection("vip_ceiling_overrides").doc(ALICE_UID).set({
      userId: ALICE_UID,
      panelType: "SUPER_ADMIN",
      maxVipLevel: 7,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("vip_ceiling_overrides").doc(ALICE_UID).set({
      userId: ALICE_UID,
      panelType: "SUPER_ADMIN",
      maxVipLevel: 7,
      grantedByOfficialUid: OFFICIAL_UID,
      updatedAt: ts,
    })
  );
});

// ============================================================================
// 11. Room Animated Emoji Events Security Rules
// ============================================================================
test("Room emoji_events: senderUid parity, active room check, and expiration update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);
  const roomId = "room_emoji_sec";

  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).set({
      roomNumber: 889900,
      title: "Emoji Security Room",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      category: "CHAT",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 1,
      occupiedSeatsCount: 0,
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can send his own animated emoji event in active room
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("emoji_events").doc("ee_bob_1").set({
      eventId: "ee_bob_1",
      roomId,
      userId: BOB_UID,
      senderUid: BOB_UID,
      seatIndex: 1,
      seatId: "1",
      emojiId: "cute_mochi_blossom",
      animationUrl: "asset://emojis/love_float.json",
      eventType: "SEAT_REACTION",
      eventStatus: "ACTIVE",
      timestampMillis: Date.now(),
      durationMs: 2400,
      duration: 2400,
      createdAt: ts,
    })
  );

  // Spoofing another user's senderUid is denied
  await assertFails(
    bobDb.collection("rooms").doc(roomId).collection("emoji_events").doc("ee_spoof").set({
      eventId: "ee_spoof",
      roomId,
      userId: BOB_UID,
      senderUid: ALICE_UID,
      emojiId: "emoji_heart",
      eventType: "ROOM_REACTION",
      eventStatus: "ACTIVE",
      timestampMillis: Date.now(),
      duration: 2400,
      createdAt: ts,
    })
  );

  // Bob can update his own eventStatus to EXPIRED
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("emoji_events").doc("ee_bob_1").update({
      eventStatus: "EXPIRED",
    })
  );
});

// ============================================================================
// 12. Suite A-C Parity: Phone Lookup, Room Role Permissions, Clear All Chat,
//     Reel/Story Likes & Owner Comment Deletion, Audio Media Assets, VIP/Level & AI Studio
// ============================================================================
test("Step 7 Parity: phone_auth_lookup, room role_permissions & clear_state, reel/story likes & comment delete, AUDIO media, VIP/Level & AI Studio assets", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const officialDb = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true }).firestore();
  const ts = pastDate(3000);

  // 1. Phone Auth Lookup: owner write, single-doc pre-login get, list denied, impersonation denied
  await assertSucceeds(
    aliceDb.collection("phone_auth_lookup").doc("p_923001234567").set({
      phoneE164: "+923001234567",
      userId: ALICE_UID,
      livoId: 10002001,
      authEmail: "phone_923001234567@livo.app",
      updatedAt: ts,
    })
  );
  await assertSucceeds(unauthDb.collection("phone_auth_lookup").doc("p_923001234567").get());
  await assertFails(unauthDb.collection("phone_auth_lookup").get());
  await assertFails(
    bobDb.collection("phone_auth_lookup").doc("p_923001234568").set({
      phoneE164: "+923001234568",
      userId: ALICE_UID,
      livoId: 10002001,
      authEmail: "spoof@livo.app",
      updatedAt: ts,
    })
  );

  // 2. Room role_permissions + messages_meta/clear_state + moderator delete
  const roomId = "room_parity_mod";
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).set({
      roomNumber: 774411,
      title: "Moderation Parity Room",
      ownerId: ALICE_UID,
      ownerLivoId: 10002001,
      ownerName: "AliceVoice",
      category: "CHAT",
      seatCount: 8,
      isActive: true,
      status: "ACTIVE",
      listenersCount: 2,
      occupiedSeatsCount: 1,
      lastHeartbeatAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("messages").doc("msg_a1").set({
      roomId,
      senderId: ALICE_UID,
      senderName: "AliceVoice",
      messageType: "TEXT",
      content: "Welcome!",
      isPinned: false,
      isDeleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Bob cannot clear chat or assign roles before becoming moderator
  await assertFails(
    bobDb.collection("rooms").doc(roomId).collection("messages_meta").doc("clear_state").set({
      roomId,
      clearedById: BOB_UID,
      clearedAtMillis: Date.now(),
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc(roomId).collection("role_permissions").doc(BOB_UID).set({
      roomId,
      userId: BOB_UID,
      roomRole: "MODERATOR",
      permissionsCsv: "DELETE_MESSAGES",
      updatedAt: ts,
    })
  );
  // Alice (room owner) grants Bob DELETE_MESSAGES permission
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("role_permissions").doc(BOB_UID).set({
      roomId,
      userId: BOB_UID,
      userLivoId: 10001002,
      userName: "BobListener",
      roomRole: "MODERATOR",
      permissionsCsv: "DELETE_MESSAGES",
      assignedById: ALICE_UID,
      assignedAt: Date.now(),
      updatedAt: ts,
    })
  );
  // Now Bob can clear_state and delete messages in the room
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("messages_meta").doc("clear_state").set({
      roomId,
      clearedById: BOB_UID,
      clearedAtMillis: Date.now(),
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("messages").doc("msg_a1").delete()
  );

  // 3. Reels comments (replies & reel creator deletion) + Reels/Stories Likes
  const reelId = "reel_parity_1";
  await assertSucceeds(
    aliceDb.collection("reels").doc(reelId).set({
      id: reelId,
      creatorId: ALICE_UID,
      creatorName: "AliceVoice",
      caption: "Parity Reel",
      privacy: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("reels").doc(reelId).collection("comments").doc("c_bob").set({
      reelId,
      userId: BOB_UID,
      userName: "BobListener",
      content: "Nice reel!",
      likesCount: 0,
      replyCount: 0,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("reels").doc(reelId).collection("comments").doc("c_bob").update({
      replyCount: 1,
      updatedAt: pastDate(500),
    })
  );
  // Reel owner (Alice) can delete Bob's comment on her own reel
  await assertSucceeds(
    aliceDb.collection("reels").doc(reelId).collection("comments").doc("c_bob").delete()
  );
  await assertSucceeds(
    bobDb.collection("reels").doc(reelId).collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      reelId,
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("reels").doc(reelId).collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      reelId,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("stories").doc("story_parity_1").set({
      userId: ALICE_UID,
      userName: "AliceVoice",
      mediaUrl: "livo-media://asset_1",
      mediaType: "IMAGE",
      privacy: "PUBLIC",
      isDeleted: false,
      expiresAtMillis: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("stories").doc("story_parity_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      storyId: "story_parity_1",
      createdAt: ts,
    })
  );

  // 4. AUDIO media_assets (up to 60 chunks / 25MB)
  await assertSucceeds(
    aliceDb.collection("media_assets").doc("aud_room_1").set({
      assetId: "aud_room_1",
      ownerId: ALICE_UID,
      mediaType: "AUDIO",
      mimeType: "audio/mpeg",
      totalChunks: 45,
      totalBytes: 18000000,
      durationSec: 180,
      status: "READY",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 5. AI Studio Entry Effect (inline base64 WEBP + DRAFT status + durationSec) & VIP / Level configs
  await assertSucceeds(
    officialDb.collection("entry_effects").doc("eff_ai_1").set({
      effectId: "eff_ai_1",
      name: "Phoenix AI Entry",
      category: "VIP",
      coinPrice: 5000,
      isFree: false,
      isVipOnly: true,
      minVipLevel: 3,
      durationSec: 5,
      durationSeconds: 5,
      durationDays: 30,
      isEnabled: true,
      mediaUrl: "data:image/webp;base64,UklGRh4AAABXRUJQVlA4TBEAAAAvAAAAAAfQ//73v/+BiOh/AAA=",
      status: "DRAFT",
      parentAssetId: "eff_parent_0",
      aiPrompt: "Neon gold phoenix wings",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("vip_levels").doc("vip_7").set({
      level: 7,
      name: "Emperor",
      tagLabel: "VIP 7",
      base30DayCoins: 500000,
      isEnabled: true,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("vip_levels").doc("vip_7").set({
      level: 7,
      name: "Hacked",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    officialDb.collection("level_tier_configs").doc("CHARM_100").set({
      configId: "CHARM_100",
      systemType: "CHARM",
      level: 100,
      requiredPoints: 10000000,
      tierName: "Celestial",
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("level_tier_configs").doc("CHARM_100").set({
      configId: "CHARM_100",
      systemType: "CHARM",
      level: 100,
      requiredPoints: 1,
      updatedAt: ts,
    })
  );
});
