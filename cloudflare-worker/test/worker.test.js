import test from "node:test";
import assert from "node:assert/strict";
import { computeHmacSha256Hex, utf8ToBytes } from "../src/crypto.js";
import { FirestoreTimestamp, serverTimestamp, isFirestoreTimestamp } from "../src/firestoreRest.js";
import { createPaymentService } from "../src/lib/service.js";
import { createAiProxyService } from "../src/lib/aiService.js";
import { createGamificationService } from "../src/lib/gamificationService.js";
import { ROUTE_KEYS, createWorkerApp } from "../src/index.js";

function makeFakeServiceAccountJson(projectId = "gen-lang-client-0077075850") {
  return JSON.stringify({
    project_id: projectId,
    client_email: "test@example.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----"
  });
}

function makeInMemoryFirestore(initial = {}, nowMsFn = () => Date.now()) {
  const store = new Map();
  let versionCounter = 1;

  for (const [path, data] of Object.entries(initial)) {
    store.set(path, { data: structuredCloneData(data), updateTime: `v${versionCounter++}` });
  }

  function structuredCloneData(value) {
    if (value instanceof FirestoreTimestamp) return FirestoreTimestamp.fromMillis(value.toMillis());
    if (value === serverTimestamp()) return FirestoreTimestamp.now(nowMsFn());
    if (Array.isArray(value)) return value.map(structuredCloneData);
    if (value && typeof value === "object") {
      const out = {};
      for (const [k, v] of Object.entries(value)) {
        if (v !== undefined) out[k] = structuredCloneData(v);
      }
      return out;
    }
    return value;
  }

  function matchesFilter(docData, { field, op, value }) {
    const raw = docData?.[field];
    const lhs = raw instanceof FirestoreTimestamp ? raw.toMillis() : raw;
    const rhs = value instanceof FirestoreTimestamp ? value.toMillis() : value;
    if (op === "==") return lhs === rhs;
    if (op === "<=") return typeof lhs === "number" && lhs <= rhs;
    if (op === "<") return typeof lhs === "number" && lhs < rhs;
    if (op === ">=") return typeof lhs === "number" && lhs >= rhs;
    if (op === ">") return typeof lhs === "number" && lhs > rhs;
    return false;
  }

  function makeSnap(ref, entry) {
    if (!entry) {
      return { exists: false, id: ref.id, ref, updateTime: null, data: () => undefined };
    }
    return {
      exists: true,
      id: ref.id,
      ref,
      updateTime: entry.updateTime,
      data: () => structuredCloneData(entry.data)
    };
  }

  let autoSeq = 1;
  function makeDocRef(path) {
    const id = path.split("/").pop();
    const ref = {
      path,
      name: `projects/p/databases/d/documents/${path}`,
      id,
      collection: (sub) => makeColRef(`${path}/${sub}`),
      async get() {
        return makeSnap(ref, store.get(path) || null);
      },
      async set(data, options = {}) {
        const cur = options?.merge ? (store.get(path)?.data || {}) : {};
        store.set(path, { data: { ...structuredCloneData(cur), ...structuredCloneData(data) }, updateTime: `v${versionCounter++}` });
      },
      async update(patch) {
        const entry = store.get(path);
        if (!entry) throw new Error(`Missing doc for update: ${path}`);
        store.set(path, { data: { ...structuredCloneData(entry.data), ...structuredCloneData(patch) }, updateTime: `v${versionCounter++}` });
      },
      async delete() {
        store.delete(path);
      }
    };
    return ref;
  }

  function makeQuery(colPath, filters = [], lim = null) {
    return {
      where: (field, op, value) => makeQuery(colPath, [...filters, { field, op, value }], lim),
      limit: (n) => makeQuery(colPath, filters, n),
      async get() {
        const prefix = `${colPath}/`;
        const docs = [];
        for (const [p, entry] of store.entries()) {
          if (!p.startsWith(prefix)) continue;
          const rest = p.slice(prefix.length);
          if (rest.includes("/")) continue;
          if (filters.every((f) => matchesFilter(entry.data, f))) {
            const ref = makeDocRef(p);
            docs.push(makeSnap(ref, entry));
          }
        }
        const sliced = lim !== null ? docs.slice(0, lim) : docs;
        return { empty: sliced.length === 0, size: sliced.length, docs: sliced };
      }
    };
  }

  function makeColRef(colPath) {
    return {
      ...makeQuery(colPath),
      path: colPath,
      doc: (id = null) => makeDocRef(`${colPath}/${id || `auto_${autoSeq++}`}`)
    };
  }

  return {
    store,
    collection: makeColRef,
    doc: makeDocRef,
    async batchGet(refs) {
      return refs.map((ref) => makeSnap(ref, store.get(ref.path) || null));
    },
    async commitWrites(writes) {
      for (const w of writes) {
        if (w.delete) {
          const p = w.delete.split("/documents/")[1];
          const cur = store.get(p);
          if (w.currentDocument?.updateTime && cur?.updateTime !== w.currentDocument.updateTime) {
            throw new Error("Precondition failed");
          }
          store.delete(p);
        }
      }
    },
    batch() {
      const ops = [];
      return {
        set(ref, data, options = {}) { ops.push(() => ref.set(data, options)); return this; },
        update(ref, patch) { ops.push(() => ref.update(patch)); return this; },
        delete(ref) { ops.push(() => ref.delete()); return this; },
        async commit() {
          for (const fn of ops) await fn();
        }
      };
    },
    async runTransaction(fn) {
      const snapshotBackup = new Map();
      for (const [k, v] of store.entries()) snapshotBackup.set(k, { data: structuredCloneData(v.data), updateTime: v.updateTime });
      const pendingWrites = [];
      const tx = {
        get: (target) => target.get(),
        set: (ref, data, options = {}) => { pendingWrites.push(() => ref.set(data, options)); return tx; },
        update: (ref, patch) => { pendingWrites.push(() => ref.update(patch)); return tx; },
        delete: (ref) => { pendingWrites.push(() => ref.delete()); return tx; }
      };
      try {
        const res = await fn(tx);
        for (const w of pendingWrites) await w();
        return res;
      } catch (err) {
        store.clear();
        for (const [k, v] of snapshotBackup.entries()) store.set(k, v);
        throw err;
      }
    }
  };
}

function makeSuite({ nowMs = Date.UTC(2026, 11, 24, 12, 0, 0), initial = {}, paymentsEnabled = "true", geminiKey = "test-gemini-key", famKey = "test-fam-key", geminiFetch = null, famFetch = null } = {}) {
  const db = makeInMemoryFirestore(initial, () => nowMs);
  const auth = {
    async verifyIdToken(token) {
      if (token === "token-user-1") {
        return { uid: "user1", email: "user1@example.com", email_verified: true };
      }
      if (token === "token-admin") {
        return { uid: "admin1", email: "ishanmukherjee60@gmail.com", email_verified: true };
      }
      const err = new Error("Invalid token");
      err.code = "auth/invalid-id-token";
      throw err;
    },
    async getUser(uid) {
      return {
        uid,
        metadata: { creationTime: new Date(Date.UTC(2026, 11, 23, 0, 0, 0)).toUTCString() }
      };
    }
  };

  const fetchFn = async (url, init) => {
    if (String(url).includes("generativelanguage.googleapis.com")) {
      if (geminiFetch) return geminiFetch(url, init);
      return new Response(
        JSON.stringify({
          candidates: [
            {
              content: {
                parts: [
                  {
                    text: JSON.stringify({
                      conversationalReply: "Hello! How was your day?",
                      hasMistake: false,
                      overallScore: 82,
                      fluencyScore: 80,
                      grammarScore: 85,
                      vocabularyScore: 79,
                      confidenceScore: 84,
                      title: "Daily Speaking",
                      introduction: "Intro",
                      grammarSummary: "Summary",
                      speakingTask: "Speak for 1 minute"
                    })
                  }
                ]
              }
            }
          ]
        }),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }
    if (String(url).includes("famgateway.in")) {
      if (famFetch) return famFetch(url, init);
      return new Response(
        JSON.stringify({
          status: "success",
          data: {
            order_id: "fg_order_1",
            payable_amount: 1.04,
            qr_url: "https://famgateway.in/qr",
            checkout_url: "https://famgateway.in/pay",
            upi_id: "merchant@upi",
            upi_intent: "upi://pay?pa=merchant@upi"
          }
        }),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }
    return new Response("not found", { status: 404 });
  };

  const env = {
    FIREBASE_SERVICE_ACCOUNT_JSON: makeFakeServiceAccountJson(),
    FIRESTORE_DATABASE_ID: "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a",
    PAYMENTS_ENABLED: paymentsEnabled,
    GEMINI_API_KEY: geminiKey,
    FAMGATEWAY_API_KEY: famKey,
    ALLOWED_ORIGINS: "https://speakmate.example.com"
  };

  const getAllowedOrigins = () => new Set(["https://speakmate.example.com"]);
  const paymentService = createPaymentService({
    db,
    auth,
    serverTimestamp,
    fromMillis: (ms) => FirestoreTimestamp.fromMillis(ms),
    nowTimestamp: () => FirestoreTimestamp.now(nowMs),
    isTimestamp: isFirestoreTimestamp,
    fetchFn,
    getApiKey: () => (env.PAYMENTS_ENABLED === "true" ? env.FAMGATEWAY_API_KEY : null),
    getWebhookUrl: () => "https://worker.example.com/api/payments/famgateway/webhook",
    getAllowedOrigins,
    getTrialCutoffMs: () => Date.UTC(2026, 11, 22, 6, 0, 0),
    nowMs: () => nowMs
  });
  const aiService = createAiProxyService({
    db,
    auth,
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    fetchFn,
    getGeminiApiKey: () => env.GEMINI_API_KEY || null,
    getAllowedOrigins,
    nowMs: () => nowMs
  });
  const gamificationService = createGamificationService({
    db,
    auth,
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getAllowedOrigins,
    nowMs: () => nowMs
  });

  const app = createWorkerApp({
    getHandlers: async () => ({
      ...paymentService,
      ...aiService,
      ...gamificationService
    }),
    logger: { log() {}, warn() {}, error() {} }
  });

  return { app, env, db, nowMs };
}

test("GET /health hides secrets and defaults PAYMENTS_ENABLED=false fail-closed", async () => {
  const { app, env } = makeSuite({ paymentsEnabled: "false" });
  const res = await app.fetch(new Request("https://worker.test/health"), env);
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.platform, "cloudflare-workers");
  assert.equal(body.firebaseConfigured, true);
  assert.equal(body.aiConfigured, true);
  assert.equal(body.paymentsEnabled, false);
  assert.equal(body.paymentsConfigured, false);
  assert.equal(body.configured, false);
  const text = JSON.stringify(body);
  assert.equal(text.includes("test-gemini-key"), false);
  assert.equal(text.includes("test-fam-key"), false);

  // Payment routes fail closed when PAYMENTS_ENABLED=false
  const payRes = await app.fetch(
    new Request("https://worker.test/createFamOrder", { method: "POST" }),
    env
  );
  assert.equal(payRes.status, 503);

  // CORS allows configured origin only and sets security headers
  const corsRes = await app.fetch(
    new Request("https://worker.test/ai/usage", {
      method: "OPTIONS",
      headers: { Origin: "https://speakmate.example.com" }
    }),
    env
  );
  assert.equal(corsRes.status, 204);
  assert.equal(corsRes.headers.get("access-control-allow-origin"), "https://speakmate.example.com");
  assert.equal(corsRes.headers.get("x-content-type-options"), "nosniff");
  assert.equal(corsRes.headers.get("cache-control"), "no-store");

  // Unknown route 404 & malformed JSON 400
  const nf = await app.fetch(new Request("https://worker.test/does-not-exist"), env);
  assert.equal(nf.status, 404);
  const badJson = await app.fetch(
    new Request("https://worker.test/ai/tutor", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: "{bad-json"
    }),
    env
  );
  assert.equal(badJson.status, 400);
});

test("All 23 migrated routes are registered and reachable", async () => {
  assert.equal(ROUTE_KEYS.length, 23);
  const { app, env } = makeSuite({ paymentsEnabled: "true" });
  for (const route of ROUTE_KEYS) {
    const method = route === "/ai/usage" || route === "/checkMySubscription" || route === "/api/payments/famgateway/subscription" ? "GET" : "POST";
    const res = await app.fetch(
      new Request(`https://worker.test${route}`, {
        method,
        headers: { "Content-Type": "application/json" },
        body: method === "POST" ? JSON.stringify({}) : undefined
      }),
      env
    );
    assert.notEqual(res.status, 404, `Route ${route} returned 404`);
  }
});

test("Raw-body FamGateway webhook HMAC, idempotency, duplicate UTR, amount check, and trialUsed protection", async () => {
  const now = Date.UTC(2026, 11, 24, 12, 0, 0);
  const { app, env, db } = makeSuite({
    nowMs: now,
    initial: {
      "users/user1": { username: "Ishan", premiumActive: false, subscriptionTier: "NONE" },
      "plans/trial_1day": {
        planId: "trial_1day",
        name: "One-Day Trial",
        tier: "TRIAL_1DAY",
        priceInr: 1,
        durationDays: 1,
        fairUseDailyAiLimit: 100,
        published: true,
        active: true
      }
    }
  });

  // 1. Create ₹1 trial order (using fake FamGateway fetchFn)
  const createRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/create-order", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "trial_1day" })
    }),
    env
  );
  assert.equal(createRes.status, 200);
  const created = await createRes.json();
  assert.equal(created.order.payableAmountInr, 1.04);

  // 2. Tampered webhook signature rejected
  const rawPayload = JSON.stringify({
    event: "payment.success",
    order_id: "fg_order_1",
    amount: 1,
    payable_amount: 1.04,
    utr: "UTR123456"
  });
  const badSigRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": "deadbeef" },
      body: rawPayload
    }),
    env
  );
  assert.equal(badSigRes.status, 401);
  // trialUsed must remain unset/false on failed webhook
  assert.equal(db.store.get("user_subscriptions/user1")?.data?.trialUsed ?? false, false);

  // 3. Valid HMAC with wrong amount rejected (409)
  const mismatchRaw = JSON.stringify({
    event: "payment.success",
    order_id: "fg_order_1",
    amount: 1,
    payable_amount: 1.01,
    utr: "UTR123456"
  });
  const mismatchSig = await computeHmacSha256Hex(utf8ToBytes(mismatchRaw), env.FAMGATEWAY_API_KEY);
  const mismatchRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": mismatchSig },
      body: mismatchRaw
    }),
    env
  );
  assert.equal(mismatchRes.status, 409);
  assert.equal(db.store.get("user_subscriptions/user1")?.data?.trialUsed ?? false, false);

  // 4. Valid HMAC with exact payable_amount activates BOTH collections and sets trialUsed=true
  const validSig = await computeHmacSha256Hex(utf8ToBytes(rawPayload), env.FAMGATEWAY_API_KEY);
  const okRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": validSig },
      body: rawPayload
    }),
    env
  );
  assert.equal(okRes.status, 200);
  assert.equal((await okRes.json()).status, "fulfilled");
  assert.equal(db.store.get("subscriptions/user1").data.active, true);
  assert.equal(db.store.get("user_subscriptions/user1").data.status, "active");
  assert.equal(db.store.get("user_subscriptions/user1").data.trialUsed, true);

  // 5. Duplicate webhook is idempotent (already_processed)
  const dupRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": validSig },
      body: rawPayload
    }),
    env
  );
  assert.equal(dupRes.status, 200);
  assert.equal((await dupRes.json()).status, "already_processed");

  // 6. Second trial order blocked because trialUsed=true
  const retryRes = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "trial_1day" })
    }),
    env
  );
  assert.equal(retryRes.status, 403);
});

test("user_subscriptions expiry consistency across /checkMySubscription, /ai/tutor, /gamification, and Cron scheduled()", async () => {
  const now = Date.UTC(2026, 11, 24, 12, 0, 0);
  const futureTs = FirestoreTimestamp.fromMillis(now + 86_400_000);
  const pastTs = FirestoreTimestamp.fromMillis(now - 60_000);

  const { app, env, db } = makeSuite({
    nowMs: now,
    initial: {
      // Spark user_subscriptions ONLY (no legacy subscriptions doc)
      "users/user1": { username: "Ishan", premiumActive: true, subscriptionTier: "PREMIUM_MONTHLY", totalXp: 100 },
      "user_subscriptions/user1": {
        userId: "user1",
        planId: "monthly",
        tier: "PREMIUM_MONTHLY",
        status: "active",
        startDate: pastTs,
        endDate: futureTs,
        trialUsed: true,
        updatedAt: FirestoreTimestamp.fromMillis(now)
      },
      // Expired Spark record whose Cron hasn't run yet
      "users/expired1": { username: "Old", premiumActive: true, subscriptionTier: "TRIAL_1DAY" },
      "user_subscriptions/expired1": {
        userId: "expired1",
        planId: "trial_1day",
        tier: "TRIAL_1DAY",
        status: "active",
        startDate: FirestoreTimestamp.fromMillis(now - 2 * 86_400_000),
        endDate: pastTs,
        trialUsed: true,
        updatedAt: FirestoreTimestamp.fromMillis(now - 10_000)
      },
      "payment_orders/stale_ord": {
        orderId: "stale_ord",
        uid: "expired1",
        planId: "trial_1day",
        tier: "TRIAL_1DAY",
        status: "PENDING",
        expiresAt: pastTs
      },
      "pending_trial_locks/expired1": {
        uid: "expired1",
        orderId: "stale_ord",
        nonce: "n1",
        expiresAt: pastTs
      }
    }
  });

  // Active Spark-only user CAN use /ai/tutor with DEFAULT_TIER_AI_LIMITS fallback (250 for PREMIUM_MONTHLY)
  const aiRes = await app.fetch(
    new Request("https://worker.test/ai/tutor", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ userMessage: "Hello coach!" })
    }),
    env
  );
  assert.equal(aiRes.status, 200);
  const aiBody = await aiRes.json();
  assert.equal(aiBody.usage.limit, 250);
  assert.equal(aiBody.usage.used, 1);

  // Active Spark-only user CAN record gamification XP
  const gamRes = await app.fetch(
    new Request("https://worker.test/gamification/record-activity", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ eventType: "AI_TUTOR_TURN", entityId: "turn_1" })
    }),
    env
  );
  assert.equal(gamRes.status, 200);
  const gamBody = await gamRes.json();
  assert.equal(gamBody.xpAwarded, 15);

  // Cron scheduled() expires overdue user_subscriptions, marks user inactive, preserves trialUsed, and releases lock
  let waitPromise = null;
  const cronResult = await app.scheduled(
    { cron: "*/15 * * * *" },
    env,
    { waitUntil: (p) => { waitPromise = p; } }
  );
  if (waitPromise) await waitPromise;
  assert.equal(cronResult.expiredUserSubscriptions, 1);
  assert.equal(cronResult.expiredOrders, 1);
  assert.equal(db.store.get("user_subscriptions/expired1").data.status, "expired");
  assert.equal(db.store.get("user_subscriptions/expired1").data.trialUsed, true);
  assert.equal(db.store.get("users/expired1").data.premiumActive, false);
  assert.equal(db.store.has("pending_trial_locks/expired1"), false);

  // /checkMySubscription downgrades stale expired user_subscriptions while preserving trialUsed
  await db.collection("user_subscriptions").doc("user1").update({
    endDate: pastTs
  });
  const checkRes = await app.fetch(
    new Request("https://worker.test/checkMySubscription", {
      method: "GET",
      headers: { Authorization: "Bearer token-user-1" }
    }),
    env
  );
  assert.equal(checkRes.status, 200);
  const checkBody = await checkRes.json();
  assert.equal(checkBody.premiumActive, false);
  assert.equal(checkBody.trialUsed, true);
  assert.equal(db.store.get("user_subscriptions/user1").data.status, "expired");
  assert.equal(db.store.get("user_subscriptions/user1").data.trialUsed, true);

  // Expired user is immediately blocked from /ai/tutor
  const blockedAi = await app.fetch(
    new Request("https://worker.test/ai/tutor", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ userMessage: "Should be blocked" })
    }),
    env
  );
  assert.equal(blockedAi.status, 403);
});

test("AI daily quota cap is enforced and /account/delete cleans up user records in batch", async () => {
  const now = Date.UTC(2026, 11, 24, 12, 0, 0);
  const { app, env, db } = makeSuite({
    nowMs: now,
    initial: {
      "users/user1": { username: "Ishan", premiumActive: true, subscriptionTier: "PREMIUM_WEEKLY" },
      "subscriptions/user1": {
        userId: "user1",
        tier: "PREMIUM_WEEKLY",
        planId: "weekly",
        active: true,
        expiresAt: FirestoreTimestamp.fromMillis(now + 86_400_000),
        fairUseDailyAiLimit: 10
      },
      "ai_daily_usage/user1_2026-12-24": { uid: "user1", dateUtc: "2026-12-24", count: 10, limit: 10 },
      "users/user1/lesson_progress/l1": { completed: true },
      "users/user1/saved_words/w1": { word: "fluency" },
      "leaderboard/user1": { uid: "user1", totalXp: 50 }
    }
  });

  // Quota hit returns 429
  const quotaRes = await app.fetch(
    new Request("https://worker.test/ai/tutor", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ userMessage: "Over quota" })
    }),
    env
  );
  assert.equal(quotaRes.status, 429);

  // /account/delete removes user docs atomically without violating Worker subrequest limits
  const delRes = await app.fetch(
    new Request("https://worker.test/account/delete", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ confirm: "DELETE" })
    }),
    env
  );
  assert.equal(delRes.status, 200);
  assert.equal(db.store.has("users/user1"), false);
  assert.equal(db.store.has("users/user1/lesson_progress/l1"), false);
  assert.equal(db.store.has("users/user1/saved_words/w1"), false);
  assert.equal(db.store.has("leaderboard/user1"), false);
});

test("Admin update mirrors both subscriptions and user_subscriptions without resetting trialUsed", async () => {
  const now = Date.UTC(2026, 11, 24, 12, 0, 0);
  const { app, env, db } = makeSuite({
    nowMs: now,
    initial: {
      "users/user1": { username: "Ishan", premiumActive: false, subscriptionTier: "NONE" },
      "user_subscriptions/user1": {
        userId: "user1",
        status: "expired",
        tier: "TRIAL_1DAY",
        trialUsed: true
      }
    }
  });

  const grantRes = await app.fetch(
    new Request("https://worker.test/adminUpdateUserSubscription", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-admin" },
      body: JSON.stringify({ targetUid: "user1", tier: "PREMIUM_MONTHLY", durationDays: 30 })
    }),
    env
  );
  assert.equal(grantRes.status, 200);
  assert.equal(db.store.get("subscriptions/user1").data.active, true);
  assert.equal(db.store.get("user_subscriptions/user1").data.status, "active");
  assert.equal(db.store.get("user_subscriptions/user1").data.trialUsed, true);

  // Revoke preserves trialUsed: true
  const revokeRes = await app.fetch(
    new Request("https://worker.test/adminUpdateUserSubscription", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-admin" },
      body: JSON.stringify({ targetUid: "user1", tier: "NONE" })
    }),
    env
  );
  assert.equal(revokeRes.status, 200);
  assert.equal(db.store.get("subscriptions/user1").data.status, "REVOKED");
  assert.equal(db.store.get("user_subscriptions/user1").data.status, "revoked");
  assert.equal(db.store.get("user_subscriptions/user1").data.trialUsed, true);
});

test("FamGateway webhook separates synthetic is_test events from real orders while keeping HMAC, 404, amount, and idempotency strict", async () => {
  const now = Date.UTC(2026, 11, 24, 12, 0, 0);
  const { app, env, db } = makeSuite({
    nowMs: now,
    initial: {
      "users/user1": { username: "Ishan", premiumActive: false, subscriptionTier: "NONE" },
      "payment_orders/FG_REAL_PENDING": {
        orderId: "FG_REAL_PENDING",
        uid: "user1",
        planId: "monthly",
        planName: "Monthly Premium",
        tier: "PREMIUM_MONTHLY",
        amountInr: 99,
        payableAmountInr: 99.03,
        durationDays: 30,
        fairUseDailyAiLimit: 250,
        status: "PENDING"
      }
    }
  });

  const sign = (raw) => computeHmacSha256Hex(utf8ToBytes(raw), env.FAMGATEWAY_API_KEY);
  const storeCountBefore = db.store.size;

  const syntheticPayload = JSON.stringify({
    event: "payment.success",
    order_id: "TEST-6B2DE168EB697",
    amount: "100.00",
    payable_amount: "100.00",
    status: "success",
    transaction_id: "TEST_TXN_6B2DE168EB69F",
    utr: "884102246997",
    sender_name: "FamGateway Tester",
    payment_time: "25-12-2026 08:52:16",
    timestamp: 1798168936,
    is_test: true
  });

  // 1. Unsigned / bad signature synthetic test event MUST still be rejected with 401
  const unsignedTestRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": "00".repeat(32) },
      body: syntheticPayload
    }),
    env
  );
  assert.equal(unsignedTestRes.status, 401);
  assert.equal(db.store.size, storeCountBefore);

  // 2. Signed synthetic test event returns 200 test_event_ignored with zero Firestore writes
  const testSig = await sign(syntheticPayload);
  const signedTestRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": testSig },
      body: syntheticPayload
    }),
    env
  );
  assert.equal(signedTestRes.status, 200);
  const signedTestBody = await signedTestRes.json();
  assert.equal(signedTestBody.status, "test_event_ignored");
  assert.equal(signedTestBody.is_test, true);
  assert.equal(signedTestBody.order_id, "TEST-6B2DE168EB697");
  assert.equal(db.store.size, storeCountBefore);
  assert.equal(db.store.get("subscriptions/user1"), undefined);

  // 3. Signed synthetic test event targeting a REAL pending order ID must NOT activate or mark PAID
  const spoofedPendingTest = JSON.stringify({
    event: "payment.success",
    order_id: "FG_REAL_PENDING",
    amount: "99.00",
    payable_amount: "99.03",
    utr: "TEST_UTR_0001",
    is_test: true
  });
  const spoofedTestRes = await app.fetch(
    new Request("https://worker.test/famgatewayWebhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": await sign(spoofedPendingTest) },
      body: spoofedPendingTest
    }),
    env
  );
  assert.equal(spoofedTestRes.status, 200);
  assert.equal((await spoofedTestRes.json()).status, "test_event_ignored");
  assert.equal(db.store.get("payment_orders/FG_REAL_PENDING").data.status, "PENDING");
  assert.equal(db.store.get("users/user1").data.premiumActive, false);

  // 4. Signed non-test event for unknown order still returns 404 order_not_found
  const unknownRealPayload = JSON.stringify({
    event: "payment.success",
    order_id: "FG_UNKNOWN_999",
    amount: "99.00",
    payable_amount: "99.00",
    utr: "UTR_UNKNOWN_999"
  });
  const unknownRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": await sign(unknownRealPayload) },
      body: unknownRealPayload
    }),
    env
  );
  assert.equal(unknownRes.status, 404);
  assert.equal((await unknownRes.json()).status, "order_not_found");
  assert.equal(db.store.size, storeCountBefore);

  // 5. Signed real event with wrong amount returns 409 and does NOT activate subscription
  const badAmountPayload = JSON.stringify({
    event: "payment.success",
    order_id: "FG_REAL_PENDING",
    amount: "99.00",
    payable_amount: "99.01",
    utr: "UTR_BAD_AMT"
  });
  const badAmountRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": await sign(badAmountPayload) },
      body: badAmountPayload
    }),
    env
  );
  assert.equal(badAmountRes.status, 409);
  assert.equal((await badAmountRes.json()).status, "amount_mismatch");
  assert.equal(db.store.get("payment_orders/FG_REAL_PENDING").data.status, "PENDING");
  assert.equal(db.store.get("users/user1").data.premiumActive, false);

  // 6. Signed real event with matching payable amount transitions PENDING -> PAID and activates subscription
  const realPayload = JSON.stringify({
    event: "payment.success",
    order_id: "FG_REAL_PENDING",
    amount: "99.00",
    payable_amount: "99.03",
    utr: "UTR_REAL_20261224",
    transaction_id: "TXN_REAL_01",
    sender_name: "Ishan"
  });
  const realSig = await sign(realPayload);
  const realRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": realSig },
      body: realPayload
    }),
    env
  );
  assert.equal(realRes.status, 200);
  assert.equal((await realRes.json()).status, "fulfilled");
  assert.equal(db.store.get("payment_orders/FG_REAL_PENDING").data.status, "PAID");
  assert.equal(db.store.get("subscriptions/user1").data.active, true);
  assert.equal(db.store.get("user_subscriptions/user1").data.status, "active");
  assert.equal(db.store.get("users/user1").data.premiumActive, true);
  assert.equal(db.store.get("payment_transactions/utr_UTR_REAL_20261224").data.status, "PAID");

  // 7. Duplicate real webhook delivery is idempotent (already_processed)
  const dupRes = await app.fetch(
    new Request("https://worker.test/famgatewayWebhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": realSig },
      body: realPayload
    }),
    env
  );
  assert.equal(dupRes.status, 200);
  assert.equal((await dupRes.json()).status, "already_processed");
});

