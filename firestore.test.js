const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_parent_1";
const BOB_UID = "bob_parent_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validChildPayload(ts) {
  return {
    name: "Maya",
    avatarColor: "TEAL",
    deviceModel: "Pixel 8a",
    pairingCode: "KG4829",
    deviceLocked: false,
    lockMessage: "Time to take a break!",
    dailyLimitMinutes: 120,
    usedMinutesToday: 45,
    bonusMinutesToday: 0,
    batteryLevel: 84,
    charging: false,
    safeSearchEnabled: true,
    blockedCategories: ["ADULT", "GAMBLING"],
    blockedDomains: ["example-blocked.com"],
    allowedDomains: ["khanacademy.org"],
    flaggedKeywords: ["self-harm"],
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write any family collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("children").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("children")
      .doc("child_1")
      .set(validChildPayload(now))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("alerts").get()
  );
});

test("Family profile creation, update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      parentPin: "4829",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      parentPin: "9912",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid PIN format (non-digits)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      parentPin: "abcd",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("ChildDevice create, parent policy update, child telemetry update, and shadow-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const childRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("children")
    .doc("child_1");

  await assertSucceeds(childRef.set(validChildPayload(created)));

  // List own children succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("children").get()
  );

  // Parent updates lock & daily limit
  await assertSucceeds(
    childRef.update({
      deviceLocked: true,
      dailyLimitMinutes: 90,
      lockMessage: "Dinner time!",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Child telemetry & GPS update
  await assertSucceeds(
    childRef.update({
      batteryLevel: 72,
      charging: true,
      usedMinutesToday: 60,
      lastLatitude: 37.7749,
      lastLongitude: -122.4194,
      lastLocationLabel: "Home Safe Zone",
      lastAccuracyMeters: 12.5,
      lastSeenAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    childRef.update({
      deviceLocked: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject storing @DocumentId `id` inside document body
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("children")
      .doc("child_2")
      .set({
        ...validChildPayload(created),
        id: "child_2",
      })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    childRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("children")
      .doc("child_1")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("children").get()
  );
});

test("AppRules, DowntimeSchedules, Geofences, and LocationLogs require parent child doc & enforce schemas", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const childRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("children")
    .doc("child_1");

  // Orphaned rule creation before child exists must fail
  await assertFails(
    childRef.collection("appRules").doc("rule_1").set({
      appName: "YouTube",
      packageName: "com.google.android.youtube",
      category: "VIDEO",
      blocked: false,
      dailyLimitMinutes: 45,
      usedMinutesToday: 20,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(childRef.set(validChildPayload(created)));

  // AppRule create & updates
  await assertSucceeds(
    childRef.collection("appRules").doc("rule_1").set({
      appName: "YouTube",
      packageName: "com.google.android.youtube",
      category: "VIDEO",
      blocked: false,
      dailyLimitMinutes: 45,
      usedMinutesToday: 20,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    childRef.collection("appRules").doc("rule_1").update({
      blocked: true,
      dailyLimitMinutes: 30,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(childRef.collection("appRules").get());

  // DowntimeSchedule create & update
  await assertSucceeds(
    childRef.collection("schedules").doc("sched_1").set({
      title: "Bedtime",
      startHour: 21,
      startMinute: 0,
      endHour: 7,
      endMinute: 0,
      daysMask: [1, 2, 3, 4, 5, 6, 7],
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    childRef.collection("schedules").doc("sched_1").update({
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // GeofenceZone create & update
  await assertSucceeds(
    childRef.collection("geofences").doc("zone_home").set({
      name: "Home",
      latitude: 37.7749,
      longitude: -122.4194,
      radiusMeters: 250,
      enabled: true,
      alertOnEnter: true,
      alertOnExit: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    childRef.collection("geofences").doc("zone_bad").set({
      name: "Too Huge",
      latitude: 37.7749,
      longitude: -122.4194,
      radiusMeters: 50000,
      enabled: true,
      alertOnEnter: true,
      alertOnExit: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // LocationLog create succeeds, update forbidden (immutable audit trail)
  await assertSucceeds(
    childRef.collection("locationLogs").doc("log_1").set({
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 15.0,
      label: "Arrived at Home",
      zoneStatus: "INSIDE_SAFE_ZONE",
      createdAt: created,
    })
  );
  await assertFails(
    childRef.collection("locationLogs").doc("log_1").update({
      label: "Tampered",
    })
  );
});

test("SafetyAlerts support resolution and terminal state locking on extra-time requests", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const childRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("children")
    .doc("child_1");
  await assertSucceeds(childRef.set(validChildPayload(created)));

  const alertRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("alerts")
    .doc("alert_req_1");

  await assertSucceeds(
    alertRef.set({
      childId: "child_1",
      childName: "Maya",
      alertType: "TIME_REQUEST",
      severity: "MEDIUM",
      title: "Extra time requested",
      detail: "Maya requested +15 minutes for homework",
      resolved: false,
      requestMinutes: 15,
      requestStatus: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Approve PENDING request
  await assertSucceeds(
    alertRef.update({
      requestStatus: "APPROVED",
      resolved: true,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Terminal state lock: cannot flip APPROVED back to DENIED
  await assertFails(
    alertRef.update({
      requestStatus: "DENIED",
      resolved: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("LiveMonitorSession enforces schema, parent controls, child media updates, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const childRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("children")
    .doc("child_1");
  await assertSucceeds(childRef.set(validChildPayload(created)));

  const sessionRef = childRef.collection("liveSessions").doc("current");

  await assertSucceeds(
    sessionRef.set({
      active: true,
      videoEnabled: true,
      audioEnabled: true,
      cameraFacing: "BACK",
      flashlightOn: false,
      childStreaming: false,
      streamStatus: "CONNECTING",
      frameBase64: "",
      frameSeq: 0,
      audioBase64: "",
      audioSeq: 0,
      audioLevel: 0.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Parent toggles front camera & flashlight off
  await assertSucceeds(
    sessionRef.update({
      cameraFacing: "FRONT",
      flashlightOn: false,
      audioEnabled: true,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Child streams compressed frame + audio chunk
  await assertSucceeds(
    sessionRef.update({
      childStreaming: true,
      streamStatus: "LIVE",
      frameBase64: "AAAA",
      frameSeq: 1,
      audioBase64: "BBBB",
      audioSeq: 1,
      audioLevel: 0.42,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid cameraFacing enum
  await assertFails(
    sessionRef.update({
      cameraFacing: "SIDEWAYS",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user access
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("children")
      .doc("child_1")
      .collection("liveSessions")
      .doc("current")
      .get()
  );
});

