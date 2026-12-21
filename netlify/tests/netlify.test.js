import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import { createPaymentService } from "../../functions/service.js";
import { DAY_MS } from "../../functions/core.js";
import {
  MAX_BODY_BYTES,
  createNetlifyHandler,
  normalizeHeaders,
  normalizePath,
  readRawBody,
  validateNetlifyEnv
} from "../lib/adapter.js";

const TEST_API_KEY = "unit_test_netlify_secret_key_never_real";
const ADMIN_EMAIL = "ishanmukherjee60@gmail.com";
const FAKE_SERVICE_ACCOUNT = JSON.stringify({
  type: "service_account",
  project_id: "gen-lang-client-0077075850",
  client_email: "firebase-adminsdk@gen-lang-client-0077075850.iam.gserviceaccount.com",
  private_key: "-----BEGIN PRIVATE KEY-----\nTEST_ONLY_NOT_REAL\n-----END PRIVATE KEY-----\n"
});

class FakeTimestamp {
  constructor(ms) {
    this.ms = ms;
  }
  toMillis() {
    return this.ms;
  }
}

function createFakeFirestore() {
  const store = new Map();
  let autoId = 1;

  const key = (col, id) => `${col}/${id}`;
  const clone = (v) => {
    if (v instanceof FakeTimestamp) return new FakeTimestamp(v.ms);
    if (Array.isArray(v)) return v.map(clone);
    if (v && typeof v === "object") {
      const out = {};
      for (const [k, val] of Object.entries(v)) out[k] = clone(val);
      return out;
    }
    return v;
  };
  const makeSnap = (id, data) => ({
    id,
    exists: data !== undefined,
    data: () => (data === undefined ? undefined : clone(data))
  });
  const makeDocRef = (col, id) => ({
    id,
    async get() {
      return makeSnap(id, store.get(key(col, id)));
    },
    async set(data, opts) {
      const k = key(col, id);
      if (opts?.merge && store.has(k)) {
        store.set(k, { ...store.get(k), ...clone(data) });
      } else {
        store.set(k, clone(data));
      }
    },
    async update(data) {
      const k = key(col, id);
      if (!store.has(k)) throw new Error(`Missing doc ${k}`);
      store.set(k, { ...store.get(k), ...clone(data) });
    },
    async delete() {
      store.delete(key(col, id));
    }
  });
  const makeColRef = (col) => {
    const filters = [];
    let maxLimit = Infinity;
    const queryObj = {
      doc: (id) => makeDocRef(col, id || `auto_${autoId++}`),
      where: (field, op, val) => {
        filters.push({ field, op, val });
        return queryObj;
      },
      limit: (n) => {
        maxLimit = n;
        return queryObj;
      },
      async get() {
        const docs = [];
        for (const [k, val] of store.entries()) {
          if (!k.startsWith(`${col}/`)) continue;
          const id = k.slice(col.length + 1);
          const match = filters.every(({ field, op, val: target }) => {
            const actual = val[field];
            if (op === "==") return actual === target;
            if (op === "<=") {
              const a = actual instanceof FakeTimestamp ? actual.toMillis() : actual;
              const b = target instanceof FakeTimestamp ? target.toMillis() : target;
              return a <= b;
            }
            return false;
          });
          if (match) {
            const ref = makeDocRef(col, id);
            docs.push({ id, ref, exists: true, data: () => clone(val) });
          }
          if (docs.length >= maxLimit) break;
        }
        return { empty: docs.length === 0, size: docs.length, docs };
      }
    };
    return queryObj;
  };

  return {
    collection: makeColRef,
    batch() {
      const ops = [];
      return {
        set: (ref, data, opts) => ops.push(() => ref.set(data, opts)),
        update: (ref, data) => ops.push(() => ref.update(data)),
        delete: (ref) => ops.push(() => ref.delete()),
        commit: async () => {
          for (const op of ops) await op();
        }
      };
    },
    async runTransaction(fn) {
      const tx = {
        get: (target) => target.get(),
        set: (ref, data, opts) => ref.set(data, opts),
        update: (ref, data) => ref.update(data),
        delete: (ref) => ref.delete()
      };
      return await fn(tx);
    }
  };
}

function validEnv(overrides = {}) {
  return {
    FAMGATEWAY_API_KEY: TEST_API_KEY,
    FIREBASE_SERVICE_ACCOUNT_JSON: FAKE_SERVICE_ACCOUNT,
    PUBLIC_BACKEND_BASE_URL: "https://speakmate-test.netlify.app",
    FAMGATEWAY_WEBHOOK_URL: "https://speakmate-test.netlify.app/famgatewayWebhook",
    ALLOWED_ORIGINS: "https://speakmate-test.netlify.app",
    ...overrides
  };
}

function setupNetlifyHarness({ initialNowMs = 1_700_000_000_000, fetchImpl = null, env = validEnv() } = {}) {
  let currentNow = initialNowMs;
  const db = createFakeFirestore();
  const logs = [];
  const logger = {
    warn: (msg, meta) => logs.push({ level: "warn", msg, meta }),
    error: (msg, meta) => logs.push({ level: "error", msg, meta })
  };

  const tokens = {
    alice_token: { uid: "alice", email: "alice@example.com", email_verified: true },
    bob_token: { uid: "bob", email: "bob@example.com", email_verified: true },
    admin_token: { uid: "admin1", email: ADMIN_EMAIL, email_verified: true }
  };
  const auth = {
    async verifyIdToken(t) {
      if (!tokens[t]) throw new Error("Invalid token");
      return tokens[t];
    }
  };

  const defaultFetch = async () => ({
    ok: true,
    status: 200,
    text: async () => JSON.stringify({ status: "pending" })
  });

  const service = createPaymentService({
    db,
    auth,
    serverTimestamp: () => new FakeTimestamp(currentNow),
    fromMillis: (ms) => new FakeTimestamp(ms),
    nowTimestamp: () => new FakeTimestamp(currentNow),
    isTimestamp: (v) => v instanceof FakeTimestamp,
    fetchFn: fetchImpl || defaultFetch,
    getApiKey: () => env.FAMGATEWAY_API_KEY || null,
    getWebhookUrl: () => env.FAMGATEWAY_WEBHOOK_URL || "https://speakmate-test.netlify.app/famgatewayWebhook",
    getAllowedOrigins: () => new Set(["https://gen-lang-client-0077075850.web.app", "https://speakmate-test.netlify.app"]),
    primaryAdminEmail: ADMIN_EMAIL,
    nowMs: () => currentNow,
    logWarn: (msg, meta) => logger.warn(msg, meta),
    logError: (msg, meta) => logger.error(msg, meta)
  });

  const handler = createNetlifyHandler({
    getService: async () => service,
    env,
    logger
  });

  return {
    db,
    handler,
    logs,
    setNow: (ms) => { currentNow = ms; },
    getNow: () => currentNow
  };
}

function signJson(obj, key = TEST_API_KEY) {
  const rawString = JSON.stringify(obj);
  const sig = crypto.createHmac("sha256", key).update(Buffer.from(rawString, "utf8")).digest("hex");
  return { rawString, sig };
}

function assertNoSecretLeak(response, logs) {
  const text = JSON.stringify({ response, logs });
  assert.equal(text.includes(TEST_API_KEY), false, "API key leaked in response or logs");
  assert.equal(text.includes("TEST_ONLY_NOT_REAL"), false, "Service account private key leaked");
}

async function seedAlice(db) {
  await db.collection("users").doc("alice").set({
    userId: "alice",
    username: "Alice",
    premiumActive: false,
    subscriptionTier: "FREE"
  });
}

test("normalizePath, normalizeHeaders, readRawBody, and env validation helpers work reliably", () => {
  assert.equal(normalizePath("/.netlify/functions/api/createFamOrder/"), "/createFamOrder");
  assert.equal(normalizePath("/.netlify/functions/api/health"), "/health");
  assert.equal(normalizePath("/api/payments/famgateway/status/"), "/api/payments/famgateway/status");

  const headers = normalizeHeaders({ "X-FamGateway-Signature": "abc", Authorization: "Bearer tok" });
  assert.equal(headers["x-famgateway-signature"], "abc");
  assert.equal(headers.authorization, "Bearer tok");

  const base64Body = Buffer.from('{"hello":"world"}', "utf8").toString("base64");
  const decoded = readRawBody({ body: base64Body, isBase64Encoded: true });
  assert.equal(decoded.toString("utf8"), '{"hello":"world"}');

  assert.equal(validateNetlifyEnv(validEnv()).ok, true);
  assert.equal(
    validateNetlifyEnv(
      validEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: Buffer.from(FAKE_SERVICE_ACCOUNT).toString("base64") })
    ).ok,
    true
  );
  const badEnv = validateNetlifyEnv({
    FAMGATEWAY_API_KEY: "",
    FIREBASE_SERVICE_ACCOUNT_JSON: "not-valid-json",
    PUBLIC_BACKEND_BASE_URL: "http://insecure.example.com",
    FAMGATEWAY_WEBHOOK_URL: "http://insecure.example.com/hook"
  });
  assert.equal(badEnv.ok, false);
  assert.deepEqual(badEnv.missing, ["FAMGATEWAY_API_KEY"]);
  assert.deepEqual(badEnv.invalid, [
    "FIREBASE_SERVICE_ACCOUNT_JSON",
    "PUBLIC_BACKEND_BASE_URL",
    "FAMGATEWAY_WEBHOOK_URL"
  ]);
});

test("health, CORS preflight, 404 unknown route, 400 malformed JSON, and 413 payload limit", async () => {
  const { handler, logs } = setupNetlifyHarness();

  const health = await handler({ httpMethod: "GET", path: "/.netlify/functions/api/health" });
  assert.equal(health.statusCode, 200);
  assert.deepEqual(JSON.parse(health.body), { ok: true, platform: "netlify", configured: true });

  const allowedCors = await handler({
    httpMethod: "OPTIONS",
    path: "/createFamOrder",
    headers: { Origin: "https://speakmate-test.netlify.app" }
  });
  assert.equal(allowedCors.statusCode, 204);
  assert.equal(allowedCors.headers["access-control-allow-origin"], "https://speakmate-test.netlify.app");

  const deniedCors = await handler({
    httpMethod: "OPTIONS",
    path: "/createFamOrder",
    headers: { Origin: "https://evil.example.org" }
  });
  assert.equal(deniedCors.statusCode, 204);
  assert.equal(deniedCors.headers["access-control-allow-origin"], undefined);

  const notFound = await handler({ httpMethod: "GET", path: "/doesNotExist" });
  assert.equal(notFound.statusCode, 404);

  const badJson = await handler({
    httpMethod: "POST",
    path: "/verifyFamOrder",
    headers: { "Content-Type": "application/json" },
    body: "{broken"
  });
  assert.equal(badJson.statusCode, 400);

  const tooBig = await handler({
    httpMethod: "POST",
    path: "/verifyFamOrder",
    headers: { "Content-Type": "application/json" },
    body: "x".repeat(MAX_BODY_BYTES + 10)
  });
  assert.equal(tooBig.statusCode, 413);

  assertNoSecretLeak([health, allowedCors, deniedCors, notFound, badJson, tooBig], logs);
});

test("missing or malformed server env returns 503 without leaking secrets", async () => {
  const { handler, logs } = setupNetlifyHarness({
    env: {
      FAMGATEWAY_API_KEY: "",
      FIREBASE_SERVICE_ACCOUNT_JSON: ""
    }
  });

  const health = await handler({ httpMethod: "GET", path: "/health" });
  assert.equal(health.statusCode, 200);
  assert.equal(JSON.parse(health.body).configured, false);

  const createRes = await handler({
    httpMethod: "POST",
    path: "/createFamOrder",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ planId: "monthly" })
  });
  assert.equal(createRes.statusCode, 503);
  assertNoSecretLeak(createRes, logs);
});

test("unauthenticated requests return 401 and non-admin requests return 403", async () => {
  const { db, handler } = setupNetlifyHarness();
  await seedAlice(db);
  await db.collection("payment_orders").doc("fg_ALICE_1").set({
    orderId: "fg_ALICE_1",
    uid: "alice",
    amountInr: 99,
    durationDays: 30,
    status: "PENDING"
  });

  for (const path of [
    "/createFamOrder",
    "/verifyFamOrder",
    "/checkMySubscription",
    "/api/payments/famgateway/create-order",
    "/api/payments/famgateway/subscription",
    "/adminManagePlan",
    "/adminUpdateUserSubscription",
    "/adminMarkRefund"
  ]) {
    const res = await handler({ httpMethod: "POST", path, body: "{}" });
    assert.equal(res.statusCode, 401, `Expected 401 for ${path}`);
  }

  for (const [path, payload] of [
    ["/adminManagePlan", { action: "seed" }],
    ["/adminUpdateUserSubscription", { targetUid: "alice", tier: "PREMIUM_YEARLY" }],
    ["/adminMarkRefund", { transactionId: "utr_1", refundStatus: "REFUNDED" }],
    ["/verifyFamOrder", { orderId: "fg_ALICE_1" }]
  ]) {
    const res = await handler({
      httpMethod: "POST",
      path,
      headers: { Authorization: "Bearer bob_token", "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    assert.equal(res.statusCode, 403, `Expected 403 for ${path}`);
  }
});

test("verifyFamOrder and GET /api/payments/famgateway/status activate Premium and stack renewals", async () => {
  let step = "paid_1";
  const captured = [];
  const fetchMock = async (url, options = {}) => {
    captured.push({ url: String(url), options });
    return {
      ok: true,
      status: 200,
      text: async () =>
        JSON.stringify({
          status: "success",
          data:
            step === "paid_1"
              ? { amount: "99.00", utr: "NETLIFY_UTR_1", transaction_id: "NTXN_1", sender_name: "Alice" }
              : { amount: "599.00", utr: "NETLIFY_UTR_2", transaction_id: "NTXN_2", sender_name: "Alice" }
        })
    };
  };

  const { db, handler, getNow, logs } = setupNetlifyHarness({ fetchImpl: fetchMock });
  await seedAlice(db);
  await db.collection("payment_orders").doc("fg_N1").set({
    orderId: "fg_N1",
    uid: "alice",
    planId: "monthly",
    planName: "Monthly",
    tier: "PREMIUM_MONTHLY",
    amountInr: 99,
    durationDays: 30,
    status: "PENDING"
  });
  await db.collection("payment_orders").doc("fg_N2").set({
    orderId: "fg_N2",
    uid: "alice",
    planId: "yearly",
    planName: "Yearly",
    tier: "PREMIUM_YEARLY",
    amountInr: 599,
    durationDays: 365,
    status: "PENDING"
  });

  // REST GET alias: /api/payments/famgateway/status?order_id=...
  const firstRes = await handler({
    httpMethod: "GET",
    path: "/api/payments/famgateway/status",
    queryStringParameters: { order_id: "fg_N1" },
    headers: { Authorization: "Bearer alice_token" }
  });
  assert.equal(firstRes.statusCode, 200);
  const firstBody = JSON.parse(firstRes.body);
  assert.equal(firstBody.status, "PAID");
  const expectedFirstExpiry = getNow() + 30 * DAY_MS;
  assert.equal(firstBody.expiresAtMs, expectedFirstExpiry);

  // Standard POST /verifyFamOrder stacks renewal onto existing expiry
  step = "paid_2";
  const secondRes = await handler({
    httpMethod: "POST",
    path: "/verifyFamOrder",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: JSON.stringify({ orderId: "fg_N2" })
  });
  assert.equal(secondRes.statusCode, 200);
  const secondBody = JSON.parse(secondRes.body);
  assert.equal(secondBody.status, "PAID");
  assert.equal(secondBody.expiresAtMs, expectedFirstExpiry + 365 * DAY_MS);

  assert.equal(captured.length, 2);
  for (const call of captured) {
    assert.equal(call.url.includes("api_key"), false, "API key must not appear in URL");
    assert.equal(call.url.includes(TEST_API_KEY), false, "Secret value must not appear in URL");
    assert.equal(call.options?.headers?.["X-Api-Key"], TEST_API_KEY);
  }

  assertNoSecretLeak([firstRes, secondRes], logs);
});

test("webhook verifies raw UTF-8 and base64 HMAC-SHA256 signatures, enforces idempotency, blocks duplicate UTR and amount mismatch", async () => {
  const { db, handler, logs } = setupNetlifyHarness();
  await seedAlice(db);
  for (const id of ["fg_NW1", "fg_NW2", "fg_NW_DUP", "fg_NW_AMT"]) {
    await db.collection("payment_orders").doc(id).set({
      orderId: id,
      uid: "alice",
      planId: "monthly",
      planName: "Monthly",
      tier: "PREMIUM_MONTHLY",
      amountInr: 99,
      durationDays: 30,
      status: "PENDING"
    });
  }

  // Wrong HTTP method -> 405
  const wrongMethod = await handler({ httpMethod: "GET", path: "/famgatewayWebhook" });
  assert.equal(wrongMethod.statusCode, 405);

  // Wrong signature -> 401
  const payload1 = { event: "payment.success", order_id: "fg_NW1", amount: "99.00", utr: "UTR_BASE_1" };
  const wrongSigned = signJson(payload1, "attacker_key");
  const badSigRes = await handler({
    httpMethod: "POST",
    path: "/famgatewayWebhook",
    headers: { "X-FamGateway-Signature": wrongSigned.sig, "Content-Type": "application/json" },
    body: wrongSigned.rawString
  });
  assert.equal(badSigRes.statusCode, 401);

  // Tampered body with original valid signature -> 401
  const good1 = signJson(payload1);
  const tamperedRes = await handler({
    httpMethod: "POST",
    path: "/api/payments/famgateway/webhook",
    headers: { "X-FamGateway-Signature": good1.sig, "Content-Type": "application/json" },
    body: good1.rawString.replace("99.00", "1.00")
  });
  assert.equal(tamperedRes.statusCode, 401);

  // Valid raw UTF-8 webhook -> fulfilled
  const okRes = await handler({
    httpMethod: "POST",
    path: "/famgatewayWebhook",
    headers: { "X-FamGateway-Signature": good1.sig, "Content-Type": "application/json" },
    body: good1.rawString
  });
  assert.equal(okRes.statusCode, 200);
  assert.equal(JSON.parse(okRes.body).status, "fulfilled");
  const expiryAfterFirst = (await db.collection("payment_orders").doc("fg_NW1").get()).data().grantedExpiresAtMs;

  // Duplicate webhook replay -> already_processed (no double-extension)
  const dupOrderRes = await handler({
    httpMethod: "POST",
    path: "/api/payments/famgateway/webhook",
    headers: { "x-famgateway-signature": good1.sig, "content-type": "application/json" },
    body: good1.rawString
  });
  assert.equal(dupOrderRes.statusCode, 200);
  assert.equal(JSON.parse(dupOrderRes.body).status, "already_processed");
  assert.equal((await db.collection("subscriptions").doc("alice").get()).data().expiresAt.toMillis(), expiryAfterFirst);

  // Valid base64-encoded webhook body -> fulfilled
  const payloadBase64 = { event: "payment.success", order_id: "fg_NW2", amount: "99.00", utr: "UTR_B64_2" };
  const signedBase64 = signJson(payloadBase64);
  const base64Res = await handler({
    httpMethod: "POST",
    path: "/.netlify/functions/api/famgatewayWebhook",
    headers: { "X-FamGateway-Signature": signedBase64.sig, "Content-Type": "application/json" },
    body: Buffer.from(signedBase64.rawString, "utf8").toString("base64"),
    isBase64Encoded: true
  });
  assert.equal(base64Res.statusCode, 200);
  assert.equal(JSON.parse(base64Res.body).status, "fulfilled");

  // Duplicate UTR replay on different order -> 409 duplicate_utr
  const dupUtrPayload = { event: "payment.success", order_id: "fg_NW_DUP", amount: "99.00", utr: "UTR_BASE_1" };
  const signedDupUtr = signJson(dupUtrPayload);
  const dupUtrRes = await handler({
    httpMethod: "POST",
    path: "/famgatewayWebhook",
    headers: { "X-FamGateway-Signature": signedDupUtr.sig, "Content-Type": "application/json" },
    body: signedDupUtr.rawString
  });
  assert.equal(dupUtrRes.statusCode, 409);
  assert.equal(JSON.parse(dupUtrRes.body).status, "duplicate_utr");

  // Amount mismatch -> 409 amount_mismatch
  const badAmtPayload = { event: "payment.success", order_id: "fg_NW_AMT", amount: "10.00", utr: "UTR_AMT_9" };
  const signedBadAmt = signJson(badAmtPayload);
  const badAmtRes = await handler({
    httpMethod: "POST",
    path: "/famgatewayWebhook",
    headers: { "X-FamGateway-Signature": signedBadAmt.sig, "Content-Type": "application/json" },
    body: signedBadAmt.rawString
  });
  assert.equal(badAmtRes.statusCode, 409);
  assert.equal(JSON.parse(badAmtRes.body).status, "amount_mismatch");
  assert.equal((await db.collection("payment_security_events").get()).size, 2);

  assertNoSecretLeak([badSigRes, tamperedRes, okRes, dupOrderRes, base64Res, dupUtrRes, badAmtRes], logs);
});

test("expired subscription automatically downgrades to FREE via Netlify route and REST alias", async () => {
  const { db, handler, setNow, getNow } = setupNetlifyHarness();
  await seedAlice(db);
  await db.collection("users").doc("alice").update({
    premiumActive: true,
    subscriptionTier: "PREMIUM_WEEKLY",
    subscriptionExpiresAt: new FakeTimestamp(getNow() + 1000)
  });
  await db.collection("subscriptions").doc("alice").set({
    userId: "alice",
    tier: "PREMIUM_WEEKLY",
    active: true,
    status: "ACTIVE",
    expiresAt: new FakeTimestamp(getNow() + 1000)
  });

  const activeRes = await handler({
    httpMethod: "GET",
    path: "/checkMySubscription",
    headers: { Authorization: "Bearer alice_token" }
  });
  assert.equal(activeRes.statusCode, 200);
  assert.equal(JSON.parse(activeRes.body).premiumActive, true);

  setNow(getNow() + 5000);
  const expRes = await handler({
    httpMethod: "POST",
    path: "/api/payments/famgateway/subscription",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: "{}"
  });
  assert.equal(expRes.statusCode, 200);
  const body = JSON.parse(expRes.body);
  assert.equal(body.premiumActive, false);
  assert.equal(body.subscriptionTier, "FREE");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);
});
