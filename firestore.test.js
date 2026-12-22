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

function getFieldValueDelete() {
  const paths = [require.resolve("@firebase/rules-unit-testing")];
  const firebase = require(require.resolve("firebase/compat/app", { paths })).default;
  require(require.resolve("firebase/compat/firestore", { paths }));
  return firebase.firestore.FieldValue.delete();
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

test("Business transactions validate optional revenue and cost fields cleanly", async () => {
  const deleteSentinel = getFieldValueDelete();
  const aliceDb = ownerDb();
  const txCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions");

  // Profit with revenue & cost
  await assertSucceeds(
    txCol.doc("biz_rev_1").set({
      type: "LAI",
      amount: 200000,
      signed: 200000,
      category: "Kinh doanh",
      note: "Bán hàng",
      date: "2026-12-22",
      revenue: 500000,
      cost: 300000,
      createdAt: 1797910010000,
    })
  );

  // Switch to loss updating revenue & cost
  await assertSucceeds(
    txCol.doc("biz_rev_1").update({
      type: "LO",
      amount: 100000,
      signed: -100000,
      category: "Kinh doanh",
      note: "Bán hàng",
      date: "2026-12-22",
      revenue: 500000,
      cost: 600000,
    })
  );

  // Switch back to direct mode by deleting revenue & cost
  await assertSucceeds(
    txCol.doc("biz_rev_1").update({
      type: "LAI",
      amount: 50000,
      signed: 50000,
      category: "Kinh doanh",
      note: "Bán hàng",
      date: "2026-12-22",
      revenue: deleteSentinel,
      cost: deleteSentinel,
    })
  );

  // Reject mismatched amount vs revenue/cost
  await assertFails(
    txCol.doc("biz_bad_math").set({
      type: "LAI",
      amount: 100000,
      signed: 100000,
      category: "Kinh doanh",
      note: "",
      date: "2026-12-22",
      revenue: 500000,
      cost: 300000,
    })
  );

  // Reject only revenue without cost
  await assertFails(
    txCol.doc("biz_only_rev").set({
      type: "LAI",
      amount: 100000,
      signed: 100000,
      category: "Kinh doanh",
      note: "",
      date: "2026-12-22",
      revenue: 100000,
    })
  );

  // Reject revenue/cost on THU/CHI
  await assertFails(
    txCol.doc("chi_with_rev").set({
      type: "CHI",
      amount: 100000,
      signed: -100000,
      category: "Ăn uống",
      note: "",
      date: "2026-12-22",
      revenue: 0,
      cost: 100000,
    })
  );

  // Reject break-even
  await assertFails(
    txCol.doc("biz_even").set({
      type: "LAI",
      amount: 1,
      signed: 1,
      category: "Kinh doanh",
      note: "",
      date: "2026-12-22",
      revenue: 100000,
      cost: 100000,
    })
  );
});

test("Templates, recurring, and debts enforce schema and owner isolation", async () => {
  const deleteSentinel = getFieldValueDelete();
  const aliceDb = ownerDb();
  const bobDb = testEnv.authenticatedContext(BOB_UID, OTHER_EMAIL_TOKEN).firestore();
  const tplCol = aliceDb.collection("users").doc(ALICE_UID).collection("templates");
  const recCol = aliceDb.collection("users").doc(ALICE_UID).collection("recurring");
  const debtCol = aliceDb.collection("users").doc(ALICE_UID).collection("debts");

  // Templates valid + invalid
  await assertSucceeds(
    tplCol.doc("tpl_1").set({
      name: "Ăn sáng",
      type: "CHI",
      amount: 25000,
      category: "Ăn uống",
      createdAt: 1797910020000,
    })
  );
  await assertSucceeds(tplCol.doc("tpl_1").update({ name: "Cà phê", type: "CHI", amount: 30000, category: "Ăn uống" }));
  await assertFails(tplCol.doc("tpl_bad_type").set({ name: "X", type: "LAI", amount: 1000, category: "Khác", createdAt: 0 }));
  await assertFails(tplCol.doc("tpl_long").set({ name: "a".repeat(31), type: "CHI", amount: 1000, category: "Khác", createdAt: 0 }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("templates").get());
  await assertSucceeds(tplCol.doc("tpl_1").delete());

  // Recurring valid + invalid
  await assertSucceeds(
    recCol.doc("rec_1").set({
      name: "Tiền trọ",
      type: "CHI",
      amount: 2000000,
      category: "Nhà trọ",
      dayOfMonth: 1,
      lastDoneMonth: "",
    })
  );
  await assertSucceeds(recCol.doc("rec_1").update({ lastDoneMonth: "2026-12" }));
  await assertFails(recCol.doc("rec_bad_day").set({ name: "X", type: "CHI", amount: 1000, category: "Khác", dayOfMonth: 32, lastDoneMonth: "" }));
  await assertFails(recCol.doc("rec_bad_month").set({ name: "X", type: "CHI", amount: 1000, category: "Khác", dayOfMonth: 5, lastDoneMonth: "12/2026" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recurring").get());
  await assertSucceeds(recCol.doc("rec_1").delete());

  // Debts valid + paid/unpaid toggle + invalid
  await assertSucceeds(
    debtCol.doc("debt_1").set({
      direction: "THEY_OWE",
      person: "Lan",
      amount: 100000,
      note: "Ứng tiền cơm",
      date: "2026-12-20",
      paid: false,
      createdAt: 1797910030000,
    })
  );
  await assertSucceeds(debtCol.doc("debt_1").update({ paid: true, paidDate: "2026-12-22" }));
  await assertSucceeds(debtCol.doc("debt_1").update({ paid: false, paidDate: deleteSentinel }));
  await assertFails(debtCol.doc("debt_bad_paid").set({ direction: "I_OWE", person: "An", amount: 50000, note: "", date: "2026-12-20", paid: true, createdAt: 0 }));
  await assertFails(debtCol.doc("debt_bad_dir").set({ direction: "OTHER", person: "An", amount: 50000, note: "", date: "2026-12-20", paid: false, createdAt: 0 }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("debts").get());
  await assertSucceeds(debtCol.doc("debt_1").delete());
});

test("Goals enforce schema, FieldValue.increment bounds, and owner isolation", async () => {
  const paths = [require.resolve("@firebase/rules-unit-testing")];
  const firebase = require(require.resolve("firebase/compat/app", { paths })).default;
  require(require.resolve("firebase/compat/firestore", { paths }));
  const inc = (n) => firebase.firestore.FieldValue.increment(n);

  const aliceDb = ownerDb();
  const bobDb = testEnv.authenticatedContext(BOB_UID, OTHER_EMAIL_TOKEN).firestore();
  const goalsCol = aliceDb.collection("users").doc(ALICE_UID).collection("goals");

  await assertSucceeds(
    goalsCol.doc("g_1").set({
      name: "Mua laptop",
      target: 15000000,
      saved: 0,
      deadline: "2027-06-30",
      createdAt: 1797910040000,
    })
  );
  await assertSucceeds(goalsCol.doc("g_1").update({ saved: inc(1000000) }));
  await assertSucceeds(goalsCol.doc("g_1").update({ saved: inc(-400000) }));
  await assertFails(goalsCol.doc("g_1").update({ saved: inc(-700000) })); // negative result
  await assertSucceeds(goalsCol.doc("g_1").update({ saved: inc(-600000) })); // back to 0
  await assertFails(goalsCol.doc("g_1").update({ saved: inc(-1) })); // < 0
  await assertFails(
    goalsCol.doc("g_bad_max").set({
      name: "Quá lớn",
      target: 1000000000000,
      saved: 0,
      deadline: "",
      createdAt: 0,
    })
  );
  await assertFails(
    goalsCol.doc("g_bad_deadline").set({
      name: "Sai hạn",
      target: 1000000,
      saved: 0,
      deadline: "30/06/2027",
      createdAt: 0,
    })
  );
  await assertFails(
    goalsCol.doc("g_1").update({ name: "Sửa", createdAt: 999 })
  );
  await assertSucceeds(goalsCol.doc("g_1").update({ name: "Mua laptop mới", deadline: "" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("goals").get());
  await assertSucceeds(goalsCol.doc("g_1").delete());
});

test("Category limits enforce CHI-only keys, int bounds, and owner isolation", async () => {
  const aliceDb = ownerDb();
  const bobDb = testEnv.authenticatedContext(BOB_UID, OTHER_EMAIL_TOKEN).firestore();
  const settingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("categoryLimits");

  // Valid create and read
  await assertSucceeds(
    settingsRef.set({
      limits: {
        "Ăn uống": 100000,
        "Đi lại": 500000,
        "Khác": 200000,
      },
    })
  );
  await assertSucceeds(settingsRef.get());

  // Valid update including empty map
  await assertSucceeds(settingsRef.set({ limits: { "Ăn uống": 150000 } }));
  await assertSucceeds(settingsRef.set({ limits: {} }));

  // Reject non-CHI category key (e.g. THU or business or arbitrary)
  await assertFails(settingsRef.set({ limits: { "Lương": 5000000 } }));
  await assertFails(settingsRef.set({ limits: { "Kinh doanh": 500000 } }));
  await assertFails(settingsRef.set({ limits: { "Unknown": 50000 } }));

  // Reject zero, negative, string, or exceeding max bound
  await assertFails(settingsRef.set({ limits: { "Ăn uống": 0 } }));
  await assertFails(settingsRef.set({ limits: { "Ăn uống": -1000 } }));
  await assertFails(settingsRef.set({ limits: { "Ăn uống": "100000" } }));
  await assertFails(settingsRef.set({ limits: { "Ăn uống": 1000000000000 } }));

  // Reject extra top-level fields or wrong type
  await assertFails(settingsRef.set({ limits: {}, extra: true }));
  await assertFails(settingsRef.set({ limits: [] }));
  await assertFails(settingsRef.set({}));

  // Cross-user denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("categoryLimits")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("categoryLimits")
      .set({ limits: { "Ăn uống": 1000 } })
  );

  // Owner can delete categoryLimits (while profile remains undeletable)
  await assertSucceeds(settingsRef.delete());
});

test("Custom categories, payday, emergencyFund, and streak enforce validation and owner isolation", async () => {
  const aliceDb = ownerDb();
  const bobDb = testEnv.authenticatedContext(BOB_UID, OTHER_EMAIL_TOKEN).firestore();
  const settings = aliceDb.collection("users").doc(ALICE_UID).collection("settings");

  // Categories
  const defaultChi = [
    "Ăn uống", "Đi lại", "Nhà trọ", "Hóa đơn", "Học tập",
    "Mua sắm", "Giải trí", "Sức khỏe", "Khác", "Cà phê",
  ];
  const defaultThu = ["Tiền đầu tháng", "Lương", "Gia đình cho", "Thưởng", "Khác"];
  await assertSucceeds(
    settings.doc("categories").set({
      thu: defaultThu,
      chi: defaultChi,
      hidden: ["Giải trí"],
    })
  );
  // Category limit accepts custom CHI category once present in settings/categories.chi
  await assertSucceeds(
    settings.doc("categoryLimits").set({ limits: { "Cà phê": 300000 } })
  );
  await assertFails(
    settings.doc("categoryLimits").set({ limits: { "Không tồn tại": 300000 } })
  );
  // Locked categories cannot be hidden or removed
  await assertFails(
    settings.doc("categories").set({ thu: defaultThu, chi: defaultChi, hidden: ["Khác"] })
  );
  await assertFails(
    settings.doc("categories").set({ thu: ["Khác"], chi: defaultChi, hidden: [] })
  );
  await assertFails(settings.doc("categories").delete());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("categories").get()
  );

  // Payday
  await assertSucceeds(settings.doc("payday").set({ day: 25 }));
  await assertSucceeds(settings.doc("payday").update({ day: 31 }));
  await assertFails(settings.doc("payday").set({ day: 0 }));
  await assertFails(settings.doc("payday").set({ day: 32 }));
  await assertFails(settings.doc("payday").set({ day: "25" }));
  await assertFails(settings.doc("payday").set({ day: 25, extra: 1 }));
  await assertSucceeds(settings.doc("payday").delete());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("payday").get()
  );

  // Emergency Fund
  await assertSucceeds(
    settings.doc("emergencyFund").set({ mode: "GOAL", goalId: "g_1", manualAmount: 0 })
  );
  await assertSucceeds(
    settings.doc("emergencyFund").update({ mode: "MANUAL", goalId: "", manualAmount: 10000000 })
  );
  await assertFails(
    settings.doc("emergencyFund").set({ mode: "INVALID", goalId: "", manualAmount: 0 })
  );
  await assertFails(
    settings.doc("emergencyFund").set({ mode: "MANUAL", goalId: "", manualAmount: -1 })
  );
  await assertSucceeds(settings.doc("emergencyFund").delete());

  // Streak
  await assertSucceeds(
    settings.doc("streak").set({ categories: ["Giải trí", "Mua sắm"], bestDays: 5 })
  );
  await assertSucceeds(
    settings.doc("streak").update({ bestDays: 12 })
  );
  await assertFails(
    settings.doc("streak").set({ categories: "Giải trí", bestDays: 0 })
  );
  await assertFails(
    settings.doc("streak").set({ categories: [], bestDays: -1 })
  );
  await assertSucceeds(settings.doc("streak").delete());
});

test("Wishlist enforces schema, immutable createdAt, and owner isolation", async () => {
  const aliceDb = ownerDb();
  const bobDb = testEnv.authenticatedContext(BOB_UID, OTHER_EMAIL_TOKEN).firestore();
  const wishlist = aliceDb.collection("users").doc(ALICE_UID).collection("wishlist");

  await assertSucceeds(
    wishlist.doc("w_1").set({
      name: "Tai nghe mới",
      price: 1200000,
      createdAt: 1797910050000,
      bought: false,
    })
  );
  await assertSucceeds(
    wishlist.doc("w_1").update({ name: "Tai nghe Sony", price: 1500000, bought: true })
  );
  await assertFails(wishlist.doc("w_1").update({ createdAt: 123 }));
  await assertFails(
    wishlist.doc("w_bad_name").set({ name: "", price: 1000, createdAt: 0, bought: false })
  );
  await assertFails(
    wishlist.doc("w_bad_price").set({ name: "A", price: 0, createdAt: 0, bought: false })
  );
  await assertFails(
    wishlist.doc("w_bad_len").set({ name: "x".repeat(61), price: 1000, createdAt: 0, bought: false })
  );
  await assertFails(
    wishlist.doc("w_extra").set({ name: "A", price: 1000, createdAt: 0, bought: false, extra: true })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("wishlist").get()
  );
  await assertSucceeds(wishlist.doc("w_1").delete());
});

test("Capital entries enforce schema, immutable createdAt, and owner isolation", async () => {
  const aliceDb = ownerDb();
  const bobDb = testEnv.authenticatedContext(BOB_UID, OTHER_EMAIL_TOKEN).firestore();
  const capital = aliceDb.collection("users").doc(ALICE_UID).collection("capital");

  // Valid VON and RUT create
  await assertSucceeds(
    capital.doc("cap_1").set({
      type: "VON",
      amount: 500000,
      date: "2026-12-22",
      note: "Bỏ vốn nhập hàng",
      createdAt: 1797910060000,
    })
  );
  await assertSucceeds(
    capital.doc("cap_2").set({
      type: "RUT",
      amount: 100000,
      date: "2026-12-23",
      note: "",
      createdAt: 1797910061000,
    })
  );
  await assertSucceeds(capital.doc("cap_1").get());
  await assertSucceeds(capital.get());

  // Valid update (createdAt unchanged)
  await assertSucceeds(
    capital.doc("cap_1").update({ type: "VON", amount: 600000, date: "2026-12-22", note: "Cập nhật" })
  );

  // Reject mutating createdAt
  await assertFails(capital.doc("cap_1").update({ createdAt: 123 }));

  // Reject invalid type, amount, date, note length, extra field
  await assertFails(
    capital.doc("cap_bad_type").set({ type: "LAI", amount: 10000, date: "2026-12-22", note: "", createdAt: 0 })
  );
  await assertFails(
    capital.doc("cap_zero").set({ type: "VON", amount: 0, date: "2026-12-22", note: "", createdAt: 0 })
  );
  await assertFails(
    capital.doc("cap_neg").set({ type: "RUT", amount: -5000, date: "2026-12-22", note: "", createdAt: 0 })
  );
  await assertFails(
    capital.doc("cap_max").set({ type: "VON", amount: 1000000000000, date: "2026-12-22", note: "", createdAt: 0 })
  );
  await assertFails(
    capital.doc("cap_date").set({ type: "VON", amount: 5000, date: "22/12/2026", note: "", createdAt: 0 })
  );
  await assertFails(
    capital.doc("cap_note").set({ type: "VON", amount: 5000, date: "2026-12-22", note: "x".repeat(101), createdAt: 0 })
  );
  await assertFails(
    capital.doc("cap_extra").set({ type: "VON", amount: 5000, date: "2026-12-22", note: "", createdAt: 0, signed: 5000 })
  );

  // Reject non-owner
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("capital").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("capital").doc("cap_bob").set({
      type: "VON", amount: 5000, date: "2026-12-22", note: "", createdAt: 0,
    })
  );

  // Owner can delete
  await assertSucceeds(capital.doc("cap_1").delete());
  await assertSucceeds(capital.doc("cap_2").delete());
});


