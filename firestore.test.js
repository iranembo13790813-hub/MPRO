const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validServerPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 10000);
  return {
    userId,
    name: "Cloudflare Edge 1",
    protocol: "VLESS",
    host: "104.16.132.229",
    port: 443,
    rawUri: "104.16.132.229:443",
    countryCode: "CF",
    countryNameFa: "کلودفلر",
    favorite: true,
    pingMs: 68,
    score: 92.5,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validSubPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 10000);
  return {
    userId,
    name: "Main Feed",
    url: "https://example.com/sub.txt",
    enabled: true,
    serverCount: 42,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPrefsPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 10000);
  return {
    userId,
    themeMode: "DARK",
    dnsProvider: "CLOUDFLARE_DOH",
    customDnsUrl: "https://1.1.1.1/dns-query",
    preferredProtocol: "",
    killSwitch: true,
    blockIpv6Leak: true,
    autoFailover: true,
    fragmentEnabled: true,
    fragmentLength: "100-200",
    testConcurrency: 80,
    testTimeoutMs: 4000,
    testUrl: "https://www.gstatic.com/generate_204",
    autoUpdateHours: 6,
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("servers").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("servers")
      .doc("srv_1")
      .set(validServerPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscriptions")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .get()
  );
});

test("Owner can list empty subcollections and create/update/delete servers", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const serversCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("servers");

  // Empty list must succeed
  await assertSucceeds(serversCol.get());

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(
    serversCol.doc("srv_abc123").set(validServerPayload(ALICE_UID))
  );

  // Valid partial update keeping userId and createdAt immutable
  await assertSucceeds(
    serversCol.doc("srv_abc123").update({
      name: "Cloudflare Fast",
      favorite: false,
      pingMs: 54,
      score: 96.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    serversCol.doc("srv_abc123").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject extra `id` field on fresh document create
  await assertFails(
    serversCol
      .doc("srv_with_id")
      .set(validServerPayload(ALICE_UID, { id: "srv_with_id" }))
  );

  // Reject future timestamp
  await assertFails(
    serversCol
      .doc("srv_future")
      .set(
        validServerPayload(ALICE_UID, {
          createdAt: new Date(Date.now() + 60000),
        })
      )
  );

  // Reject invalid port
  await assertFails(
    serversCol
      .doc("srv_bad_port")
      .set(validServerPayload(ALICE_UID, { port: 70000 }))
  );

  // Owner can delete
  await assertSucceeds(serversCol.doc("srv_abc123").delete());
});

test("Owner can CRUD subscriptions with URL validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const subsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("subscriptions");

  await assertSucceeds(subsCol.get());
  await assertSucceeds(subsCol.doc("sub_hash1").set(validSubPayload(ALICE_UID)));

  await assertSucceeds(
    subsCol.doc("sub_hash1").update({
      enabled: false,
      serverCount: 100,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject non-http(s) URL
  await assertFails(
    subsCol
      .doc("sub_bad")
      .set(validSubPayload(ALICE_UID, { url: "ftp://bad.example/sub" }))
  );

  await assertSucceeds(subsCol.doc("sub_hash1").delete());
});

test("Owner can create and update preferences only at doc ID 'preferences'", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const settingsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings");

  await assertSucceeds(
    settingsCol.doc("preferences").set(validPrefsPayload(ALICE_UID))
  );

  await assertSucceeds(
    settingsCol.doc("preferences").update({
      themeMode: "LIGHT",
      testConcurrency: 120,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Wrong document ID rejected
  await assertFails(
    settingsCol.doc("other").set(validPrefsPayload(ALICE_UID))
  );

  // Out-of-bounds concurrency rejected
  await assertFails(
    settingsCol.doc("preferences").update({
      testConcurrency: 500,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user read, list, update, and delete are strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const bobDb = ctx.firestore();
    await bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("servers")
      .doc("bob_srv")
      .set(validServerPayload(BOB_UID));
    await bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("subscriptions")
      .doc("bob_sub")
      .set(validSubPayload(BOB_UID));
    await bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("settings")
      .doc("preferences")
      .set(validPrefsPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("servers").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("servers")
      .doc("bob_srv")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("servers")
      .doc("bob_srv")
      .update({ favorite: false, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("subscriptions")
      .doc("bob_sub")
      .delete()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("settings")
      .doc("preferences")
      .get()
  );
});

test("Root catch-all denies arbitrary collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("arbitrary").doc("doc1").set({ a: 1 }));
  await assertFails(aliceDb.collection("arbitrary").get());
});
