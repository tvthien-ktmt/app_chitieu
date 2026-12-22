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
const OWNER_EMAIL = "tvthiendutudn@gmail.com";
const OWNER_TOKEN = { email: OWNER_EMAIL, email_verified: true };
const OTHER_EMAIL_TOKEN = { email: "other@example.com", email_verified: true };
const UNVERIFIED_OWNER_TOKEN = { email: OWNER_EMAIL, email_verified: false };

function ownerDb() {
  return testEnv.authenticatedContext(ALICE_UID, OWNER_TOKEN).firestore();
}

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function validThu(withCreatedAt = true) {
  const doc = {
    type: "THU",
    amount: 5000000,
    signed: 5000000,
    category: "Lương",
    note: "Lương tháng 12",
    date: "2026-12-01",
  };
  if (withCreatedAt) {
    doc.createdAt = 1797910000000;
  }
  return doc;
}

function validChi(withCreatedAt = true) {
  const doc = {
    type: "CHI",
    amount: 35000,
    signed: -35000,
    category: "Ăn uống",
    note: "Phở sáng",
    date: "2026-12-22",
  };
  if (withCreatedAt) {
    doc.createdAt = 1797910001000;
  }
  return doc;
}

test("Unauthenticated user cannot read or write transactions, limits, or profile", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set(validThu())
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("limits")
      .doc("2026-12")
      .set({ amount: 3000000 })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("profile")
      .get()
  );
});

test("Cross-user access is strictly denied across transactions, limits, and profile", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("tx_bob")
      .set(validThu());
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("limits")
      .doc("2026-12")
      .set({ amount: 2000000 });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("settings")
      .doc("profile")
      .set({ name: "Bob" });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, OWNER_TOKEN).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("transactions").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("tx_bob")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("tx_bob")
      .update({ amount: 1000, signed: 1000 })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("tx_bob")
      .delete()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("limits")
      .doc("2026-12")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("settings")
      .doc("profile")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("settings")
      .doc("profile")
      .set({ name: "Hacked" })
  );
});

test("Owner can create, update with immutable createdAt, and edit legacy docs without createdAt", async () => {
  const aliceDb = ownerDb();
  const txCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions");

  // New doc with createdAt
  await assertSucceeds(txCol.doc("tx_new").set(validChi(true)));
  // Partial update without touching createdAt succeeds
  await assertSucceeds(
    txCol.doc("tx_new").update({
      type: "CHI",
      amount: 40000,
      signed: -40000,
      category: "Ăn uống",
      note: "Phở đặc biệt",
      date: "2026-12-22",
    })
  );
  // Trying to mutate createdAt must fail
  await assertFails(
    txCol.doc("tx_new").update({
      createdAt: 999,
    })
  );
  // Legacy doc without createdAt can still be created/read/updated
  await assertSucceeds(txCol.doc("tx_legacy").set(validThu(false)));
  await assertSucceeds(
    txCol.doc("tx_legacy").update({
      type: "THU",
      amount: 5100000,
      signed: 5100000,
      category: "Lương",
      note: "Cập nhật",
      date: "2026-12-01",
    })
  );
  // Reject invalid createdAt values
  await assertFails(
    txCol.doc("tx_bad_ts_neg").set({ ...validThu(false), createdAt: -1 })
  );
  await assertFails(
    txCol.doc("tx_bad_ts_str").set({ ...validThu(false), createdAt: "now" })
  );

  // Month range & carry queries
  await assertSucceeds(
    txCol.where("date", ">=", "2026-12-01").where("date", "<", "2027-01-01").get()
  );
  await assertSucceeds(txCol.where("date", "<", "2026-12-01").get());
  await assertSucceeds(txCol.doc("tx_new").delete());
});

test("Invalid transaction payloads are rejected", async () => {
  const aliceDb = ownerDb();
  const txCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions");

  await assertFails(
    txCol.doc("bad_sign_1").set({ ...validChi(), signed: 35000 })
  );
  await assertFails(
    txCol.doc("bad_amt_0").set({ ...validThu(), amount: 0, signed: 0 })
  );
  await assertFails(
    txCol.doc("bad_type").set({ ...validThu(), type: "OTHER" })
  );
  await assertFails(
    txCol.doc("bad_extra").set({ ...validThu(), extra: true })
  );
  await assertFails(
    txCol.doc("bad_note").set({ ...validThu(), note: "a".repeat(101) })
  );
  await assertFails(
    txCol.doc("bad_date").set({ ...validThu(), date: "22/12/2026" })
  );
  await assertFails(
    txCol.doc("bad_biz_cat").set({
      type: "LAI",
      amount: 100000,
      signed: 100000,
      category: "Khác",
      note: "",
      date: "2026-12-22",
    })
  );
});

test("Owner can manage monthly limits and custom profile name; invalid inputs rejected", async () => {
  const aliceDb = ownerDb();
  const limitsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("limits");
  const settingsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings");

  await assertSucceeds(limitsCol.doc("2026-12").set({ amount: 3000000 }));
  await assertSucceeds(limitsCol.doc("2026-12").delete());
  await assertFails(limitsCol.doc("2026-12").set({ amount: 0 }));

  // Profile name rules
  await assertSucceeds(settingsCol.doc("profile").set({ name: "Minh" }));
  await assertSucceeds(settingsCol.doc("profile").get());
  await assertSucceeds(settingsCol.doc("profile").update({ name: "Minh Nguyễn" }));
  await assertFails(settingsCol.doc("profile").set({ name: "" }));
  await assertFails(settingsCol.doc("profile").set({ name: "a".repeat(41) }));
  await assertFails(settingsCol.doc("profile").set({ name: "Minh", extra: true }));
  await assertFails(settingsCol.doc("other").set({ name: "Minh" }));
  await assertFails(settingsCol.doc("profile").delete());
});

test("Non-owner email and unverified owner email are strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_owner")
      .set(validThu());
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("limits")
      .doc("2026-12")
      .set({ amount: 3000000 });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("profile")
      .set({ name: "Chủ ví" });
  });

  const wrongEmailDb = testEnv
    .authenticatedContext(ALICE_UID, OTHER_EMAIL_TOKEN)
    .firestore();
  const unverifiedDb = testEnv
    .authenticatedContext(ALICE_UID, UNVERIFIED_OWNER_TOKEN)
    .firestore();

  for (const db of [wrongEmailDb, unverifiedDb]) {
    await assertFails(
      db.collection("users").doc(ALICE_UID).collection("transactions").get()
    );
    await assertFails(
      db
        .collection("users")
        .doc(ALICE_UID)
        .collection("transactions")
        .doc("tx_new")
        .set(validChi())
    );
    await assertFails(
      db.collection("users").doc(ALICE_UID).collection("limits").doc("2026-12").get()
    );
    await assertFails(
      db
        .collection("users")
        .doc(ALICE_UID)
        .collection("limits")
        .doc("2026-12")
        .set({ amount: 1000000 })
    );
    await assertFails(
      db.collection("users").doc(ALICE_UID).collection("settings").doc("profile").get()
    );
    await assertFails(
      db
        .collection("users")
        .doc(ALICE_UID)
        .collection("settings")
        .doc("profile")
        .set({ name: "Hacker" })
    );
  }
});
