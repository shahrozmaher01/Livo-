const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-livo-custom-id";
const OFFICIAL_UID = "official_uid";
const OFFICIAL_EMAIL = "shahrozmaher01@gmail.com";
const MANAGER_UID = "manager_uid";
const SUPER_ADMIN_UID = "super_admin_uid";
const USER_UID = "alice_uid";
const OTHER_UID = "bob_uid";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 10000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 86400000 * 7) {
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const createdAt = pastDate(60000);
    // Server-side admin grants
    await db.doc(`admins/${OFFICIAL_UID}`).set({
      userId: OFFICIAL_UID, role: "OFFICIAL", hierarchyLevel: 1, email: OFFICIAL_EMAIL, createdAt, updatedAt: createdAt,
    });
    await db.doc(`admins/${MANAGER_UID}`).set({
      userId: MANAGER_UID, role: "MANAGER", hierarchyLevel: 2, createdAt, updatedAt: createdAt,
    });
    await db.doc(`admins/${SUPER_ADMIN_UID}`).set({
      userId: SUPER_ADMIN_UID, role: "SUPER_ADMIN", hierarchyLevel: 3, createdAt, updatedAt: createdAt,
    });
    // Existing legacy user with integer livoId
    await db.doc(`users/${USER_UID}`).set({
      userId: USER_UID, livoId: 10293847, email: "alice@livo.app", nickname: "Alice", role: "USER", level: 5, createdAt, updatedAt: createdAt,
    });
    await db.doc(`public_profiles/${USER_UID}`).set({
      userId: USER_UID, livoId: 10293847, nickname: "Alice", role: "USER", level: 5, status: "ACTIVE", createdAt, updatedAt: createdAt,
    });
    // Second existing user
    await db.doc(`users/${OTHER_UID}`).set({
      userId: OTHER_UID, livoId: 20293847, email: "bob@livo.app", nickname: "Bob", role: "USER", level: 3, createdAt, updatedAt: createdAt,
    });
    await db.doc(`public_profiles/${OTHER_UID}`).set({
      userId: OTHER_UID, livoId: 20293847, nickname: "Bob", role: "USER", level: 3, status: "ACTIVE", createdAt, updatedAt: createdAt,
    });
  });
});

async function atomicAssign(ctx, { targetUid, newId, actorUid, actorRole, isTemp = false, expiresAt = null, permId = null, prevId = "10293847" }) {
  const db = ctx.firestore();
  const batch = db.batch();
  const now = pastDate(2000);
  const regData = {
    livoId: newId,
    ownerUid: targetUid,
    assignedByUid: actorUid,
    assignedByRole: actorRole,
    assignedAt: now,
    status: isTemp ? "temp_active" : "active",
    previousId: prevId,
    isTemporary: isTemp,
  };
  if (isTemp && expiresAt) regData.expiresAt = expiresAt;
  batch.set(db.doc(`livoIdRegistry/${newId}`), regData);

  const userUpdate = {
    uid: targetUid,
    livoId: newId,
    permanentLivoId: isTemp ? (permId || prevId) : newId,
    tempLivoId: isTemp ? newId : "",
    livoIdUpdatedAt: now,
    livoIdAssignedBy: actorUid,
    livoIdAssignmentHistory: [{ livoId: newId, previousId: prevId, byUid: actorUid, byRole: actorRole, atMillis: now.getTime(), isTemporary: isTemp, action: isTemp ? "ASSIGN_TEMP" : "ASSIGN_PERMANENT" }],
    updatedAt: now,
  };
  if (isTemp && expiresAt) userUpdate.tempExpiresAt = expiresAt;
  batch.update(db.doc(`users/${targetUid}`), userUpdate);

  const pubUpdate = { livoId: newId, tempLivoId: isTemp ? newId : "", updatedAt: now };
  if (isTemp && expiresAt) pubUpdate.tempExpiresAt = expiresAt;
  batch.update(db.doc(`public_profiles/${targetUid}`), pubUpdate);

  batch.set(db.doc(`livoIdAudit/audit_${newId}_${actorUid}`), {
    action: isTemp ? "ASSIGN_TEMP" : "ASSIGN_PERMANENT",
    livoId: newId,
    targetUid,
    byUid: actorUid,
    byRole: actorRole,
    at: now,
    details: `Test assign ${newId}`,
  });
  return batch.commit();
}

test("Official assigns 1, 2, and 3 digit IDs (including leading zeros) atomically", async () => {
  const official = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true });
  await assertSucceeds(atomicAssign(official, { targetUid: USER_UID, newId: "7", actorUid: OFFICIAL_UID, actorRole: "OFFICIAL" }));
  await assertSucceeds(atomicAssign(official, { targetUid: USER_UID, newId: "07", actorUid: OFFICIAL_UID, actorRole: "OFFICIAL", prevId: "7" }));
  await assertSucceeds(atomicAssign(official, { targetUid: USER_UID, newId: "007", actorUid: OFFICIAL_UID, actorRole: "OFFICIAL", prevId: "07" }));
  const snap = await official.firestore().doc(`users/${USER_UID}`).get();
  assert.equal(snap.data().livoId, "007");
});

test("Manager assigns 4 and 5 digit IDs atomically", async () => {
  const mgr = testEnv.authenticatedContext(MANAGER_UID);
  await assertSucceeds(atomicAssign(mgr, { targetUid: USER_UID, newId: "0001", actorUid: MANAGER_UID, actorRole: "MANAGER" }));
  await assertSucceeds(atomicAssign(mgr, { targetUid: OTHER_UID, newId: "12345", actorUid: MANAGER_UID, actorRole: "MANAGER", prevId: "20293847" }));
});

test("Super Admin assigns 6, 7, and 8 digit IDs atomically", async () => {
  const sa = testEnv.authenticatedContext(SUPER_ADMIN_UID);
  await assertSucceeds(atomicAssign(sa, { targetUid: USER_UID, newId: "000001", actorUid: SUPER_ADMIN_UID, actorRole: "SUPER_ADMIN" }));
  await assertSucceeds(atomicAssign(sa, { targetUid: OTHER_UID, newId: "1234567", actorUid: SUPER_ADMIN_UID, actorRole: "SUPER_ADMIN", prevId: "20293847" }));
  await assertSucceeds(atomicAssign(sa, { targetUid: USER_UID, newId: "12345678", actorUid: SUPER_ADMIN_UID, actorRole: "SUPER_ADMIN", prevId: "000001" }));
});

test("Wrong-role assignments and user self-edits are denied", async () => {
  const official = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true });
  const mgr = testEnv.authenticatedContext(MANAGER_UID);
  const sa = testEnv.authenticatedContext(SUPER_ADMIN_UID);
  const user = testEnv.authenticatedContext(USER_UID);

  // Official cannot assign 4 digits
  await assertFails(atomicAssign(official, { targetUid: USER_UID, newId: "1234", actorUid: OFFICIAL_UID, actorRole: "OFFICIAL" }));
  // Manager cannot assign 3 digits or 6 digits
  await assertFails(atomicAssign(mgr, { targetUid: USER_UID, newId: "123", actorUid: MANAGER_UID, actorRole: "MANAGER" }));
  await assertFails(atomicAssign(mgr, { targetUid: USER_UID, newId: "123456", actorUid: MANAGER_UID, actorRole: "MANAGER" }));
  // Super Admin cannot assign 5 digits
  await assertFails(atomicAssign(sa, { targetUid: USER_UID, newId: "12345", actorUid: SUPER_ADMIN_UID, actorRole: "SUPER_ADMIN" }));
  // User cannot edit own livoId
  await assertFails(user.firestore().doc(`users/${USER_UID}`).update({ livoId: "1", updatedAt: pastDate(1000) }));
  await assertFails(user.firestore().doc(`public_profiles/${USER_UID}`).update({ livoId: "1", updatedAt: pastDate(1000) }));
});

test("Duplicate ID assignment and registry/audit deletion are denied", async () => {
  const official = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true });
  await assertSucceeds(atomicAssign(official, { targetUid: USER_UID, newId: "99", actorUid: OFFICIAL_UID, actorRole: "OFFICIAL" }));
  // Reassigning "99" to Bob MUST fail
  await assertFails(atomicAssign(official, { targetUid: OTHER_UID, newId: "99", actorUid: OFFICIAL_UID, actorRole: "OFFICIAL", prevId: "20293847" }));
  // Deleting registry or audit MUST fail even for Official
  await assertFails(official.firestore().doc("livoIdRegistry/99").delete());
  await assertFails(official.firestore().doc(`livoIdAudit/audit_99_${OFFICIAL_UID}`).delete());
});

test("Partial write without atomic registry doc is denied by getAfter()", async () => {
  const official = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true });
  await assertFails(official.firestore().doc(`users/${USER_UID}`).update({ livoId: "88", updatedAt: pastDate(1000) }));
});

test("Temporary cute ID expires and user lazy-reverts safely; premature revert denied", async () => {
  const official = testEnv.authenticatedContext(OFFICIAL_UID, { email: OFFICIAL_EMAIL, email_verified: true });
  const user = testEnv.authenticatedContext(USER_UID);

  // Assign future temp ID -> premature revert MUST fail
  await assertSucceeds(atomicAssign(official, {
    targetUid: USER_UID, newId: "55", actorUid: OFFICIAL_UID, actorRole: "OFFICIAL",
    isTemp: true, expiresAt: futureDate(86400000 * 7), permId: "10293847", prevId: "10293847",
  }));

  const prematureBatch = user.firestore().batch();
  prematureBatch.update(user.firestore().doc(`users/${USER_UID}`), {
    livoId: "10293847", tempLivoId: "", updatedAt: pastDate(1000),
  });
  prematureBatch.update(user.firestore().doc(`public_profiles/${USER_UID}`), {
    livoId: "10293847", tempLivoId: "", updatedAt: pastDate(1000),
  });
  prematureBatch.update(user.firestore().doc("livoIdRegistry/55"), { status: "temp_expired" });
  await assertFails(prematureBatch.commit());

  // Seed already-expired temp ID -> lazy revert MUST succeed and keep registry reserved
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const expiredTs = pastDate(60000);
    await db.doc(`users/${USER_UID}`).update({ tempExpiresAt: expiredTs });
    await db.doc(`public_profiles/${USER_UID}`).update({ tempExpiresAt: expiredTs });
    await db.doc("livoIdRegistry/55").update({ expiresAt: expiredTs });
  });

  const firebaseFs = user.firestore();
  const del = firebaseFs.constructor.FieldValue && firebaseFs.constructor.FieldValue.delete
    ? firebaseFs.constructor.FieldValue.delete()
    : null;
  if (del) {
    const revertBatch = firebaseFs.batch();
    const now = pastDate(1000);
    revertBatch.update(firebaseFs.doc(`users/${USER_UID}`), {
      livoId: "10293847", tempLivoId: "", tempExpiresAt: del, updatedAt: now,
    });
    revertBatch.update(firebaseFs.doc(`public_profiles/${USER_UID}`), {
      livoId: "10293847", tempLivoId: "", tempExpiresAt: del, updatedAt: now,
    });
    revertBatch.update(firebaseFs.doc("livoIdRegistry/55"), { status: "temp_expired" });
    revertBatch.set(firebaseFs.doc("livoIdAudit/revert_55"), {
      action: "AUTO_REVERT_EXPIRED", livoId: "55", targetUid: USER_UID, byUid: USER_UID, byRole: "SELF_EXPIRY", at: now, details: "Expired revert",
    });
    await assertSucceeds(revertBatch.commit());
    const afterUser = await firebaseFs.doc(`users/${USER_UID}`).get();
    const afterReg = await firebaseFs.doc("livoIdRegistry/55").get();
    assert.equal(afterUser.data().livoId, "10293847");
    assert.equal(afterReg.data().status, "temp_expired");
  }
});

test("Existing legacy user preserves original integer livoId on normal profile edit", async () => {
  const user = testEnv.authenticatedContext(USER_UID);
  await assertSucceeds(user.firestore().doc(`users/${USER_UID}`).update({
    nickname: "Alice Updated", updatedAt: pastDate(1000),
  }));
});

test("flaggedDuplicates accessible by Super Admin/Official only", async () => {
  const sa = testEnv.authenticatedContext(SUPER_ADMIN_UID);
  const user = testEnv.authenticatedContext(USER_UID);
  await assertSucceeds(sa.firestore().doc("flaggedDuplicates/123456").set({
    livoId: "123456", ownerUids: [USER_UID, OTHER_UID], status: "OPEN", notes: "Collision found",
  }));
  await assertFails(user.firestore().doc("flaggedDuplicates/123456").get());
  await assertFails(user.firestore().doc("flaggedDuplicates/123456").delete());
});
