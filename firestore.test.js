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
      livoId: 10001001,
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
      livoId: 10001001,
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
      ownerLivoId: 10001001,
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
      ownerLivoId: 10001001,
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
      userLivoId: 10001001,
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
      userLivoId: 10001001,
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

  // Conversations & Direct Messages
  const convId = `${ALICE_UID}__${BOB_UID}`;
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
      accountId: "ACC-10001001",
      userId: ALICE_UID,
      userLivoId: 10001001,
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
      accountId: "ACC-10001001",
      userId: ALICE_UID,
      userLivoId: 10001001,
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
      ownerLivoId: 10001001,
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
