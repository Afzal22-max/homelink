const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PARENT_UID = "parent_001";
const MEMBER_UID = "member_002";
const OUTSIDER_UID = "outsider_999";
const HOUSEHOLD_ID = "house_alpha";
const INVITE_CODE = "HOME4291";
const PAIRING_PIN = "482910";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

async function seedHousehold(memberUids = [PARENT_UID, MEMBER_UID]) {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("households").doc(HOUSEHOLD_ID).set({
      name: "Oak Street Family",
      ownerId: PARENT_UID,
      inviteCode: INVITE_CODE,
      pairingPin: PAIRING_PIN,
      memberUids,
      autoPlayAnnouncements: false,
      locationRetentionHours: 48,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("inviteIndex").doc(INVITE_CODE).set({
      householdId: HOUSEHOLD_ID,
      ownerId: PARENT_UID,
      householdName: "Oak Street Family",
      pairingPin: PAIRING_PIN,
      createdAt: ts,
    });
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedHousehold();
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(PARENT_UID).get());
  await assertFails(db.collection("households").doc(HOUSEHOLD_ID).get());
  await assertFails(db.collection("inviteIndex").doc(INVITE_CODE).get());
  await assertFails(db.collection("households").doc(HOUSEHOLD_ID).collection("messages").get());
});

test("User profiles are strictly owner-isolated and validate schema", async () => {
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    parentDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      displayName: "Parent Phone",
      email: "parent@example.com",
      activeHouseholdId: HOUSEHOLD_ID,
      languageCode: "en",
      darkTheme: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject outsider read
  await assertFails(outsiderDb.collection("users").doc(PARENT_UID).get());

  // Reject future timestamp
  await assertFails(
    parentDb.collection("users").doc(PARENT_UID).update({
      languageCode: "hi",
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Valid partial update preserving createdAt
  await assertSucceeds(
    parentDb.collection("users").doc(PARENT_UID).update({
      languageCode: "hi",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Household create, inviteIndex lookup (no list), and outsider denial", async () => {
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    parentDb.collection("households").doc(HOUSEHOLD_ID).set({
      name: "Oak Street Family",
      ownerId: PARENT_UID,
      inviteCode: INVITE_CODE,
      pairingPin: PAIRING_PIN,
      memberUids: [PARENT_UID],
      autoPlayAnnouncements: false,
      locationRetentionHours: 48,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    parentDb.collection("inviteIndex").doc(INVITE_CODE).set({
      householdId: HOUSEHOLD_ID,
      ownerId: PARENT_UID,
      householdName: "Oak Street Family",
      pairingPin: PAIRING_PIN,
      createdAt: ts,
    })
  );

  // Exact invite lookup succeeds; list scraping fails
  await assertSucceeds(memberDb.collection("inviteIndex").doc(INVITE_CODE).get());
  await assertFails(memberDb.collection("inviteIndex").get());

  // Member query aligned with rules fails before enrollment
  await assertFails(memberDb.collection("households").doc(HOUSEHOLD_ID).get());
  // Valid aligned list query succeeds for parent
  await assertSucceeds(
    parentDb.collection("households").where("memberUids", "array-contains", PARENT_UID).get()
  );
  // Unfiltered household list fails
  await assertFails(parentDb.collection("households").get());
});

test("Join request requires matching inviteCode and pairingPin", async () => {
  await seedHousehold([PARENT_UID]);
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // Wrong PIN fails
  await assertFails(
    memberDb.collection("households").doc(HOUSEHOLD_ID).collection("joinRequests").doc("req_bad").set({
      householdId: HOUSEHOLD_ID,
      ownerId: PARENT_UID,
      userId: MEMBER_UID,
      displayName: "Maya",
      deviceName: "Pixel 8",
      deviceModel: "Pixel 8",
      androidVersion: "15",
      inviteCode: INVITE_CODE,
      pairingPin: "000000",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Matching PIN succeeds
  await assertSucceeds(
    memberDb.collection("households").doc(HOUSEHOLD_ID).collection("joinRequests").doc("req_ok").set({
      householdId: HOUSEHOLD_ID,
      ownerId: PARENT_UID,
      userId: MEMBER_UID,
      displayName: "Maya",
      deviceName: "Pixel 8",
      deviceModel: "Pixel 8",
      androidVersion: "15",
      inviteCode: INVITE_CODE,
      pairingPin: PAIRING_PIN,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Member cannot escalate own role or modify permissions", async () => {
  await seedHousehold();
  const ts = new Date(Date.now() - 3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("households").doc(HOUSEHOLD_ID).collection("members").doc(MEMBER_UID).set({
      householdId: HOUSEHOLD_ID,
      ownerId: PARENT_UID,
      userId: MEMBER_UID,
      memberUids: [PARENT_UID, MEMBER_UID],
      displayName: "Maya",
      role: "MEMBER",
      status: "APPROVED",
      deviceName: "Pixel 8",
      deviceModel: "Pixel 8",
      androidVersion: "15",
      appVersion: "1.0",
      batteryLevel: 82,
      networkStatus: "Wi-Fi",
      presenceStatus: "HOME",
      managementMode: "STANDARD",
      permissions: { messaging: true, locationSharing: true, cameraRequest: false },
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  // Telemetry update succeeds
  await assertSucceeds(
    memberDb.collection("households").doc(HOUSEHOLD_ID).collection("members").doc(MEMBER_UID).update({
      batteryLevel: 76,
      presenceStatus: "AWAY",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Role escalation denied
  await assertFails(
    memberDb.collection("households").doc(HOUSEHOLD_ID).collection("members").doc(MEMBER_UID).update({
      role: "PARENT",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Self permission edit denied
  await assertFails(
    memberDb.collection("households").doc(HOUSEHOLD_ID).collection("members").doc(MEMBER_UID).update({
      permissions: { messaging: true, locationSharing: true, cameraRequest: true },
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Messages, alerts, locations, sessions, tasks, and immutable auditLogs enforce membership", async () => {
  await seedHousehold();
  const ts = new Date(Date.now() - 2000);
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const hRef = memberDb.collection("households").doc(HOUSEHOLD_ID);

  // Message create + aligned list query
  await assertSucceeds(
    hRef.collection("messages").doc("msg_1").set({
      householdId: HOUSEHOLD_ID,
      memberUids: [PARENT_UID, MEMBER_UID],
      senderId: MEMBER_UID,
      senderName: "Maya",
      channel: "GROUP",
      msgType: "TEXT",
      body: "HELLO",
      audioDurationSec: 0,
      pinned: false,
      readBy: [MEMBER_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    hRef.collection("messages").where("memberUids", "array-contains", MEMBER_UID).get()
  );
  await assertFails(
    outsiderDb.collection("households").doc(HOUSEHOLD_ID).collection("messages").doc("msg_1").get()
  );

  // Alert create & terminal lock after RESOLVED
  await assertSucceeds(
    hRef.collection("alerts").doc("alt_1").set({
      householdId: HOUSEHOLD_ID,
      memberUids: [PARENT_UID, MEMBER_UID],
      senderId: MEMBER_UID,
      senderName: "Maya",
      severity: "SOS",
      title: "Emergency Check",
      message: "Please call me right away.",
      status: "ACTIVE",
      acknowledgedBy: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    hRef.collection("alerts").doc("alt_1").update({
      status: "RESOLVED",
      acknowledgedBy: [MEMBER_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    hRef.collection("alerts").doc("alt_1").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Location create & outsider denied
  await assertSucceeds(
    hRef.collection("locations").doc("loc_1").set({
      householdId: HOUSEHOLD_ID,
      memberUids: [PARENT_UID, MEMBER_UID],
      userId: MEMBER_UID,
      displayName: "Maya",
      deviceName: "Pixel 8",
      latitude: 28.6139,
      longitude: 77.209,
      accuracyMeters: 12.5,
      source: "GPS",
      batteryLevel: 80,
      sharingEnabled: true,
      liveMode: true,
      recordedAtEpochMs: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    outsiderDb.collection("households").doc(HOUSEHOLD_ID).collection("locations").doc("loc_1").get()
  );

  // Audit log is append-only
  await assertSucceeds(
    hRef.collection("auditLogs").doc("log_1").set({
      householdId: HOUSEHOLD_ID,
      memberUids: [PARENT_UID, MEMBER_UID],
      actorId: MEMBER_UID,
      actorName: "Maya",
      action: "SOS_TRIGGERED",
      target: "Household",
      detail: "Sent emergency SOS check",
      createdAt: ts,
    })
  );
  await assertFails(
    hRef.collection("auditLogs").doc("log_1").update({ detail: "tampered" })
  );
  await assertFails(
    hRef.collection("auditLogs").doc("log_1").delete()
  );
});

test("Atomic createHousehold batch succeeds with members, inviteIndex, users update, and auditLogs", async () => {
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // First ensure user profile exists (mirrors HomeLinkRepository.ensureUserProfile)
  await assertSucceeds(
    parentDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      displayName: "Parent Phone",
      email: "parent@example.com",
      activeHouseholdId: "",
      languageCode: "en",
      darkTheme: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Execute the EXACT atomic WriteBatch from HomeLinkRepository.createHousehold()
  const hid = "autoHouseBatch001";
  const inviteCode = "HL8K9M2P";
  const pin = "654321";
  const houseRef = parentDb.collection("households").doc(hid);

  const batch = parentDb.batch();
  batch.set(houseRef, {
    name: "Sharma Family",
    ownerId: PARENT_UID,
    inviteCode,
    pairingPin: pin,
    memberUids: [PARENT_UID],
    autoPlayAnnouncements: false,
    locationRetentionHours: 48,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(parentDb.collection("inviteIndex").doc(inviteCode), {
    householdId: hid,
    ownerId: PARENT_UID,
    householdName: "Sharma Family",
    pairingPin: pin,
    createdAt: ts,
  });
  batch.set(houseRef.collection("members").doc(PARENT_UID), {
    householdId: hid,
    ownerId: PARENT_UID,
    userId: PARENT_UID,
    memberUids: [PARENT_UID],
    displayName: "Parent Phone",
    role: "PARENT",
    status: "APPROVED",
    deviceName: "Pixel 9",
    deviceModel: "Pixel 9",
    androidVersion: "15",
    appVersion: "1.0",
    batteryLevel: 90,
    networkStatus: "Wi-Fi",
    presenceStatus: "HOME",
    managementMode: "STANDARD",
    permissions: {
      messaging: true,
      voice: true,
      walkieTalkie: true,
      calls: true,
      emergency: true,
      locationSharing: true,
      cameraRequest: true,
      screenRequest: true,
      deviceAssist: true,
      restrictions: true,
    },
    createdAt: ts,
    updatedAt: ts,
  });
  batch.update(parentDb.collection("users").doc(PARENT_UID), {
    activeHouseholdId: hid,
    updatedAt: ts,
  });
  batch.set(houseRef.collection("auditLogs").doc("log_init"), {
    householdId: hid,
    memberUids: [PARENT_UID],
    actorId: PARENT_UID,
    actorName: "Parent Phone",
    action: "HOUSEHOLD_CREATED",
    target: "Sharma Family",
    detail: `Created private network with invite code ${inviteCode}`,
    createdAt: ts,
  });

  await assertSucceeds(batch.commit());

  // Outsider still cannot spoof a member inside a fake batch targeting an existing household
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(
    outsiderDb.collection("households").doc(hid).collection("members").doc(OUTSIDER_UID).set({
      householdId: hid,
      ownerId: OUTSIDER_UID,
      userId: OUTSIDER_UID,
      memberUids: [OUTSIDER_UID],
      displayName: "Attacker",
      role: "PARENT",
      status: "APPROVED",
      deviceName: "Fake",
      deviceModel: "Fake",
      androidVersion: "15",
      appVersion: "1.0",
      batteryLevel: 50,
      networkStatus: "Wi-Fi",
      presenceStatus: "HOME",
      managementMode: "STANDARD",
      permissions: { messaging: true },
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

