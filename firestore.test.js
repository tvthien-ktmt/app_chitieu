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

function validThu() {
  return {
    type: "THU",
    amount: 5000000,
    signed: 5000000,
    category: "Lương",
    note: "Lương tháng 12",
    date: "2026-12-01",
  };
}

function validChi() {
  return {
    type: "CHI",
    amount: 35000,
    signed: -35000,
    category: "Ăn uống",
    note: "Phở sáng",
    date: "2026-12-22",
  };
}

test("Unauthenticated user cannot read or write transactions or limits", async () => {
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
});

test("Cross-user access is strictly denied", async () => {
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
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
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
      .collection("limits")
      .doc("2026-12")
      .set({ amount: 5000000 })
  );
});

test("Owner can create, query, update, and delete valid transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions");

  // Create THU, CHI, LAI, LO
  await assertSucceeds(txCol.doc("tx_thu").set(validThu()));
  await assertSucceeds(txCol.doc("tx_chi").set(validChi()));
  await assertSucceeds(
    txCol.doc("tx_lai").set({
      type: "LAI",
      amount: 300000,
      signed: 300000,
      category: "Kinh doanh",
      note: "Bán hàng sáng",
      date: "2026-12-22",
    })
  );
  await assertSucceeds(
    txCol.doc("tx_lo").set({
      type: "LO",
      amount: 50000,
      signed: -50000,
      category: "Kinh doanh",
      note: "",
      date: "2026-12-22",
    })
  );

  // Month range query matches Kotlin repository
  await assertSucceeds(
    txCol.where("date", ">=", "2026-12-01").where("date", "<", "2027-01-01").get()
  );

  // Carry query filter matches Kotlin repository
  await assertSucceeds(txCol.where("date", "<", "2026-12-01").get());

  // Full update with recalculated signed succeeds
  await assertSucceeds(
    txCol.doc("tx_chi").set({
      type: "CHI",
      amount: 40000,
      signed: -40000,
      category: "Ăn uống",
      note: "Phở đặc biệt",
      date: "2026-12-22",
    })
  );

  // Delete succeeds
  await assertSucceeds(txCol.doc("tx_chi").delete());
});

test("Invalid transaction payloads are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions");

  // Wrong signed sign
  await assertFails(
    txCol.doc("bad_sign_1").set({ ...validChi(), signed: 35000 })
  );
  await assertFails(
    txCol.doc("bad_sign_2").set({ ...validThu(), signed: -5000000 })
  );
  // Zero or negative or overflow amount
  await assertFails(
    txCol.doc("bad_amt_0").set({ ...validThu(), amount: 0, signed: 0 })
  );
  await assertFails(
    txCol.doc("bad_amt_neg").set({ ...validThu(), amount: -100, signed: -100 })
  );
  await assertFails(
    txCol.doc("bad_amt_big").set({
      ...validThu(),
      amount: 1000000000000,
      signed: 1000000000000,
    })
  );
  // Invalid type
  await assertFails(
    txCol.doc("bad_type").set({ ...validThu(), type: "OTHER" })
  );
  // Ghost field / id field rejected
  await assertFails(
    txCol.doc("bad_extra").set({ ...validThu(), extra: true })
  );
  await assertFails(
    txCol.doc("bad_id_field").set({ ...validThu(), id: "bad_id_field" })
  );
  // Note too long (>100)
  await assertFails(
    txCol.doc("bad_note").set({ ...validThu(), note: "a".repeat(101) })
  );
  // Invalid date format
  await assertFails(
    txCol.doc("bad_date").set({ ...validThu(), date: "22/12/2026" })
  );
  // Business type with wrong category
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
  // Float amount rejected (must be int)
  await assertFails(
    txCol.doc("bad_float").set({ ...validThu(), amount: 100.5, signed: 100.5 })
  );
});

test("Owner can manage monthly limits; invalid limits rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const limitsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("limits");

  await assertSucceeds(limitsCol.doc("2026-12").set({ amount: 3000000 }));
  await assertSucceeds(limitsCol.doc("2026-12").get());
  await assertSucceeds(limitsCol.doc("2026-12").set({ amount: 4000000 }));
  await assertSucceeds(limitsCol.doc("2026-12").delete());

  // Invalid limit amounts
  await assertFails(limitsCol.doc("2026-12").set({ amount: 0 }));
  await assertFails(limitsCol.doc("2026-12").set({ amount: -10 }));
  await assertFails(
    limitsCol.doc("2026-12").set({ amount: 1000000000000 })
  );
  await assertFails(limitsCol.doc("2026-12").set({ amount: 1000, extra: 1 }));
  // Invalid month ID format
  await assertFails(limitsCol.doc("2026-13").set({ amount: 1000000 }));
  await assertFails(limitsCol.doc("bad-id").set({ amount: 1000000 }));
});
