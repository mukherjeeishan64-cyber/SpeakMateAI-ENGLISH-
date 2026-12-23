const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-speakmate-website-rules";
const USER_UID = "user_123";
const STAFF_UID = "staff_456";
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "ishanmukherjee60@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function sampleWebsiteConfig(updatedBy, overrides = {}) {
  return {
    appName: "SpeakMate AI",
    versionName: "1.0.0",
    versionCode: 1,
    apkDownloadUrl: "https://example.com/speakmate.apk",
    logoUrl: "assets/logo.png",
    supportEmail: "support@speakmate.app",
    updatedBy,
    updatedAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./website/firestore.rules", "utf8");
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

test("website/firestore.rules allows public read on website_config/main only and default-denies all other collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const userDb = testEnv.authenticatedContext(USER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("website_config").doc("main").set(sampleWebsiteConfig(ADMIN_UID));
    await db.collection("website_config").doc("other").set({ private: true });
    await db.collection("users").doc(USER_UID).set({ username: "Alice" });
    await db.collection("subscriptions").doc(USER_UID).set({ active: true });
    await db.collection("ai_daily_usage").doc(`${USER_UID}_2026-12-22`).set({ count: 1 });
    await db.collection("gamification_events").doc("ev_1").set({ xp: 10 });
  });

  await assertSucceeds(unauthDb.collection("website_config").doc("main").get());
  await assertSucceeds(userDb.collection("website_config").doc("main").get());
  await assertFails(unauthDb.collection("website_config").doc("other").get());
  await assertFails(userDb.collection("website_config").doc("other").get());

  for (const db of [unauthDb, userDb, adminDb]) {
    await assertFails(db.collection("users").doc(USER_UID).get());
    await assertFails(db.collection("subscriptions").doc(USER_UID).get());
    await assertFails(db.collection("ai_daily_usage").doc(`${USER_UID}_2026-12-22`).get());
    await assertFails(db.collection("gamification_events").doc("ev_1").get());
    await assertFails(db.collection("custom_lessons").doc("pub_1").get());
  }
});

test("website/firestore.rules validates admins.aiAccessAuthorized as bool, invalid IDs, forged claims, and missing/unverified email_verified", async () => {
  const userDb = testEnv.authenticatedContext(USER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const forgedDb = testEnv
    .authenticatedContext("attacker_1", {
      admin: true,
      role: "ADMIN",
      email: "attacker@example.com",
      email_verified: true,
    })
    .firestore();
  const unverifiedDb = testEnv
    .authenticatedContext("attacker_2", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const missingVerifiedDb = testEnv
    .authenticatedContext("attacker_3", {
      email: ADMIN_EMAIL,
    })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "IshanMukherjee60@gmail.com", email_verified: true })
    .firestore();

  // Primary Admin manages admins with strict boolean aiAccessAuthorized & valid doc ID
  await assertSucceeds(adminDb.collection("admins").doc(STAFF_UID).set({ userId: STAFF_UID, role: "STAFF", aiAccessAuthorized: false }));
  await assertFails(adminDb.collection("admins").doc(STAFF_UID).update({ aiAccessAuthorized: "true" }));
  await assertFails(adminDb.collection("admins").doc("bad.id").set({ userId: "bad.id", role: "STAFF" }));
  await assertSucceeds(adminDb.collection("admins").get());

  // Self read allowed for Staff; list/write/delete denied for Staff, regular user, forged claims, and unverified/missing email_verified
  await assertSucceeds(staffDb.collection("admins").doc(STAFF_UID).get());
  await assertFails(staffDb.collection("admins").get());
  for (const db of [userDb, staffDb, forgedDb, unverifiedDb, missingVerifiedDb]) {
    await assertFails(db.collection("admins").doc("x").set({ userId: "x", role: "STAFF" }));
    await assertFails(db.collection("admins").doc(STAFF_UID).delete());
    await assertFails(db.collection("website_config").doc("main").set(sampleWebsiteConfig("bad")));
  }

  // Primary Admin delete and client-supplied timestamp denied on website_config/main
  await assertFails(adminDb.collection("website_config").doc("main").set(sampleWebsiteConfig(ADMIN_UID)));
  await assertFails(adminDb.collection("website_config").doc("main").delete());

  // Primary Admin can delete admin entries
  await assertSucceeds(adminDb.collection("admins").doc(STAFF_UID).delete());
});

function toFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  }
  if (typeof val === "string") return { stringValue: val };
  if (Array.isArray(val)) return { arrayValue: { values: val.map(toFirestoreValue) } };
  if (typeof val === "object") {
    const fields = {};
    for (const [k, v] of Object.entries(val)) fields[k] = toFirestoreValue(v);
    return { mapValue: { fields } };
  }
  throw new Error(`Unsupported value type: ${typeof val}`);
}

function makeEmulatorJwt(sub, email, emailVerified = true) {
  const b64 = (obj) => Buffer.from(JSON.stringify(obj)).toString("base64url");
  return `${b64({ alg: "none", typ: "JWT" })}.${b64({ sub, user_id: sub, email, email_verified: emailVerified })}.`;
}

async function commitWebsiteConfig(fields, { uid = ADMIN_UID, email = ADMIN_EMAIL, emailVerified = true } = {}) {
  const docName = `projects/${PROJECT_ID}/databases/(default)/documents/website_config/main`;
  const url = `http://${emulatorHost}:${emulatorPort}/v1/projects/${PROJECT_ID}/databases/(default)/documents:commit`;
  const fsFields = {};
  for (const [k, v] of Object.entries(fields)) fsFields[k] = toFirestoreValue(v);
  const res = await fetch(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${makeEmulatorJwt(uid, email, emailVerified)}`,
    },
    body: JSON.stringify({
      writes: [
        {
          update: { name: docName, fields: fsFields },
          updateTransforms: [{ fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }],
        },
      ],
    }),
  });
  return { status: res.status, ok: res.ok, body: await res.text() };
}

test("website/firestore.rules validates nested screenshots/faqs/legal schemas and max-capacity website_config/main payload", async () => {
  const assert = require("node:assert/strict");
  const baseFields = (overrides = {}) => ({
    appName: "SpeakMate AI",
    versionName: "10.0",
    versionCode: 10,
    apkDownloadUrl: "https://example.com/speakmate.apk",
    logoUrl: "assets/logo-192.png",
    supportEmail: "support@speakmate.app",
    updatedBy: ADMIN_UID,
    ...overrides,
  });
  const makeShot = (i, overrides = {}) => ({
    id: `shot-${i}`,
    type: "mockup",
    title: `Screen ${i}`,
    caption: `Caption ${i}`,
    imageUrl: "assets/hero-wave.jpg",
    ...overrides,
  });
  const makeFaq = (i, overrides = {}) => ({
    id: `faq-${i}`,
    question: `Question ${i}?`,
    answer: `Answer ${i}.`,
    ...overrides,
  });

  // Full max-capacity payload (10 whatsNew + 6 screenshots + 8 faqs + legal) MUST succeed under 1,000-expression limit
  const okMax = await commitWebsiteConfig(
    baseFields({
      whatsNew: Array.from({ length: 10 }, (_, i) => `Feature update ${i}`),
      screenshots: Array.from({ length: 6 }, (_, i) => makeShot(i)),
      faqs: Array.from({ length: 8 }, (_, i) => makeFaq(i)),
      legal: {
        privacyPolicy: "Privacy policy text",
        termsConditions: "Terms text",
        refundPolicy: "Refund policy text",
      },
    })
  );
  assert.equal(okMax.ok, true, `Expected max-capacity website_config/main to succeed, got ${okMax.status}: ${okMax.body}`);

  // Nested screenshot validation failures (index 5 / final slot)
  const badShotCases = [
    ["javascript URL", { imageUrl: "javascript:alert(1)" }],
    ["missing title", { id: "s5", imageUrl: "assets/a.png" }],
    ["unexpected key", { extra: "nope" }],
    ["non-string caption", { caption: 42 }],
    ["non-map entry", "not-a-map"],
  ];
  for (const [label, patch] of badShotCases) {
    const shots = Array.from({ length: 6 }, (_, i) => makeShot(i));
    shots[5] = label === "missing title" || label === "non-map entry" ? patch : makeShot(5, patch);
    const r = await commitWebsiteConfig(baseFields({ screenshots: shots }));
    assert.equal(r.ok, false, `Expected failure for bad screenshot (${label})`);
  }

  // Nested FAQ validation failures (index 7 / final slot)
  const badFaqCases = [
    ["missing answer", { id: "f7", question: "Q?" }],
    ["unexpected key", { injected: true }],
    ["non-string question", { question: 99 }],
    ["non-map entry", false],
  ];
  for (const [label, patch] of badFaqCases) {
    const faqs = Array.from({ length: 8 }, (_, i) => makeFaq(i));
    faqs[7] = label === "missing answer" || label === "non-map entry" ? patch : makeFaq(7, patch);
    const r = await commitWebsiteConfig(baseFields({ faqs }));
    assert.equal(r.ok, false, `Expected failure for bad FAQ (${label})`);
  }

  // Invalid whatsNew final-index non-string and over-length
  assert.equal((await commitWebsiteConfig(baseFields({ whatsNew: [...Array.from({ length: 9 }, (_, i) => `W${i}`), false] }))).ok, false);
  assert.equal((await commitWebsiteConfig(baseFields({ whatsNew: [...Array.from({ length: 9 }, (_, i) => `W${i}`), "x".repeat(301)] }))).ok, false);

  // Invalid legal map
  assert.equal((await commitWebsiteConfig(baseFields({ legal: { unknownKey: "x" } }))).ok, false);
  assert.equal((await commitWebsiteConfig(baseFields({ legal: { privacyPolicy: 123 } }))).ok, false);

  // Over-capacity lists rejected
  assert.equal((await commitWebsiteConfig(baseFields({ whatsNew: Array.from({ length: 11 }, (_, i) => `W${i}`) }))).ok, false);
  assert.equal((await commitWebsiteConfig(baseFields({ screenshots: Array.from({ length: 7 }, (_, i) => makeShot(i)) }))).ok, false);
  assert.equal((await commitWebsiteConfig(baseFields({ faqs: Array.from({ length: 9 }, (_, i) => makeFaq(i)) }))).ok, false);
});

