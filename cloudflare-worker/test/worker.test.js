import test from "node:test";
import assert from "node:assert/strict";
import { computeHmacSha256Hex, utf8ToBytes } from "../src/crypto.js";
import { FirestoreTimestamp, serverTimestamp, isFirestoreTimestamp } from "../src/firestoreRest.js";
import { createPaymentService } from "../src/lib/service.js";
import { createAiProxyService } from "../src/lib/aiService.js";
import { createGamificationService } from "../src/lib/gamificationService.js";
import { createUpdateService, normalizeUpdateConfig } from "../src/lib/updateService.js";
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

  let txQueue = Promise.resolve();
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
      const run = txQueue.then(async () => {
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
      });
      txQueue = run.catch(() => {});
      return run;
    }
  };
}

function makeSuite({ nowMs = Date.UTC(2026, 11, 24, 12, 0, 0), initial = {}, paymentsEnabled = "true", geminiKey = "test-gemini-key", famKey = "test-fam-key", orderExpiryMinutes = "15", geminiFetch = null, famFetch = null } = {}) {
  let currentNowMs = nowMs;
  const db = makeInMemoryFirestore(initial, () => currentNowMs);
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
      if (String(url).includes("verify-order.php")) {
        return new Response(
          JSON.stringify({ status: "pending" }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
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
    ORDER_EXPIRY_MINUTES: String(orderExpiryMinutes),
    ALLOWED_ORIGINS: "https://speakmate.example.com"
  };

  const getAllowedOrigins = () => new Set(["https://speakmate.example.com"]);
  const paymentService = createPaymentService({
    db,
    auth,
    serverTimestamp,
    fromMillis: (ms) => FirestoreTimestamp.fromMillis(ms),
    nowTimestamp: () => FirestoreTimestamp.now(currentNowMs),
    isTimestamp: isFirestoreTimestamp,
    fetchFn,
    getApiKey: () => (env.PAYMENTS_ENABLED === "true" ? env.FAMGATEWAY_API_KEY : null),
    getWebhookUrl: () => "https://worker.example.com/api/payments/famgateway/webhook",
    getAllowedOrigins,
    getTrialCutoffMs: () => Date.UTC(2026, 11, 22, 6, 0, 0),
    getOrderExpiryMs: () => {
      const mins = Number(env.ORDER_EXPIRY_MINUTES);
      return Number.isFinite(mins) && mins >= 1 ? Math.min(1440, Math.floor(mins)) * 60_000 : 15 * 60_000;
    },
    nowMs: () => currentNowMs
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

  const updateService = createUpdateService({ db });

  const app = createWorkerApp({
    getHandlers: async () => ({
      ...paymentService,
      ...aiService,
      ...gamificationService,
      ...updateService
    }),
    logger: { log() {}, warn() {}, error() {} }
  });

  return {
    app,
    env,
    db,
    nowMs: currentNowMs,
    getNow: () => currentNowMs,
    setNow: (ms) => {
      currentNowMs = ms;
    }
  };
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

test("All 25 migrated routes are registered and reachable", async () => {
  assert.equal(ROUTE_KEYS.length, 25);
  const { app, env } = makeSuite({ paymentsEnabled: "true" });
  for (const route of ROUTE_KEYS) {
    const method =
      route === "/ai/usage" ||
      route === "/checkMySubscription" ||
      route === "/api/payments/famgateway/subscription" ||
      route === "/app-update.json" ||
      route === "/api/app-update"
        ? "GET"
        : "POST";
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

test("AI proxy supports English, Bengali, and Hindi prompts without breaking schemas", async () => {
  const capturedPrompts = [];
  const now = () => Date.UTC(2026, 11, 25, 10, 0, 0);
  const db = makeInMemoryFirestore({
    "users/u_lang": { email: "learner@example.com", accountSuspended: false },
    "subscriptions/u_lang": {
      active: true,
      tier: "PREMIUM_MONTHLY",
      fairUseDailyAiLimit: 100,
      expiresAt: FirestoreTimestamp.fromMillis(now() + 86_400_000)
    }
  }, now);

  const aiService = createAiProxyService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "u_lang", email: "learner@example.com", email_verified: true };
      }
    },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key-for-unit-test",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async (url, init) => {
      const payload = JSON.parse(init.body);
      capturedPrompts.push({ url, payload });
      if (url.includes("generateContent") && init.body.includes("bengaliExplanation") === false) {
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ text: "REPLY: Hi!\nTIP: OK\nNATIVE: हिन्दी टिप\nSUGGESTIONS: A|B|C\nEMOTION: WARM" }] } }]
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response(JSON.stringify({
        candidates: [{ content: { parts: [{ text: JSON.stringify({ conversationalReply: "Hello!", hasMistake: false }) }] } }]
      }), { status: 200, headers: { "Content-Type": "application/json" } });
    }
  });

  function makeReqRes(body) {
    let statusCode = 200;
    let jsonBody = null;
    const req = { method: "POST", headers: { authorization: "Bearer token" }, body };
    const res = {
      set() {},
      status(code) { statusCode = code; return res; },
      send() { return res; },
      json(data) { jsonBody = data; return res; }
    };
    return { req, res, getStatus: () => statusCode, getJson: () => jsonBody };
  }

  // Animated tutor with Hindi nativeLanguage
  const animCall = makeReqRes({
    userMessage: "Aaj main thak gaya hoon",
    nativeLanguage: "Hindi"
  });
  await aiService.handleAiAnimatedTutor(animCall.req, animCall.res);
  assert.equal(animCall.getStatus(), 200);
  assert.equal(animCall.getJson().ok, true);
  assert.match(capturedPrompts[0].payload.contents[0].parts[0].text, /Hindi \(हिन्दी\)/);

  // Translate word with Hindi targetLanguage
  const trCall = makeReqRes({
    word: "confident",
    contextSentence: "I want to feel confident speaking English.",
    targetLanguage: "Hindi"
  });
  await aiService.handleAiTranslate(trCall.req, trCall.res);
  assert.equal(trCall.getStatus(), 200);
  assert.match(capturedPrompts[1].payload.contents[0].parts[0].text, /Hindi \(हिन्दी\)/);

  // Tutor keeps response schema intact with Bengali
  const tutCall = makeReqRes({
    userMessage: "Ami English bolte chai",
    nativeLanguage: "Bengali"
  });
  await aiService.handleAiTutor(tutCall.req, tutCall.res);
  assert.equal(tutCall.getStatus(), 200);
  assert.equal(tutCall.getJson().ok, true);
  assert.equal(typeof tutCall.getJson().data.conversationalReply, "string");
  assert.equal(typeof tutCall.getJson().data.hasMistake, "boolean");
});

test("AI proxy separates learningLanguage from nativeLanguage for Hindi learning with Bengali, Hindi, and English explanations", async () => {
  const now = () => Date.UTC(2026, 11, 24, 12, 0, 0);
  const captured = [];
  const db = makeInMemoryFirestore({
    "users/u_hi": { premiumActive: true, subscriptionTier: "PREMIUM_MONTHLY" },
    "subscriptions/u_hi": {
      active: true,
      tier: "PREMIUM_MONTHLY",
      fairUseDailyAiLimit: 100,
      expiresAt: FirestoreTimestamp.fromMillis(now() + 86_400_000)
    }
  }, now);

  const aiService = createAiProxyService({
    db,
    auth: { async verifyIdToken() { return { uid: "u_hi", email: "hi@example.com", email_verified: true }; } },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key-for-unit-test",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async (url, init) => {
      const payload = JSON.parse(init.body);
      captured.push({ url, payload });
      if (url.includes("tts")) {
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ inlineData: { mimeType: "audio/wav", data: "UklGRg==" } }] } }]
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      if (payload.generationConfig?.responseMimeType === "application/json") {
        // Tutor, X-Ray, or Lesson Generator
        const sys = JSON.stringify(payload.systemInstruction || {});
        if (sys.includes("conversationalReply") || JSON.stringify(payload.contents).includes("conversationalReply")) {
          return new Response(JSON.stringify({
            candidates: [{ content: { parts: [
              { thought: true, text: "{broken thinking output}" },
              { text: JSON.stringify({ conversationalReply: "नमस्ते! आप कैसे हैं?", hasMistake: false, bengaliExplanation: "ভালো বলেছেন!" }) }
            ] } }]
          }), { status: 200, headers: { "Content-Type": "application/json" } });
        }
        if (JSON.stringify(payload.contents).includes("overallScore")) {
          return new Response(JSON.stringify({
            candidates: [{ content: { parts: [{ text: JSON.stringify({ overallScore: 82, fluencyScore: 80, grammarScore: 84, vocabularyScore: 80, confidenceScore: 84, strengths: ["Good Hindi"], weaknesses: [], correctedSentences: [], recommendations: [], suggestedExercises: [] }) }] } }]
          }), { status: 200, headers: { "Content-Type": "application/json" } });
        }
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ text: JSON.stringify({ title: "Hindi Basics", introduction: "Intro", grammarSummary: "SOV", vocabulary: ["नमस्ते"], dialogueLines: ["A: नमस्ते"], exercises: ["Try"], speakingTask: "Speak" }) }] } }]
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response(JSON.stringify({
        candidates: [{ content: { parts: [{ text: "REPLY: नमस्ते!\nTIP: OK\nBN: ভালো!\nNATIVE: বাংলা টিপ\nSUGGESTIONS: हाँ|और बताइए|धन्यवाद\nEMOTION: WARM" }] } }]
      }), { status: 200, headers: { "Content-Type": "application/json" } });
    }
  });

  function makeReqRes(body) {
    let statusCode = 200;
    let jsonBody = null;
    const req = { method: "POST", headers: { authorization: "Bearer token" }, body };
    const res = {
      set() {},
      status(code) { statusCode = code; return res; },
      send() { return res; },
      json(data) { jsonBody = data; return res; }
    };
    return { req, res, getStatus: () => statusCode, getJson: () => jsonBody };
  }

  // 1. Bengali user learning Hindi via /ai/tutor (with thought part filtering + history sanitization + thinkingConfig)
  const tutorCall = makeReqRes({
    userMessage: "Main Hindi seekh raha hoon",
    learningLanguage: "Hindi",
    nativeLanguage: "Bengali",
    fastMode: true,
    history: [
      { role: "model", text: "Leading model turn should be dropped" },
      { role: "user", text: "Hi 1" },
      { role: "user", text: "Hi 2" },
      { role: "model", text: "Namaste!" },
      { role: "user", text: "Trailing user turn should be dropped" }
    ]
  });
  await aiService.handleAiTutor(tutorCall.req, tutorCall.res);
  assert.equal(tutorCall.getStatus(), 200);
  assert.equal(tutorCall.getJson().data.conversationalReply, "नमस्ते! आप कैसे हैं?");
  const tutorPayload = captured[0].payload;
  assert.equal(tutorPayload.generationConfig.temperature, undefined);
  assert.equal(tutorPayload.generationConfig.thinkingConfig.thinkingLevel, "MINIMAL");
  assert.ok(tutorPayload.generationConfig.maxOutputTokens >= 1536);
  // Merged history should start with user, alternate, and end with the new user turn
  assert.equal(tutorPayload.contents[0].role, "user");
  assert.equal(tutorPayload.contents[0].parts[0].text, "Hi 1\nHi 2");
  assert.equal(tutorPayload.contents.at(-1).role, "user");
  const tutorPromptText = JSON.stringify(tutorPayload);
  assert.match(tutorPromptText, /Hindi/i);
  assert.match(tutorPromptText, /Bengali/i);

  // 2. Voice call with Hindi learning + English explanation
  const vcCall = makeReqRes({
    userMessage: "Aap kaise hain",
    learningLanguage: "Hindi",
    nativeLanguage: "English"
  });
  await aiService.handleAiVoiceCall(vcCall.req, vcCall.res);
  assert.equal(vcCall.getStatus(), 200);
  assert.match(JSON.stringify(captured[1].payload), /Hindi/);
  assert.ok(captured[1].payload.generationConfig.maxOutputTokens >= 512);

  // 3. Animated tutor with Hindi learning + Bengali explanation
  const animCall = makeReqRes({
    userMessage: "Mujhe bazaar jaana hai",
    learningLanguage: "Hindi",
    nativeLanguage: "Bengali"
  });
  await aiService.handleAiAnimatedTutor(animCall.req, animCall.res);
  assert.equal(animCall.getStatus(), 200);
  assert.match(JSON.stringify(captured[2].payload), /Hindi/);
  assert.match(JSON.stringify(captured[2].payload), /Bengali/);

  // 4. Fluency X-Ray, Lesson Generator, Teacher, Translate, TTS
  const xrCall = makeReqRes({ transcript: "Main roz subah Hindi bolne ka abhyaas karta hoon", learningLanguage: "Hindi", nativeLanguage: "Bengali" });
  await aiService.handleAiFluencyXRay(xrCall.req, xrCall.res);
  assert.equal(xrCall.getStatus(), 200);

  const lgCall = makeReqRes({ topic: "Market bargaining", cefrLevel: "A1", goal: "Daily conversation", durationMinutes: 5, learningLanguage: "Hindi", nativeLanguage: "Bengali" });
  await aiService.handleAiLessonGenerator(lgCall.req, lgCall.res);
  assert.equal(lgCall.getStatus(), 200);

  const tCall = makeReqRes({ question: "When do we use ने?", learningLanguage: "Hindi", nativeLanguage: "Bengali" });
  await aiService.handleAiTeacher(tCall.req, tCall.res);
  assert.equal(tCall.getStatus(), 200);

  const trCall = makeReqRes({ word: "धन्यवाद", learningLanguage: "Hindi", targetLanguage: "Bengali" });
  await aiService.handleAiTranslate(trCall.req, trCall.res);
  assert.equal(trCall.getStatus(), 200);

  const ttsCall = makeReqRes({ text: "नमस्ते", learningLanguage: "Hindi" });
  await aiService.handleAiTts(ttsCall.req, ttsCall.res);
  assert.equal(ttsCall.getStatus(), 200);
  assert.equal(ttsCall.getJson().data.mimeType, "audio/wav");
});

test("AI proxy classifies upstream failures, falls back on 404/400/MAX_TOKENS, avoids fallback on 403, and returns 503 on auth verifier outage", async () => {
  const now = () => Date.UTC(2026, 11, 24, 12, 0, 0);
  const db = makeInMemoryFirestore({
    "users/u_err": { premiumActive: true, subscriptionTier: "PREMIUM_MONTHLY" },
    "subscriptions/u_err": {
      active: true,
      tier: "PREMIUM_MONTHLY",
      fairUseDailyAiLimit: 100,
      expiresAt: FirestoreTimestamp.fromMillis(now() + 86_400_000)
    }
  }, now);

  function makeReqRes(body) {
    let statusCode = 200;
    let jsonBody = null;
    const req = { method: "POST", headers: { authorization: "Bearer token" }, body };
    const res = {
      set() {},
      status(code) { statusCode = code; return res; },
      send() { return res; },
      json(data) { jsonBody = data; return res; }
    };
    return { req, res, getStatus: () => statusCode, getJson: () => jsonBody };
  }

  // Case A: Auth verifier transient 503 must return 503, NOT 401 "session expired"
  const outageSvc = createAiProxyService({
    db,
    auth: {
      async verifyIdToken() {
        const e = new Error("JWKS fetch failed");
        e.status = 503;
        throw e;
      }
    },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async () => { throw new Error("Should not reach Gemini"); }
  });
  const outageCall = makeReqRes({ userMessage: "Hi" });
  await outageSvc.handleAiTutor(outageCall.req, outageCall.res);
  assert.equal(outageCall.getStatus(), 503);
  assert.equal(outageCall.getJson().errorCode, "AUTH_VERIFIER_UNAVAILABLE");

  // Case B: Primary returns 404 model not found -> falls back cleanly to secondary model (200)
  const seenModels404 = [];
  const fallbackSvc = createAiProxyService({
    db,
    auth: { async verifyIdToken() { return { uid: "u_err", email: "e@example.com", email_verified: true }; } },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async (url) => {
      seenModels404.push(url);
      if (seenModels404.length === 1) {
        return new Response(JSON.stringify({ error: { code: 404, status: "NOT_FOUND", message: "Model missing" } }), { status: 404 });
      }
      return new Response(JSON.stringify({
        candidates: [{ content: { parts: [{ text: JSON.stringify({ conversationalReply: "Recovered!", hasMistake: false }) }] } }]
      }), { status: 200 });
    }
  });
  const fbCall = makeReqRes({ userMessage: "Hello" });
  await fallbackSvc.handleAiTutor(fbCall.req, fbCall.res);
  assert.equal(fbCall.getStatus(), 200);
  assert.equal(seenModels404.length, 2);
  assert.equal(fbCall.getJson().data.conversationalReply, "Recovered!");

  // Case C: 403 invalid key must NOT retry fallback and must NOT leak key text
  let calls403 = 0;
  const authErrSvc = createAiProxyService({
    db,
    auth: { async verifyIdToken() { return { uid: "u_err", email: "e@example.com", email_verified: true }; } },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "AIzaSecretFakeKey1234567890",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async () => {
      calls403++;
      return new Response(JSON.stringify({
        error: { code: 403, status: "PERMISSION_DENIED", message: "Bad key AIzaSecretFakeKey1234567890" }
      }), { status: 403 });
    }
  });
  const err403Call = makeReqRes({ userMessage: "Hello" });
  await authErrSvc.handleAiTutor(err403Call.req, err403Call.res);
  assert.equal(calls403, 1);
  assert.equal(err403Call.getStatus(), 502);
  assert.equal(err403Call.getJson().errorCode, "UPSTREAM_AUTH_ERROR");
  assert.ok(!err403Call.getJson().error.includes("AIza"));

  // Case D: 429 rate limit returns honest busy message + UPSTREAM_RATE_LIMITED
  const rateSvc = createAiProxyService({
    db,
    auth: { async verifyIdToken() { return { uid: "u_err", email: "e@example.com", email_verified: true }; } },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async () => new Response(JSON.stringify({
      error: { code: 429, status: "RESOURCE_EXHAUSTED", message: "Quota exceeded" }
    }), { status: 429 })
  });
  const rateCall = makeReqRes({ userMessage: "Hello" });
  await rateSvc.handleAiTutor(rateCall.req, rateCall.res);
  assert.equal(rateCall.getStatus(), 503);
  assert.equal(rateCall.getJson().errorCode, "UPSTREAM_RATE_LIMITED");
  assert.match(rateCall.getJson().error, /busy/i);

  // Case E: SAFETY block returns 422 UPSTREAM_SAFETY_BLOCK
  const safetySvc = createAiProxyService({
    db,
    auth: { async verifyIdToken() { return { uid: "u_err", email: "e@example.com", email_verified: true }; } },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async () => new Response(JSON.stringify({
      promptFeedback: { blockReason: "SAFETY" },
      candidates: []
    }), { status: 200 })
  });
  const safetyCall = makeReqRes({ userMessage: "Blocked test" });
  await safetySvc.handleAiTutor(safetyCall.req, safetyCall.res);
  assert.equal(safetyCall.getStatus(), 422);
  assert.equal(safetyCall.getJson().errorCode, "UPSTREAM_SAFETY_BLOCK");

  // Case F: TTS falls back to gemini-3.8-flash-lite-tts on 404
  const ttsUrls = [];
  const ttsSvc = createAiProxyService({
    db,
    auth: { async verifyIdToken() { return { uid: "u_err", email: "e@example.com", email_verified: true }; } },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    getModels: () => ({ fast: "gemini-3.5-flash-lite", quality: "gemini-4-hydrogen", tts: "gemini-3.8-flash-tts", ttsFallback: "gemini-3.8-flash-lite-tts" }),
    fetchFn: async (url) => {
      ttsUrls.push(url);
      if (ttsUrls.length === 1) return new Response(JSON.stringify({ error: { code: 404, status: "NOT_FOUND" } }), { status: 404 });
      return new Response(JSON.stringify({
        candidates: [{ content: { parts: [{ inlineData: { mimeType: "audio/wav", data: "UklGRg==" } }] } }]
      }), { status: 200 });
    }
  });
  const ttsFbCall = makeReqRes({ text: "नमस्ते", learningLanguage: "Hindi" });
  await ttsSvc.handleAiTts(ttsFbCall.req, ttsFbCall.res);
  assert.equal(ttsFbCall.getStatus(), 200);
  assert.equal(ttsUrls.length, 2);
  assert.match(ttsUrls[1], /flash-lite-tts/);
});

test("AI proxy separates learningLanguage=Bengali from English and Hindi explanation languages across endpoints", async () => {
  const now = () => Date.UTC(2026, 11, 25, 11, 0, 0);
  const captured = [];
  const db = makeInMemoryFirestore({
    "users/u_bn": { premiumActive: true, subscriptionTier: "PREMIUM_MONTHLY" },
    "subscriptions/u_bn": {
      active: true,
      tier: "PREMIUM_MONTHLY",
      fairUseDailyAiLimit: 100,
      expiresAt: FirestoreTimestamp.fromMillis(now() + 86_400_000)
    }
  }, now);

  const aiService = createAiProxyService({
    db,
    auth: { async verifyIdToken() { return { uid: "u_bn", email: "bn@example.com", email_verified: true }; } },
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getGeminiApiKey: () => "fake-key-for-unit-test",
    getAllowedOrigins: () => new Set(),
    nowMs: now,
    fetchFn: async (url, init) => {
      const payload = JSON.parse(init.body);
      captured.push({ url, payload });
      if (url.includes("tts")) {
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ inlineData: { mimeType: "audio/wav", data: "UklGRg==" } }] } }]
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      if (payload.generationConfig?.responseMimeType === "application/json") {
        const promptText = JSON.stringify(payload.contents || []);
        if (promptText.includes("Learner says:")) {
          return new Response(JSON.stringify({
            candidates: [{ content: { parts: [{ text: JSON.stringify({ conversationalReply: "নমস্কার! আপনি কেমন আছেন?", hasMistake: false, bengaliExplanation: "Great polite greeting!" }) }] } }]
          }), { status: 200, headers: { "Content-Type": "application/json" } });
        }
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ text: JSON.stringify({ title: "Bengali Basics", introduction: "Intro", grammarSummary: "SOV", vocabulary: ["নমস্কার"], dialogueLines: ["A: নমস্কার"], exercises: ["Try"], speakingTask: "Speak" }) }] } }]
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response(JSON.stringify({
        candidates: [{ content: { parts: [{ text: "REPLY: নমস্কার!\nTIP: OK\nBN: Polite greeting\nNATIVE: हिन्दी टिप\nSUGGESTIONS: ভালো আছি|ধন্যবাদ|আপনি কেমন?\nEMOTION: WARM" }] } }]
      }), { status: 200, headers: { "Content-Type": "application/json" } });
    }
  });

  function makeReqRes(body) {
    let statusCode = 200;
    let jsonBody = null;
    const req = { method: "POST", headers: { authorization: "Bearer token" }, body };
    const res = {
      set() {},
      status(code) { statusCode = code; return res; },
      send() { return res; },
      json(data) { jsonBody = data; return res; }
    };
    return { req, res, getStatus: () => statusCode, getJson: () => jsonBody };
  }

  // 1. /ai/tutor: English learner learning Bengali
  const tutorCall = makeReqRes({ userMessage: "Nomoshkar", learningLanguage: "Bengali", nativeLanguage: "English", cefrLevel: "A1" });
  await aiService.handleAiTutor(tutorCall.req, tutorCall.res);
  assert.equal(tutorCall.getStatus(), 200);
  assert.match(captured[0].payload.contents[0].parts[0].text, /Learning Language: Bengali \(বাংলা\)/);
  assert.match(captured[0].payload.contents[0].parts[0].text, /clear, learner-friendly English/);

  // 2. /ai/voice-call: Hindi learner learning Bengali
  const voiceCall = makeReqRes({ userMessage: "Kemon aachhen?", learningLanguage: "bangla", nativeLanguage: "Hindi", cefrLevel: "A1" });
  await aiService.handleAiVoiceCall(voiceCall.req, voiceCall.res);
  assert.equal(voiceCall.getStatus(), 200);
  assert.match(captured[1].payload.contents[0].parts[0].text, /warm natural Bengali \(বাংলা\)/);
  assert.match(captured[1].payload.contents[0].parts[0].text, /Hindi \(हिन्दी Devanagari script\)/);

  // 3. /ai/animated-tutor: learnBengaliMode with Hindi explanations
  const animCall = makeReqRes({ userMessage: "Teach me greetings", learningLanguage: "Bengali", nativeLanguage: "Hindi", learnBengaliMode: true });
  await aiService.handleAiAnimatedTutor(animCall.req, animCall.res);
  assert.equal(animCall.getStatus(), 200);
  assert.match(captured[2].payload.contents[0].parts[0].text, /TEACH BENGALI MODE/);
  assert.match(captured[2].payload.contents[0].parts[0].text, /Hindi \(हिन्दी Devanagari script\)/);

  // 4. /ai/lesson-generator
  const lessonCall = makeReqRes({ topic: "Greetings", goal: "Speak politely", cefrLevel: "A1", durationMinutes: 10, learningLanguage: "Bengali", nativeLanguage: "English" });
  await aiService.handleAiLessonGenerator(lessonCall.req, lessonCall.res);
  assert.equal(lessonCall.getStatus(), 200);
  assert.match(captured[3].payload.contents[0].parts[0].text, /Teach Bengali \(বাংলা script/);

  // 5. /ai/teacher
  const teacherCall = makeReqRes({ question: "Difference between আপনি and তুমি?", learningLanguage: "bn", nativeLanguage: "Hindi", cefrLevel: "A2" });
  await aiService.handleAiTeacher(teacherCall.req, teacherCall.res);
  assert.equal(teacherCall.getStatus(), 200);
  assert.match(captured[4].payload.contents[0].parts[0].text, /Precision Bengali Fluency Coach/);

  // 6. /ai/translate
  const translateCall = makeReqRes({ word: "ধন্যবাদ", contextSentence: "সাহায্যের জন্য ধন্যবাদ", learningLanguage: "Bengali", targetLanguage: "Hindi" });
  await aiService.handleAiTranslate(translateCall.req, translateCall.res);
  assert.equal(translateCall.getStatus(), 200);
  assert.match(captured[5].payload.contents[0].parts[0].text, /Bengali word\/phrase/);

  // 7. /ai/tts
  const ttsCall = makeReqRes({ text: "নমস্কার! আপনি কেমন আছেন?", learningLanguage: "Bengali" });
  await aiService.handleAiTts(ttsCall.req, ttsCall.res);
  assert.equal(ttsCall.getStatus(), 200);
  assert.match(captured[6].payload.contents[0].parts[0].text, /natural Bengali \(বাংলা\) pronunciation/);
});

test("app-update.json serves published v2.0 config and fails closed on missing or insecure URLs", async () => {
  assert.ok(ROUTE_KEYS.includes("/app-update.json"));
  assert.ok(ROUTE_KEYS.includes("/api/app-update"));

  const validUrl = "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0077075850.firebasestorage.app/o/apk%2FSpeakMateAI-v2.apk?alt=media";
  const publishedDb = makeInMemoryFirestore({
    "website_config/main": {
      packageName: "com.aistudio.speakmate.kqzmxp",
      versionCode: 12,
      versionName: "12.0.0",
      apkDownloadUrl: validUrl,
      whatsNew: ["Auto update checker", "Performance improvements"],
      minimumSupportedVersionCode: 10,
      forceUpdate: true,
      published: true,
      sha256Checksum: "A".repeat(64)
    }
  });
  const app = createWorkerApp({
    getHandlers: () => createUpdateService({ db: publishedDb })
  });
  const env = { FIREBASE_SERVICE_ACCOUNT_JSON: makeFakeServiceAccountJson() };

  const res1 = await app.fetch(new Request("https://speakmate.test/app-update.json"), env);
  assert.equal(res1.status, 200);
  const body1 = await res1.json();
  assert.equal(body1.appId, "com.aistudio.speakmate.kqzmxp");
  assert.equal(body1.versionCode, 12);
  assert.equal(body1.versionName, "12.0.0");
  assert.equal(body1.downloadUrl, validUrl);
  assert.equal(body1.minimumSupportedVersionCode, 10);
  assert.equal(body1.forceUpdate, true);
  assert.equal(body1.published, true);
  assert.equal(body1.sha256Checksum, "a".repeat(64));
  assert.deepEqual(body1.releaseNotes, ["Auto update checker", "Performance improvements"]);

  // Insecure http:// URL must fail closed (published=false, downloadUrl="")
  const insecure = normalizeUpdateConfig({
    packageName: "com.aistudio.speakmate.kqzmxp",
    versionCode: 15,
    versionName: "15.0.0",
    apkDownloadUrl: "http://evil.example.com/app.apk",
    published: true,
    forceUpdate: true
  });
  assert.equal(insecure.downloadUrl, "");
  assert.equal(insecure.published, false);
  assert.equal(insecure.forceUpdate, false);

  // Untrusted HTTPS domain must also fail closed
  const untrusted = normalizeUpdateConfig({
    packageName: "com.aistudio.speakmate.kqzmxp",
    versionCode: 15,
    versionName: "15.0.0",
    apkDownloadUrl: "https://evil.example.com/app.apk",
    published: true
  });
  assert.equal(untrusted.downloadUrl, "");
  assert.equal(untrusted.published, false);

  // Unpublished config keeps published=false
  const unpublished = normalizeUpdateConfig({
    packageName: "com.aistudio.speakmate.kqzmxp",
    versionCode: 11,
    versionName: "11.0.0",
    apkDownloadUrl: validUrl,
    published: false
  });
  assert.equal(unpublished.published, false);

  // Missing document returns safe unpublished payload
  const emptyApp = createWorkerApp({
    getHandlers: () => createUpdateService({ db: makeInMemoryFirestore({}) })
  });
  const resEmpty = await emptyApp.fetch(new Request("https://speakmate.test/api/app-update"), env);
  assert.equal(resEmpty.status, 200);
  const bodyEmpty = await resEmpty.json();
  assert.equal(bodyEmpty.published, false);
  assert.equal(bodyEmpty.versionCode, 0);

  // Non-GET rejected with 405
  const resPost = await app.fetch(new Request("https://speakmate.test/app-update.json", { method: "POST" }), env);
  assert.equal(resPost.status, 405);
});

test("Pending order lifecycle: Weekly pending does not block Monthly, auto-expires after 15m, allows retry, protects PROCESSING/PAID, and blocks EXPIRED fulfillment", async () => {
  const startNow = Date.UTC(2026, 11, 24, 12, 0, 0);
  let orderCounter = 0;
  const gatewayVerifyMap = new Map();

  const { app, env, db, setNow } = makeSuite({
    nowMs: startNow,
    orderExpiryMinutes: "15",
    initial: {
      "users/user1": { username: "Ishan", premiumActive: false, subscriptionTier: "NONE" },
      "plans/trial_1day": {
        planId: "trial_1day", name: "One-Day Trial", tier: "TRIAL_1DAY",
        priceInr: 1, durationDays: 1, fairUseDailyAiLimit: 100, published: true, active: true
      },
      "plans/weekly": {
        planId: "weekly", name: "Weekly Premium", tier: "PREMIUM_WEEKLY",
        priceInr: 49, durationDays: 7, fairUseDailyAiLimit: 200, published: true, active: true
      },
      "plans/monthly": {
        planId: "monthly", name: "Monthly Premium", tier: "PREMIUM_MONTHLY",
        priceInr: 99, durationDays: 30, fairUseDailyAiLimit: 250, published: true, active: true
      }
    },
    famFetch: async (url, init) => {
      const s = String(url);
      if (s.includes("create-order")) {
        const body = JSON.parse(init.body);
        orderCounter += 1;
        const oid = `fg_life_${orderCounter}`;
        gatewayVerifyMap.set(oid, { status: "pending" });
        return new Response(JSON.stringify({
          status: "success",
          data: {
            order_id: oid,
            payable_amount: Number(body.amount),
            qr_url: `https://famgateway.in/qr/${oid}`,
            checkout_url: `https://famgateway.in/pay/${oid}`,
            upi_id: "merchant@upi",
            upi_intent: `upi://pay?pa=merchant@upi&am=${body.amount}`
          }
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      if (s.includes("verify-order.php")) {
        const parsed = new URL(s);
        const oid = parsed.searchParams.get("order_id");
        const payload = gatewayVerifyMap.get(oid) || { status: "pending" };
        return new Response(JSON.stringify(payload), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response("not found", { status: 404 });
    }
  });

  // Scenario 1: ₹1 One-Day Trial purchase succeeds
  const trialCreate = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/create-order", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "trial_1day" })
    }),
    env
  );
  assert.equal(trialCreate.status, 200);
  const trialOrderId = (await trialCreate.json()).order.orderId;
  gatewayVerifyMap.set(trialOrderId, { status: "success", data: { amount: "1.00", utr: "UTR_TRIAL_L1" } });
  const trialVerify = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/status", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: trialOrderId })
    }),
    env
  );
  assert.equal(trialVerify.status, 200);
  const trialVerifyBody = await trialVerify.json();
  assert.equal(trialVerifyBody.status, "PAID");
  assert.equal(trialVerifyBody.message, "Payment successfully verified.");

  // Scenario 2: User selects Weekly ₹49 but abandons payment -> stays PENDING, does not upgrade to Weekly, does NOT block Monthly ₹99
  const weekly1 = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "weekly" })
    }),
    env
  );
  assert.equal(weekly1.status, 200);
  const weekly1Json = await weekly1.json();
  const weekly1Id = weekly1Json.order.orderId;
  assert.equal(weekly1Json.order.expiresAtMs, startNow + 15 * 60_000);
  assert.equal(db.store.get(`payment_orders/${weekly1Id}`).data.status, "PENDING");
  assert.equal(db.store.get("users/user1").data.subscriptionTier, "TRIAL_1DAY");

  const weeklyVerifyPending = await app.fetch(
    new Request("https://worker.test/verifyFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: weekly1Id })
    }),
    env
  );
  assert.equal((await weeklyVerifyPending.json()).message, "Payment is awaiting confirmation.");

  // Unrelated Monthly ₹99 is NOT blocked by PENDING Weekly ₹49
  const monthlyDuringWeeklyPending = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "monthly" })
    }),
    env
  );
  assert.equal(monthlyDuringWeeklyPending.status, 200);
  const monthly1Id = (await monthlyDuringWeeklyPending.json()).order.orderId;

  // Scenario 9: Concurrent order creation for Monthly returns 200 for one and 409 for duplicate
  const [concA, concB] = await Promise.all([
    app.fetch(
      new Request("https://worker.test/createFamOrder", {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
        body: JSON.stringify({ planId: "monthly" })
      }),
      env
    ),
    app.fetch(
      new Request("https://worker.test/createFamOrder", {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
        body: JSON.stringify({ planId: "monthly" })
      }),
      env
    )
  ]);
  assert.equal(concA.status, 409);
  assert.equal(concB.status, 409);
  const concBody = await concA.json();
  assert.equal(concBody.status, "PENDING");
  assert.equal(concBody.orderId, monthly1Id);
  assert.equal(concBody.order.orderId, monthly1Id);

  // Scenario 3: Move clock past 15m; Cron protects PROCESSING monthly order & expires unpaid PENDING weekly order
  gatewayVerifyMap.set(monthly1Id, { status: "processing" });
  setNow(startNow + 16 * 60_000);
  let waitP = null;
  const cron1 = await app.scheduled({ cron: "*/15 * * * *" }, env, { waitUntil: (p) => { waitP = p; } });
  if (waitP) await waitP;
  assert.equal(cron1.expiredOrders, 1);
  assert.equal(cron1.processingOrders, 1);
  assert.equal(db.store.get(`payment_orders/${weekly1Id}`).data.status, "EXPIRED");
  assert.equal(db.store.get(`payment_orders/${monthly1Id}`).data.status, "PROCESSING");

  // Scenario 10: Expired order cannot activate Premium (blocked on webhook and verify)
  const expPayload = JSON.stringify({
    event: "payment.success",
    order_id: weekly1Id,
    amount: "49.00",
    payable_amount: "49.00",
    utr: "UTR_EXPIRED_ATTEMPT"
  });
  const expSig = await computeHmacSha256Hex(utf8ToBytes(expPayload), env.FAMGATEWAY_API_KEY);
  const expHookRes = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": expSig },
      body: expPayload
    }),
    env
  );
  assert.equal(expHookRes.status, 409);
  assert.equal((await expHookRes.json()).status, "order_expired");
  const verifyExpRes = await app.fetch(
    new Request("https://worker.test/verifyFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: weekly1Id })
    }),
    env
  );
  assert.equal((await verifyExpRes.json()).message, "Payment session expired. You can try again.");
  const secEvents = [];
  for (const [k, v] of db.store.entries()) {
    if (k.startsWith("payment_security_events/")) secEvents.push(v.data.type);
  }
  assert.equal(secEvents.includes("EXPIRED_ORDER_FULFILLMENT_BLOCKED"), true);

  // Scenario 5: Delayed payment confirmation on PROCESSING monthly order
  const verifyProc = await app.fetch(
    new Request("https://worker.test/verifyFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: monthly1Id })
    }),
    env
  );
  assert.equal((await verifyProc.json()).message, "Payment confirmation is still pending.");

  gatewayVerifyMap.set(monthly1Id, { status: "success", data: { amount: "99.00", utr: "UTR_DELAYED_MONTHLY" } });
  const verifyDelayedPaid = await app.fetch(
    new Request("https://worker.test/verifyFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: monthly1Id })
    }),
    env
  );
  assert.equal(verifyDelayedPaid.status, 200);
  const delayedBody = await verifyDelayedPaid.json();
  assert.equal(delayedBody.status, "PAID");
  assert.equal(delayedBody.tier, "PREMIUM_MONTHLY");
  assert.equal(delayedBody.message, "Payment successfully verified.");

  // Scenario 4 + 7: User retries Weekly ₹49 after expiration, fails via webhook/verify, then retries immediately without waiting for Cron
  const weekly2 = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "weekly" })
    }),
    env
  );
  assert.equal(weekly2.status, 200);
  const weekly2Id = (await weekly2.json()).order.orderId;

  // Fail via payment.failed webhook
  const failPayload = JSON.stringify({ event: "payment.failed", order_id: weekly2Id, reason: "UPI_DECLINED" });
  const failSig = await computeHmacSha256Hex(utf8ToBytes(failPayload), env.FAMGATEWAY_API_KEY);
  const failHook = await app.fetch(
    new Request("https://worker.test/api/payments/famgateway/webhook", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-famgateway-signature": failSig },
      body: failPayload
    }),
    env
  );
  assert.equal(failHook.status, 200);
  const verifyFailedMsg = await app.fetch(
    new Request("https://worker.test/verifyFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: weekly2Id })
    }),
    env
  );
  assert.equal((await verifyFailedMsg.json()).message, "Payment was unsuccessful. Try again.");

  // Retry Weekly immediately after FAILED
  const weekly3 = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "weekly" })
    }),
    env
  );
  assert.equal(weekly3.status, 200);
  const weekly3Id = (await weekly3.json()).order.orderId;

  // On-demand pre-lock reconciliation recovers expired order even BEFORE Cron runs!
  setNow(startNow + 32 * 60_000);
  const weekly4PreLockHeal = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "weekly" })
    }),
    env
  );
  assert.equal(weekly4PreLockHeal.status, 200);
  assert.equal(db.store.get(`payment_orders/${weekly3Id}`).data.status, "EXPIRED");

  // Scenario 8: App restart / checkMySubscription reflects active PREMIUM_MONTHLY and full payment history
  const restartRes = await app.fetch(
    new Request("https://worker.test/checkMySubscription", {
      method: "GET",
      headers: { Authorization: "Bearer token-user-1" }
    }),
    env
  );
  assert.equal(restartRes.status, 200);
  const restartBody = await restartRes.json();
  assert.equal(restartBody.premiumActive, true);
  assert.equal(restartBody.subscriptionTier, "PREMIUM_MONTHLY");
  assert.equal(restartBody.planId, "monthly");
  assert.ok(restartBody.expiresAtMs > startNow + 32 * 60_000);
  assert.equal(db.store.get(`payment_orders/${trialOrderId}`).data.status, "PAID");
  assert.equal(db.store.get(`payment_orders/${monthly1Id}`).data.status, "PAID");
  assert.equal(db.store.get(`payment_orders/${weekly1Id}`).data.status, "EXPIRED");
  assert.equal(db.store.get(`payment_orders/${weekly2Id}`).data.status, "FAILED");
});

test("Concurrent Promise.all createFamOrder allows exactly one active order per (uid, planId)", async () => {
  const startNow = Date.UTC(2026, 11, 24, 14, 0, 0);
  let seq = 0;
  const { app, env, db } = makeSuite({
    nowMs: startNow,
    initial: {
      "users/user1": { username: "Ishan", premiumActive: false, subscriptionTier: "NONE" },
      "plans/weekly": {
        planId: "weekly", name: "Weekly Premium", tier: "PREMIUM_WEEKLY",
        priceInr: 49, durationDays: 7, fairUseDailyAiLimit: 200, published: true, active: true
      }
    },
    famFetch: async (url) => {
      if (String(url).includes("create-order")) {
        seq += 1;
        return new Response(JSON.stringify({
          status: "success",
          data: {
            order_id: `fg_conc_${seq}`,
            payable_amount: 49.02,
            qr_url: "https://famgateway.in/qr/conc",
            checkout_url: "https://famgateway.in/pay/conc",
            upi_id: "merchant@upi",
            upi_intent: "upi://pay?pa=merchant@upi&am=49.02"
          }
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response(JSON.stringify({ status: "pending" }), { status: 200 });
    }
  });

  const [r1, r2, r3] = await Promise.all([
    app.fetch(
      new Request("https://worker.test/createFamOrder", {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
        body: JSON.stringify({ planId: "weekly" })
      }),
      env
    ),
    app.fetch(
      new Request("https://worker.test/createFamOrder", {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
        body: JSON.stringify({ planId: "weekly" })
      }),
      env
    ),
    app.fetch(
      new Request("https://worker.test/createFamOrder", {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
        body: JSON.stringify({ planId: "weekly" })
      }),
      env
    )
  ]);

  const statuses = [r1.status, r2.status, r3.status].sort();
  assert.deepEqual(statuses, [200, 409, 409]);
  const storedOrders = [];
  for (const [k] of db.store.entries()) {
    if (k.startsWith("payment_orders/")) storedOrders.push(k);
  }
  assert.equal(storedOrders.length, 1);
});

test("FamGateway verify-order envelope {status:'success', data:{status:'pending'|...}} expires unpaid ₹49 order and releases legacy lock", async () => {
  const startNow = Date.UTC(2026, 11, 24, 15, 0, 0);
  let seq = 0;
  const gatewayResponses = new Map([
    ["fg_legacy_missing_exp", { status: "success", data: { order_id: "fg_legacy_missing_exp", status: "pending" } }],
    ["fg_wrapper_empty", { status: "success", data: {} }]
  ]);

  const { app, env, db, setNow } = makeSuite({
    nowMs: startNow,
    orderExpiryMinutes: "15",
    initial: {
      "users/user1": { username: "Ishan", premiumActive: true, subscriptionTier: "TRIAL_1DAY" },
      "user_subscriptions/user1": {
        userId: "user1",
        planId: "trial_1day",
        tier: "TRIAL_1DAY",
        status: "active",
        startDate: FirestoreTimestamp.fromMillis(startNow - 3600_000),
        endDate: FirestoreTimestamp.fromMillis(startNow + 23 * 3600_000),
        trialUsed: true
      },
      "plans/weekly": {
        planId: "weekly", name: "Weekly Premium", tier: "PREMIUM_WEEKLY",
        priceInr: 49, durationDays: 7, fairUseDailyAiLimit: 200, published: true, active: true
      },
      "plans/monthly": {
        planId: "monthly", name: "Monthly Premium", tier: "PREMIUM_MONTHLY",
        priceInr: 99, durationDays: 30, fairUseDailyAiLimit: 250, published: true, active: true
      },
      // Legacy unpaid ₹49 order with missing expiresAt/createdAt and active lock
      "payment_orders/fg_legacy_missing_exp": {
        orderId: "fg_legacy_missing_exp",
        uid: "user1",
        planId: "weekly",
        planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY",
        amountInr: 49,
        payableAmountInr: 49.02,
        durationDays: 7,
        status: "PENDING"
      },
      "pending_plan_locks/user1_weekly": {
        uid: "user1",
        planId: "weekly",
        orderId: "fg_legacy_missing_exp",
        nonce: "legacy_n1",
        status: "PENDING",
        expiresAtMs: startNow + 600_000,
        expiresAt: FirestoreTimestamp.fromMillis(startNow + 600_000)
      }
    },
    famFetch: async (url) => {
      const s = String(url);
      if (s.includes("verify-order.php")) {
        const oid = new URL(s).searchParams.get("order_id");
        const payload = gatewayResponses.get(oid) || { status: "success", data: { status: "pending" } };
        return new Response(JSON.stringify(payload), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      if (s.includes("create-order")) {
        seq += 1;
        const oid = `fg_retry_${seq}`;
        gatewayResponses.set(oid, { status: "success", data: { order_id: oid, status: "pending" } });
        return new Response(JSON.stringify({
          status: "success",
          data: {
            order_id: oid,
            payable_amount: 49.01,
            qr_url: `https://famgateway.in/qr/${oid}`,
            checkout_url: `https://famgateway.in/pay/${oid}`,
            upi_id: "merchant@upi",
            upi_intent: `upi://pay?pa=merchant@upi&am=49.01`
          }
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response("not found", { status: 404 });
    }
  });

  // 1. Existing legacy unpaid ₹49 order (with {status:"success", data:{status:"pending"}} from gateway)
  //    is reconciled, expired (MISSING_EXPIRY_UNPAID), lock released, and a NEW Weekly order succeeds!
  const retryWeekly = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "weekly" })
    }),
    env
  );
  assert.equal(retryWeekly.status, 200);
  const retryWeeklyBody = await retryWeekly.json();
  const secondOrderId = retryWeeklyBody.order.orderId;
  assert.equal(db.store.get("payment_orders/fg_legacy_missing_exp").data.status, "EXPIRED");
  assert.equal(db.store.get("payment_orders/fg_legacy_missing_exp").data.expiryReason, "MISSING_EXPIRY_UNPAID");

  // 2. VerifyFamOrder on active order when FamGateway wraps pending in {status:"success", data:{status:"pending"}}
  //    must return PENDING (NOT PAID / amount_mismatch) and keep existing ₹1 Trial intact
  const verifyPendingWrapped = await app.fetch(
    new Request("https://worker.test/verifyFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: secondOrderId })
    }),
    env
  );
  assert.equal(verifyPendingWrapped.status, 200);
  assert.equal((await verifyPendingWrapped.json()).status, "PENDING");
  assert.equal(db.store.get(`payment_orders/${secondOrderId}`).data.status, "PENDING");
  assert.equal(db.store.get("users/user1").data.subscriptionTier, "TRIAL_1DAY");

  // 3. Past 15m expiry, Cron with {status:"success", data:{status:"pending"}} marks order EXPIRED and deletes lock
  setNow(startNow + 16 * 60_000);
  let waitP = null;
  const cronRes = await app.scheduled({ cron: "*/15 * * * *" }, env, { waitUntil: (p) => { waitP = p; } });
  if (waitP) await waitP;
  assert.equal(cronRes.expiredOrders, 1);
  assert.equal(db.store.get(`payment_orders/${secondOrderId}`).data.status, "EXPIRED");
  assert.equal(db.store.has("pending_plan_locks/user1_weekly"), false);
});

test("FamGateway HTTP 408 expired response expires stuck PENDING orders and unblocks checkout; 401/500/non-2xx success stay safe", async () => {
  const startNow = Date.UTC(2026, 11, 26, 8, 55, 0);
  let seq = 0;
  const responses = new Map([
    ["fg_2XD89HY5", { status: 408, body: { status: "expired", message: "Order expired" } }],
    ["fg_IJFAB3CH", { status: 408, body: { status: "expired", message: "Order expired" } }],
    ["fg_CRON_408", { status: 408, body: { status: "expired", message: "Order expired" } }],
    ["fg_400_FAILED", { status: 400, body: { status: "failed", message: "Payment declined" } }],
    ["fg_400_ERROR", { status: 400, body: { status: "error", message: "Malformed request" } }],
    ["fg_401_UNAUTH", { status: 401, body: { status: "unauthorized", message: "Missing api_key" } }],
    ["fg_500_ERR", { status: 500, body: { status: "expired", message: "Internal error" } }],
    ["fg_408_FAKE_PAID", { status: 408, body: { status: "success", data: { status: "success", amount: "49.00", utr: "UTR_FAKE_408" } } }]
  ]);
  const seenHeaders = [];

  const { app, env, db } = makeSuite({
    nowMs: startNow,
    orderExpiryMinutes: "15",
    initial: {
      "users/user1": { username: "Ishan", premiumActive: false, subscriptionTier: "NONE" },
      "plans/weekly": {
        planId: "weekly", name: "Weekly Premium", tier: "PREMIUM_WEEKLY",
        priceInr: 49, durationDays: 7, fairUseDailyAiLimit: 200, published: true, active: true
      },
      "plans/monthly": {
        planId: "monthly", name: "Monthly Premium", tier: "PREMIUM_MONTHLY",
        priceInr: 99, durationDays: 30, fairUseDailyAiLimit: 250, published: true, active: true
      },
      "payment_orders/fg_2XD89HY5": {
        orderId: "fg_2XD89HY5", uid: "user1", planId: "monthly", planName: "Monthly Premium",
        tier: "PREMIUM_MONTHLY", amountInr: 99, payableAmountInr: 99, durationDays: 30,
        status: "PENDING", expiresAtMs: startNow - 60_000,
        expiresAt: FirestoreTimestamp.fromMillis(startNow - 60_000)
      },
      "pending_plan_locks/user1_monthly": {
        uid: "user1", planId: "monthly", orderId: "fg_2XD89HY5", nonce: "n_m",
        status: "PENDING", expiresAtMs: startNow - 60_000,
        expiresAt: FirestoreTimestamp.fromMillis(startNow - 60_000)
      },
      "payment_orders/fg_IJFAB3CH": {
        orderId: "fg_IJFAB3CH", uid: "user1", planId: "weekly", planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
        status: "PENDING", expiresAtMs: startNow + 600_000,
        expiresAt: FirestoreTimestamp.fromMillis(startNow + 600_000)
      },
      "pending_plan_locks/user1_weekly": {
        uid: "user1", planId: "weekly", orderId: "fg_IJFAB3CH", nonce: "n_w",
        status: "PENDING", expiresAtMs: startNow + 600_000,
        expiresAt: FirestoreTimestamp.fromMillis(startNow + 600_000)
      },
      "payment_orders/fg_CRON_408": {
        orderId: "fg_CRON_408", uid: "user1", planId: "weekly", planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
        status: "PENDING", expiresAtMs: startNow - 60_000,
        expiresAt: FirestoreTimestamp.fromMillis(startNow - 60_000)
      },
      "payment_orders/fg_400_FAILED": {
        orderId: "fg_400_FAILED", uid: "user1", planId: "weekly", planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
        status: "PENDING", expiresAtMs: startNow + 600_000
      },
      "payment_orders/fg_400_ERROR": {
        orderId: "fg_400_ERROR", uid: "user1", planId: "weekly", planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
        status: "PENDING", expiresAtMs: startNow + 600_000
      },
      "payment_orders/fg_401_UNAUTH": {
        orderId: "fg_401_UNAUTH", uid: "user1", planId: "weekly", planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
        status: "PENDING", expiresAtMs: startNow + 600_000
      },
      "payment_orders/fg_500_ERR": {
        orderId: "fg_500_ERR", uid: "user1", planId: "weekly", planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
        status: "PENDING", expiresAtMs: startNow + 600_000
      },
      "payment_orders/fg_408_FAKE_PAID": {
        orderId: "fg_408_FAKE_PAID", uid: "user1", planId: "weekly", planName: "Weekly Premium",
        tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
        status: "PENDING", expiresAtMs: startNow + 600_000
      }
    },
    famFetch: async (url, opts) => {
      const s = String(url);
      if (s.includes("verify-order.php")) {
        seenHeaders.push(opts?.headers || {});
        const oid = new URL(s).searchParams.get("order_id");
        const mock = responses.get(oid) || { status: 200, body: { status: "pending" } };
        return new Response(JSON.stringify(mock.body), {
          status: mock.status,
          headers: { "Content-Type": "application/json" }
        });
      }
      if (s.includes("create-order")) {
        seq += 1;
        const oid = `fg_new_${seq}`;
        return new Response(JSON.stringify({
          status: "success",
          data: {
            order_id: oid,
            payable_amount: 99,
            qr_url: `https://famgateway.in/qr/${oid}`,
            checkout_url: `https://famgateway.in/pay/${oid}`,
            upi_id: "merchant@upi",
            upi_intent: `upi://pay?pa=merchant@upi&am=99`
          }
        }), { status: 200, headers: { "Content-Type": "application/json" } });
      }
      return new Response("not found", { status: 404 });
    }
  });

  // 1. createFamOrder for Monthly self-heals fg_2XD89HY5 on HTTP 408 {"status":"expired"} instead of throwing 503
  const createMonthlyRes = await app.fetch(
    new Request("https://worker.test/createFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ planId: "monthly" })
    }),
    env
  );
  assert.equal(createMonthlyRes.status, 200);
  assert.equal(db.store.get("payment_orders/fg_2XD89HY5").data.status, "EXPIRED");
  assert.equal(db.store.get("payment_orders/fg_2XD89HY5").data.expiryReason, "GATEWAY_EXPIRED");
  assert.equal(seenHeaders[0]["Cache-Control"], "no-cache");

  // 2. verifyFamOrder on fg_IJFAB3CH (HTTP 408 expired) marks EXPIRED and deletes lock
  const verifyWeeklyRes = await app.fetch(
    new Request("https://worker.test/verifyFamOrder", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
      body: JSON.stringify({ orderId: "fg_IJFAB3CH" })
    }),
    env
  );
  assert.equal(verifyWeeklyRes.status, 200);
  assert.equal((await verifyWeeklyRes.json()).status, "EXPIRED");
  assert.equal(db.store.get("payment_orders/fg_IJFAB3CH").data.status, "EXPIRED");
  assert.equal(db.store.has("pending_plan_locks/user1_weekly"), false);

  // 3. Cron expires overdue fg_CRON_408 cleanly
  let waitP = null;
  const cronStats = await app.scheduled({ cron: "*/15 * * * *" }, env, { waitUntil: (p) => { waitP = p; } });
  if (waitP) await waitP;
  assert.equal(cronStats.expiredOrders, 1);
  assert.equal(db.store.get("payment_orders/fg_CRON_408").data.status, "EXPIRED");

  // 4. HTTP 400 {"status":"failed"} -> FAILED; HTTP 400 {"status":"error"}, 401, 500 -> stay PENDING
  for (const [oid, expectedStatus] of [
    ["fg_400_FAILED", "FAILED"],
    ["fg_400_ERROR", "PENDING"],
    ["fg_401_UNAUTH", "PENDING"],
    ["fg_500_ERR", "PENDING"],
    ["fg_408_FAKE_PAID", "PENDING"]
  ]) {
    const r = await app.fetch(
      new Request("https://worker.test/verifyFamOrder", {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: "Bearer token-user-1" },
        body: JSON.stringify({ orderId: oid })
      }),
      env
    );
    assert.equal(r.status, 200);
    assert.equal((await r.json()).status, expectedStatus, `unexpected status for ${oid}`);
    assert.equal(db.store.get(`payment_orders/${oid}`).data.status, expectedStatus, `db mismatch for ${oid}`);
  }
  // Never activate premium from non-2xx response
  assert.equal(db.store.get("users/user1").data.premiumActive, false);
});




