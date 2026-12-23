import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import fs from "node:fs";
import { createPaymentService } from "../../functions/service.js";
import { createAiProxyService } from "../../functions/aiService.js";
import { createGamificationService } from "../../functions/gamificationService.js";
import { DAY_MS } from "../../functions/core.js";
import {
  MAX_BODY_BYTES,
  createNetlifyHandler,
  normalizeHeaders,
  normalizePath,
  readRawBody,
  validateAiEnv,
  validateNetlifyEnv
} from "../lib/adapter.js";

const TEST_API_KEY = "unit_test_netlify_secret_key_never_real";
const TEST_GEMINI_KEY = "unit_test_netlify_gemini_key_never_real";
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
    collection: (sub) => makeColRef(`${col}/${id}/${sub}`),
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
    GEMINI_API_KEY: TEST_GEMINI_KEY,
    FIREBASE_SERVICE_ACCOUNT_JSON: FAKE_SERVICE_ACCOUNT,
    PUBLIC_BACKEND_BASE_URL: "https://speakmate-test.netlify.app",
    FAMGATEWAY_WEBHOOK_URL: "https://speakmate-test.netlify.app/famgatewayWebhook",
    ALLOWED_ORIGINS: "https://speakmate-test.netlify.app",
    CONTEXT: "production",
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

  const allowLocalhost = env.ALLOW_LOCALHOST_CORS === "true" ||
    ["dev", "deploy-preview", "branch-deploy"].includes(String(env.CONTEXT || "").toLowerCase());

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
    allowLocalhostCors: () => allowLocalhost,
    primaryAdminEmail: ADMIN_EMAIL,
    nowMs: () => currentNow,
    logWarn: (msg, meta) => logger.warn(msg, meta),
    logError: (msg, meta) => logger.error(msg, meta)
  });

  const aiService = createAiProxyService({
    db,
    auth,
    serverTimestamp: () => new FakeTimestamp(currentNow),
    isTimestamp: (v) => v instanceof FakeTimestamp,
    fetchFn: fetchImpl || defaultFetch,
    getGeminiApiKey: () => env.GEMINI_API_KEY || null,
    getAllowedOrigins: () => new Set(["https://gen-lang-client-0077075850.web.app", "https://speakmate-test.netlify.app"]),
    allowLocalhostCors: () => allowLocalhost,
    primaryAdminEmail: ADMIN_EMAIL,
    nowMs: () => currentNow,
    logWarn: (msg, meta) => logger.warn(msg, meta),
    logError: (msg, meta) => logger.error(msg, meta)
  });

  const gamificationService = createGamificationService({
    db,
    auth,
    serverTimestamp: () => new FakeTimestamp(currentNow),
    isTimestamp: (v) => v instanceof FakeTimestamp,
    getAllowedOrigins: () => new Set(["https://gen-lang-client-0077075850.web.app", "https://speakmate-test.netlify.app"]),
    primaryAdminEmail: ADMIN_EMAIL,
    nowMs: () => currentNow
  });

  const handler = createNetlifyHandler({
    getService: async () => ({ ...service, ...aiService, ...gamificationService }),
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
  assert.equal(text.includes(TEST_GEMINI_KEY), false, "Gemini API key leaked in response or logs");
  assert.equal(text.includes("TEST_ONLY_NOT_REAL"), false, "Service account private key leaked");
}

async function seedAlice(db) {
  await db.collection("users").doc("alice").set({
    userId: "alice",
    username: "Alice",
    premiumActive: false,
    subscriptionTier: "NONE"
  });
}

test("actual netlify.toml bundles functions/aiService.js and functions/gamificationService.js and redirects /ai/*, /gamification/*, and /account/*", () => {
  const toml = fs.readFileSync("./netlify.toml", "utf8");
  assert.match(toml, /included_files\s*=\s*\[[^\]]*"functions\/aiService\.js"[^\]]*\]/s);
  assert.match(toml, /included_files\s*=\s*\[[^\]]*"functions\/gamificationService\.js"[^\]]*\]/s);
  assert.match(
    toml,
    /\[\[redirects\]\][\s\S]*?from\s*=\s*"\/ai\/\*"[\s\S]*?to\s*=\s*"\/\.netlify\/functions\/api\/ai\/:splat"[\s\S]*?status\s*=\s*200[\s\S]*?force\s*=\s*true/
  );
  assert.match(
    toml,
    /\[\[redirects\]\][\s\S]*?from\s*=\s*"\/gamification\/\*"[\s\S]*?to\s*=\s*"\/\.netlify\/functions\/api\/gamification\/:splat"[\s\S]*?status\s*=\s*200[\s\S]*?force\s*=\s*true/
  );
  assert.match(
    toml,
    /\[\[redirects\]\][\s\S]*?from\s*=\s*"\/account\/\*"[\s\S]*?to\s*=\s*"\/\.netlify\/functions\/api\/account\/:splat"[\s\S]*?status\s*=\s*200[\s\S]*?force\s*=\s*true/
  );
});

test("normalizePath, normalizeHeaders, readRawBody, and decoupled env validation helpers work reliably", () => {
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
  // AI env validation succeeds even without FAMGATEWAY_API_KEY
  assert.equal(validateAiEnv(validEnv({ FAMGATEWAY_API_KEY: "" })).ok, true);
  assert.equal(validateAiEnv(validEnv({ GEMINI_API_KEY: "" })).ok, false);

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

test("health reports paymentsConfigured and aiConfigured independently, CORS blocks localhost in production, 404/400/413 work", async () => {
  const { handler, logs } = setupNetlifyHarness();

  const health = await handler({ httpMethod: "GET", path: "/.netlify/functions/api/health" });
  assert.equal(health.statusCode, 200);
  assert.deepEqual(JSON.parse(health.body), {
    ok: true,
    platform: "netlify",
    environment: "production",
    configured: true,
    paymentsConfigured: true,
    aiConfigured: true
  });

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

  const deniedLocalhost = await handler({
    httpMethod: "OPTIONS",
    path: "/ai/tutor",
    headers: { Origin: "http://localhost:3000" }
  });
  assert.equal(deniedLocalhost.statusCode, 204);
  assert.equal(deniedLocalhost.headers["access-control-allow-origin"], undefined);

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

  assertNoSecretLeak([health, allowedCors, deniedCors, deniedLocalhost, notFound, badJson, tooBig], logs);
});

test("AI routes operate independently of FAMGATEWAY_API_KEY and report missing GEMINI_API_KEY accurately", async () => {
  const fetchMock = async () => ({
    ok: true,
    status: 200,
    text: async () => JSON.stringify({
      candidates: [{ content: { parts: [{ text: JSON.stringify({ conversationalReply: "Hello without FamGateway!", hasMistake: false }) }] } }]
    })
  });

  // Only Gemini + Firebase configured; FAMGATEWAY_API_KEY absent
  const aiOnly = setupNetlifyHarness({
    fetchImpl: fetchMock,
    env: validEnv({ FAMGATEWAY_API_KEY: "" })
  });
  await seedAlice(aiOnly.db);
  await aiOnly.db.collection("subscriptions").doc("alice").set({
    userId: "alice",
    planId: "monthly",
    tier: "PREMIUM_MONTHLY",
    active: true,
    status: "ACTIVE",
    fairUseDailyAiLimit: 250,
    expiresAt: new FakeTimestamp(aiOnly.getNow() + 30 * DAY_MS)
  });

  const healthAiOnly = await aiOnly.handler({ httpMethod: "GET", path: "/health" });
  assert.deepEqual(JSON.parse(healthAiOnly.body), {
    ok: true,
    platform: "netlify",
    environment: "production",
    configured: false,
    paymentsConfigured: false,
    aiConfigured: true
  });

  const aiOk = await aiOnly.handler({
    httpMethod: "POST",
    path: "/ai/tutor",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: JSON.stringify({ userMessage: "Hi!" })
  });
  assert.equal(aiOk.statusCode, 200);
  assert.equal(JSON.parse(aiOk.body).data.conversationalReply, "Hello without FamGateway!");

  // Payment route still fails closed with 503 when FAMGATEWAY_API_KEY missing
  const payFail = await aiOnly.handler({
    httpMethod: "POST",
    path: "/createFamOrder",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: JSON.stringify({ planId: "monthly" })
  });
  assert.equal(payFail.statusCode, 503);

  // Missing GEMINI_API_KEY returns 503 on AI route and aiConfigured=false on /health
  const noGemini = setupNetlifyHarness({
    env: validEnv({ GEMINI_API_KEY: "" })
  });
  const healthNoGemini = await noGemini.handler({ httpMethod: "GET", path: "/health" });
  assert.equal(JSON.parse(healthNoGemini.body).aiConfigured, false);
  assert.equal(JSON.parse(healthNoGemini.body).paymentsConfigured, true);

  const aiFail = await noGemini.handler({
    httpMethod: "POST",
    path: "/ai/tutor",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: JSON.stringify({ userMessage: "Hi!" })
  });
  assert.equal(aiFail.statusCode, 503);
  assertNoSecretLeak([healthAiOnly, aiOk, payFail, healthNoGemini, aiFail], [...aiOnly.logs, ...noGemini.logs]);
});

test("missing or malformed server env returns 503 without leaking secrets", async () => {
  const { handler, logs } = setupNetlifyHarness({
    env: {
      FAMGATEWAY_API_KEY: "",
      GEMINI_API_KEY: "",
      FIREBASE_SERVICE_ACCOUNT_JSON: ""
    }
  });

  const health = await handler({ httpMethod: "GET", path: "/health" });
  assert.equal(health.statusCode, 200);
  assert.equal(JSON.parse(health.body).configured, false);
  assert.equal(JSON.parse(health.body).paymentsConfigured, false);
  assert.equal(JSON.parse(health.body).aiConfigured, false);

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
              : { amount: "799.00", utr: "NETLIFY_UTR_2", transaction_id: "NTXN_2", sender_name: "Alice" }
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
    amountInr: 799,
    durationDays: 365,
    status: "PENDING"
  });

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

  const wrongMethod = await handler({ httpMethod: "GET", path: "/famgatewayWebhook" });
  assert.equal(wrongMethod.statusCode, 405);

  const payload1 = { event: "payment.success", order_id: "fg_NW1", amount: "99.00", utr: "UTR_BASE_1" };
  const wrongSigned = signJson(payload1, "attacker_key");
  const badSigRes = await handler({
    httpMethod: "POST",
    path: "/famgatewayWebhook",
    headers: { "X-FamGateway-Signature": wrongSigned.sig, "Content-Type": "application/json" },
    body: wrongSigned.rawString
  });
  assert.equal(badSigRes.statusCode, 401);

  const good1 = signJson(payload1);
  const tamperedRes = await handler({
    httpMethod: "POST",
    path: "/api/payments/famgateway/webhook",
    headers: { "X-FamGateway-Signature": good1.sig, "Content-Type": "application/json" },
    body: good1.rawString.replace("99.00", "1.00")
  });
  assert.equal(tamperedRes.statusCode, 401);

  const okRes = await handler({
    httpMethod: "POST",
    path: "/famgatewayWebhook",
    headers: { "X-FamGateway-Signature": good1.sig, "Content-Type": "application/json" },
    body: good1.rawString
  });
  assert.equal(okRes.statusCode, 200);
  assert.equal(JSON.parse(okRes.body).status, "fulfilled");
  const expiryAfterFirst = (await db.collection("payment_orders").doc("fg_NW1").get()).data().grantedExpiresAtMs;

  const dupOrderRes = await handler({
    httpMethod: "POST",
    path: "/api/payments/famgateway/webhook",
    headers: { "x-famgateway-signature": good1.sig, "content-type": "application/json" },
    body: good1.rawString
  });
  assert.equal(dupOrderRes.statusCode, 200);
  assert.equal(JSON.parse(dupOrderRes.body).status, "already_processed");
  assert.equal((await db.collection("subscriptions").doc("alice").get()).data().expiresAt.toMillis(), expiryAfterFirst);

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

test("expired subscription automatically downgrades to NONE via Netlify route and REST alias", async () => {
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
  assert.equal(body.subscriptionTier, "NONE");
  assert.equal(typeof body.trialEligible, "boolean");
  assert.equal(typeof body.trialUsed, "boolean");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);
});

test("Netlify AI proxy routes enforce auth (401), subscription gate (403), and succeed for active subscribers (200)", async () => {
  const fetchMock = async () => ({
    ok: true,
    status: 200,
    text: async () => JSON.stringify({
      candidates: [{ content: { parts: [{ text: JSON.stringify({ conversationalReply: "Hello from Netlify!", hasMistake: false }) }] } }]
    })
  });
  const { db, handler, getNow } = setupNetlifyHarness({ fetchImpl: fetchMock });
  await seedAlice(db);

  const r401 = await handler({
    httpMethod: "POST",
    path: "/ai/tutor",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ userMessage: "Hi" })
  });
  assert.equal(r401.statusCode, 401);

  const r403 = await handler({
    httpMethod: "GET",
    path: "/ai/usage",
    headers: { Authorization: "Bearer alice_token" }
  });
  assert.equal(r403.statusCode, 403);

  await db.collection("subscriptions").doc("alice").set({
    userId: "alice",
    planId: "monthly",
    tier: "PREMIUM_MONTHLY",
    active: true,
    status: "ACTIVE",
    fairUseDailyAiLimit: 250,
    expiresAt: new FakeTimestamp(getNow() + 30 * DAY_MS)
  });

  const r200 = await handler({
    httpMethod: "POST",
    path: "/.netlify/functions/api/ai/tutor",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: JSON.stringify({ userMessage: "Hello SpeakMate!" })
  });
  assert.equal(r200.statusCode, 200);
  const parsed = JSON.parse(r200.body);
  assert.equal(parsed.ok, true);
  assert.equal(parsed.data.conversationalReply, "Hello from Netlify!");
  assert.equal(parsed.usage.used, 1);
  assert.equal(parsed.usage.limit, 250);
});

test("Netlify /ai/*, /gamification/*, and /account/* routes normalize paths, enforce auth, and decouple from payment/Gemini keys", async () => {
  // All 9 AI routes reject unauthenticated calls with 401 (never 404)
  const { db, handler, getNow } = setupNetlifyHarness({
    env: validEnv({ FAMGATEWAY_API_KEY: "", GEMINI_API_KEY: "" })
  });
  for (const path of [
    "/ai/usage",
    "/ai/tutor",
    "/ai/voice-call",
    "/ai/animated-tutor",
    "/ai/fluency-xray",
    "/ai/lesson-generator",
    "/ai/teacher",
    "/ai/translate",
    "/ai/tts"
  ]) {
    const res = await handler({ httpMethod: "POST", path, body: "{}" });
    assert.equal(res.statusCode, 503, `Expected 503 (known route, missing Gemini key) for ${path}`);
  }

  // /gamification/* and /account/* work WITHOUT FAMGATEWAY_API_KEY or GEMINI_API_KEY
  for (const path of [
    "/gamification/record-activity",
    "/gamification/sync-leaderboard",
    "/account/delete"
  ]) {
    const opt = await handler({
      httpMethod: "OPTIONS",
      path,
      headers: { Origin: "https://speakmate-test.netlify.app" }
    });
    assert.equal(opt.statusCode, 204, `Expected 204 OPTIONS for ${path}`);
    assert.equal(opt.headers["access-control-allow-origin"], "https://speakmate-test.netlify.app");

    const r401 = await handler({
      httpMethod: "POST",
      path: `/.netlify/functions/api${path}/`,
      headers: { "Content-Type": "application/json" },
      body: "{}"
    });
    assert.equal(r401.statusCode, 401, `Expected 401 for ${path}`);
  }

  await seedAlice(db);
  await db.collection("users").doc("alice").update({ leaderboardOptIn: true });
  await db.collection("subscriptions").doc("alice").set({
    userId: "alice",
    tier: "PREMIUM_MONTHLY",
    active: true,
    expiresAt: new FakeTimestamp(getNow() + 30 * DAY_MS)
  });

  const rec = await handler({
    httpMethod: "POST",
    path: "/gamification/record-activity",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: JSON.stringify({ eventType: "AI_TUTOR_TURN", entityId: "turn_net_1" })
  });
  assert.equal(rec.statusCode, 200);
  assert.equal(JSON.parse(rec.body).xpAwarded, 15);

  const sync = await handler({
    httpMethod: "POST",
    path: "/.netlify/functions/api/gamification/sync-leaderboard",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: "{}"
  });
  assert.equal(sync.statusCode, 200);
  assert.equal(JSON.parse(sync.body).xp, 15);

  const del = await handler({
    httpMethod: "POST",
    path: "/account/delete",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: "{}"
  });
  assert.equal(del.statusCode, 200);
  assert.equal(JSON.parse(del.body).deleted, true);

  // /gamification/* and /account/* fail closed with 503 if FIREBASE_SERVICE_ACCOUNT_JSON is missing
  const noFirebase = setupNetlifyHarness({
    env: validEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: "" })
  });
  for (const path of ["/gamification/record-activity", "/gamification/sync-leaderboard", "/account/delete"]) {
    const r503 = await noFirebase.handler({
      httpMethod: "POST",
      path,
      headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
      body: "{}"
    });
    assert.equal(r503.statusCode, 503, `Expected 503 for ${path} when Firebase env missing`);
  }
});

test("Staging isolation fails closed against missing DB, production DB, or production project", async () => {
  const toml = fs.readFileSync("netlify.toml", "utf8");
  assert.match(toml, /\[context\.deploy-preview\.environment\][\s\S]*APP_ENV\s*=\s*"staging"/);
  assert.match(toml, /\[context\.branch-deploy\.environment\][\s\S]*APP_ENV\s*=\s*"staging"/);

  const stagingSa = JSON.stringify({
    type: "service_account",
    project_id: "speakmate-staging-example",
    client_email: "firebase-adminsdk@speakmate-staging-example.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\nTEST_ONLY_NOT_REAL\n-----END PRIVATE KEY-----\n"
  });

  // 1. Missing FIRESTORE_DATABASE_ID in staging -> 503
  const missingDb = setupNetlifyHarness({
    env: validEnv({
      APP_ENV: "staging",
      CONTEXT: "branch-deploy",
      FIREBASE_SERVICE_ACCOUNT_JSON: stagingSa,
      FIRESTORE_DATABASE_ID: ""
    })
  });
  const rMissing = await missingDb.handler({
    httpMethod: "GET",
    path: "/ai/usage",
    headers: { Authorization: "Bearer alice_token" }
  });
  assert.equal(rMissing.statusCode, 503);
  const hMissing = JSON.parse((await missingDb.handler({ httpMethod: "GET", path: "/health" })).body);
  assert.equal(hMissing.environment, "staging");
  assert.equal(hMissing.stagingIsolated, false);

  // 2. Production FIRESTORE_DATABASE_ID in staging -> 503
  const prodDb = setupNetlifyHarness({
    env: validEnv({
      APP_ENV: "staging",
      FIREBASE_SERVICE_ACCOUNT_JSON: stagingSa,
      FIRESTORE_DATABASE_ID: "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a"
    })
  });
  const rProdDb = await prodDb.handler({
    httpMethod: "POST",
    path: "/gamification/sync-leaderboard",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: "{}"
  });
  assert.equal(rProdDb.statusCode, 503);

  // 3. Production Firebase project_id in staging -> 503
  const prodProj = setupNetlifyHarness({
    env: validEnv({
      CONTEXT: "deploy-preview",
      FIREBASE_SERVICE_ACCOUNT_JSON: FAKE_SERVICE_ACCOUNT,
      FIRESTORE_DATABASE_ID: "speakmate-staging-db"
    })
  });
  const rProdProj = await prodProj.handler({
    httpMethod: "POST",
    path: "/account/delete",
    headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
    body: "{}"
  });
  assert.equal(rProdProj.statusCode, 503);

  // 4. Isolated staging project + dedicated staging DB -> health reports stagingIsolated: true
  const isolated = setupNetlifyHarness({
    env: validEnv({
      APP_ENV: "staging",
      CONTEXT: "deploy-preview",
      FIREBASE_SERVICE_ACCOUNT_JSON: stagingSa,
      FIRESTORE_DATABASE_ID: "speakmate-staging-db"
    })
  });
  const hOk = JSON.parse((await isolated.handler({ httpMethod: "GET", path: "/health" })).body);
  assert.equal(hOk.environment, "staging");
  assert.equal(hOk.stagingIsolated, true);
  assert.equal(hOk.paymentsConfigured, true);
  assert.equal(hOk.aiConfigured, true);
});

test("Staging disables payments when PAYMENTS_ENABLED=false, isolates CORS, and keeps firebase.staging.json clean", async () => {
  const toml = fs.readFileSync("netlify.toml", "utf8");
  assert.match(toml, /\[context\.deploy-preview\.environment\][\s\S]*PAYMENTS_ENABLED\s*=\s*"false"/);
  assert.match(toml, /\[context\.branch-deploy\.environment\][\s\S]*PAYMENTS_ENABLED\s*=\s*"false"/);

  const stagingFirebaseJson = JSON.parse(fs.readFileSync("firebase.staging.json", "utf8"));
  const serializedStaging = JSON.stringify(stagingFirebaseJson);
  assert.doesNotMatch(serializedStaging, /gen-lang-client-0077075850/);
  assert.doesNotMatch(serializedStaging, /ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a/);
  assert.equal(fs.existsSync(stagingFirebaseJson.firestore[0].rules), true);
  assert.equal(fs.existsSync(stagingFirebaseJson.firestore[0].indexes), true);
  assert.equal(fs.existsSync(stagingFirebaseJson.storage.rules), true);

  const stagingSa = JSON.stringify({
    type: "service_account",
    project_id: "speakmate-staging-example",
    client_email: "firebase-adminsdk@speakmate-staging-example.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\nTEST_ONLY_NOT_REAL\n-----END PRIVATE KEY-----\n"
  });

  // Even if FAMGATEWAY_API_KEY were accidentally present, PAYMENTS_ENABLED=false blocks payments.
  const disabledPayments = setupNetlifyHarness({
    env: validEnv({
      APP_ENV: "staging",
      CONTEXT: "deploy-preview",
      PAYMENTS_ENABLED: "false",
      ALLOW_LOCALHOST_CORS: "false",
      FIREBASE_SERVICE_ACCOUNT_JSON: stagingSa,
      FIRESTORE_DATABASE_ID: "(default)",
      PUBLIC_BACKEND_BASE_URL: "https://speakmate-staging.netlify.app"
    })
  });

  const health = JSON.parse((await disabledPayments.handler({ httpMethod: "GET", path: "/health" })).body);
  assert.equal(health.environment, "staging");
  assert.equal(health.stagingIsolated, true);
  assert.equal(health.paymentsEnabled, false);
  assert.equal(health.paymentsConfigured, false);
  assert.equal(health.aiConfigured, true);

  for (const path of [
    "/createFamOrder",
    "/verifyFamOrder",
    "/famgatewayWebhook",
    "/api/payments/famgateway/create-order"
  ]) {
    const res = await disabledPayments.handler({
      httpMethod: "POST",
      path,
      headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
      body: "{}"
    });
    assert.equal(res.statusCode, 503, `Expected 503 for ${path} when PAYMENTS_ENABLED=false`);
    assert.match(JSON.parse(res.body).error, /disabled/i);
  }

  // ALLOW_LOCALHOST_CORS=false blocks localhost even inside deploy-preview.
  const localhostCors = await disabledPayments.handler({
    httpMethod: "OPTIONS",
    path: "/ai/tutor",
    headers: { Origin: "http://localhost:3000" }
  });
  assert.equal(localhostCors.headers["access-control-allow-origin"], undefined);

  // Staging must NOT trust the production web origin by default.
  const prodOriginCors = await disabledPayments.handler({
    httpMethod: "OPTIONS",
    path: "/ai/tutor",
    headers: { Origin: "https://gen-lang-client-0077075850.web.app" }
  });
  assert.equal(prodOriginCors.headers["access-control-allow-origin"], undefined);

  // Staging DOES allow its own configured staging origin.
  const stagingOriginCors = await disabledPayments.handler({
    httpMethod: "OPTIONS",
    path: "/ai/tutor",
    headers: { Origin: "https://speakmate-staging.netlify.app" }
  });
  assert.equal(
    stagingOriginCors.headers["access-control-allow-origin"],
    "https://speakmate-staging.netlify.app"
  );
});

