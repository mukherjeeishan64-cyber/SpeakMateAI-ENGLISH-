import test from "node:test";
import assert from "node:assert/strict";
import { createAiProxyService, utcDateKey } from "./aiService.js";
import { DAY_MS } from "./core.js";

const TEST_GEMINI_KEY = "unit_test_gemini_key_never_real";
const ADMIN_EMAIL = "ishanmukherjee60@gmail.com";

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

  // Serialize transactions like Firestore optimistic concurrency so concurrent bursts are atomic.
  let txChain = Promise.resolve();
  return {
    _store: store,
    collection: (col) => ({ doc: (id) => makeDocRef(col, id) }),
    runTransaction(fn) {
      const next = txChain.then(() => {
        const tx = {
          get: (ref) => ref.get(),
          set: (ref, data, opts) => ref.set(data, opts),
          update: (ref, data) => ref.update(data),
          delete: (ref) => ref.delete()
        };
        return fn(tx);
      });
      txChain = next.catch(() => {});
      return next;
    }
  };
}

function makeRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    set(k, v) { this.headers[k] = v; return this; },
    status(c) { this.statusCode = c; return this; },
    json(p) { this.body = p; return this; },
    send(b) { this.body = b; return this; }
  };
}

function setupAiHarness({ initialNowMs = Date.parse("2026-12-22T12:00:00Z"), fetchImpl = null, geminiKey = TEST_GEMINI_KEY, adminLimit = null } = {}) {
  let currentNow = initialNowMs;
  const db = createFakeFirestore();
  const capturedCalls = [];
  const tokens = {
    unsub_token: { uid: "unsub", email: "unsub@example.com", email_verified: true },
    free_token: { uid: "legacy_free", email: "free@example.com", email_verified: true },
    noexp_token: { uid: "no_exp", email: "noexp@example.com", email_verified: true },
    expired_token: { uid: "expired_u", email: "exp@example.com", email_verified: true },
    trial_token: { uid: "trial_u", email: "trial@example.com", email_verified: true },
    paid_token: { uid: "paid_u", email: "paid@example.com", email_verified: true },
    fake_admin_token: { uid: "fake_admin", email: "fake@example.com", email_verified: true },
    unverified_primary_token: { uid: "unver_admin", email: ADMIN_EMAIL, email_verified: false },
    super_admin_token: { uid: "super_admin", email: ADMIN_EMAIL, email_verified: true },
    staff_admin_token: { uid: "staff_admin", email: "staff@example.com", email_verified: true }
  };
  const auth = {
    async verifyIdToken(t) {
      if (!tokens[t]) throw new Error("Invalid token");
      return tokens[t];
    }
  };
  const defaultFetch = async (url, opts = {}) => {
    capturedCalls.push({ url, opts });
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        candidates: [
          {
            content: {
              parts: [
                {
                  text: JSON.stringify({
                    conversationalReply: "Hello! Great to practice with you.",
                    hasMistake: false,
                    suggestedReplies: ["Tell me more", "Ask another", "Practice Bengali"]
                  })
                }
              ]
            }
          }
        ]
      })
    };
  };

  const service = createAiProxyService({
    db,
    auth,
    serverTimestamp: () => new FakeTimestamp(currentNow),
    isTimestamp: (v) => v instanceof FakeTimestamp,
    fetchFn: fetchImpl || defaultFetch,
    getGeminiApiKey: () => geminiKey,
    getAdminDailyAiLimit: () => adminLimit,
    getAllowedOrigins: () => new Set(["https://gen-lang-client-0077075850.web.app"]),
    primaryAdminEmail: ADMIN_EMAIL,
    nowMs: () => currentNow,
    logWarn: () => {},
    logError: () => {}
  });

  return { db, service, capturedCalls, setNow: (ms) => { currentNow = ms; }, getNow: () => currentNow };
}

test("all AI proxy endpoints reject missing or invalid bearer tokens with 401", async () => {
  const { service } = setupAiHarness();
  for (const fn of [
    service.handleGetAiUsage,
    service.handleAiTutor,
    service.handleAiVoiceCall,
    service.handleAiAnimatedTutor,
    service.handleAiFluencyXRay,
    service.handleAiLessonGenerator,
    service.handleAiTeacher,
    service.handleAiTranslate,
    service.handleAiTts
  ]) {
    const res1 = makeRes();
    await fn({ method: "POST", headers: {}, body: {} }, res1);
    assert.equal(res1.statusCode, 401);

    const res2 = makeRes();
    await fn({ method: "POST", headers: { authorization: "Bearer bogus" }, body: {} }, res2);
    assert.equal(res2.statusCode, 401);
  }
});

test("blocks unsubscribed, legacy FREE, missing expiry, expired, and spoofed role users with 403", async () => {
  const { db, service, getNow } = setupAiHarness();

  await db.collection("subscriptions").doc("legacy_free").set({
    tier: "FREE", active: true, expiresAt: new FakeTimestamp(getNow() + DAY_MS)
  });
  await db.collection("subscriptions").doc("no_exp").set({
    tier: "PREMIUM_MONTHLY", active: true, expiresAt: null
  });
  await db.collection("subscriptions").doc("expired_u").set({
    tier: "PREMIUM_WEEKLY", active: true, expiresAt: new FakeTimestamp(getNow() - 1000)
  });
  // Client-editable profile role MUST NOT grant admin access
  await db.collection("users").doc("fake_admin").set({
    userId: "fake_admin", role: "ADMIN", premiumActive: false, subscriptionTier: "NONE"
  });

  for (const token of ["unsub_token", "free_token", "noexp_token", "expired_token", "fake_admin_token", "unverified_primary_token"]) {
    const res = makeRes();
    await service.handleAiTutor(
      { method: "POST", headers: { authorization: `Bearer ${token}` }, body: { userMessage: "Hi" } },
      res
    );
    assert.equal(res.statusCode, 403, `Expected 403 for ${token}`);
  }
});

test("active trial and paid subscribers succeed, Gemini key stays in header, and never leaks", async () => {
  const { db, service, capturedCalls, getNow } = setupAiHarness();
  await db.collection("subscriptions").doc("trial_u").set({
    tier: "TRIAL_1DAY", planId: "trial_1day", active: true, fairUseDailyAiLimit: 100, expiresAt: new FakeTimestamp(getNow() + DAY_MS)
  });
  await db.collection("subscriptions").doc("paid_u").set({
    tier: "PREMIUM_MONTHLY", planId: "monthly", active: true, fairUseDailyAiLimit: 250, expiresAt: new FakeTimestamp(getNow() + 30 * DAY_MS)
  });

  for (const [token, expectedLimit] of [["trial_token", 100], ["paid_token", 250]]) {
    const res = makeRes();
    await service.handleAiTutor(
      { method: "POST", headers: { authorization: `Bearer ${token}` }, body: { userMessage: "Hello tutor" } },
      res
    );
    assert.equal(res.statusCode, 200);
    assert.equal(res.body.ok, true);
    assert.equal(res.body.usage.limit, expectedLimit);
    assert.equal(res.body.usage.used, 1);
    assert.equal(JSON.stringify(res.body).includes(TEST_GEMINI_KEY), false);
    assert.equal(JSON.stringify(res.body).includes(token), false);
  }

  assert.equal(capturedCalls.length, 2);
  for (const call of capturedCalls) {
    assert.equal(String(call.url).includes(TEST_GEMINI_KEY), false, "API key must never appear in URL");
    assert.equal(String(call.url).includes("key="), false);
    assert.equal(call.opts.headers["x-goog-api-key"], TEST_GEMINI_KEY);
  }
});

test("verified super admin and admins/{uid} staff retain access without paid plans and honor optional ADMIN_DAILY_AI_LIMIT", async () => {
  const { db, service } = setupAiHarness({ adminLimit: 15 });
  await db.collection("admins").doc("staff_admin").set({ userId: "staff_admin", role: "STAFF" });

  for (const token of ["super_admin_token", "staff_admin_token"]) {
    const usageRes = makeRes();
    await service.handleGetAiUsage(
      { method: "GET", headers: { authorization: `Bearer ${token}` } },
      usageRes
    );
    assert.equal(usageRes.statusCode, 200);
    assert.equal(usageRes.body.usage.isAdmin, true);
    assert.equal(usageRes.body.usage.limit, 15);

    const tutorRes = makeRes();
    await service.handleAiTutor(
      { method: "POST", headers: { authorization: `Bearer ${token}` }, body: { userMessage: "Admin check" } },
      tutorRes
    );
    assert.equal(tutorRes.statusCode, 200);
    assert.equal(tutorRes.body.usage.used, 1);
  }
});

test("enforces atomic UTC daily quota, prevents concurrent over-limit bursts, refunds on upstream errors, and resets at 00:00 UTC", async () => {
  let failUpstream = false;
  const fetchMock = async () => {
    if (failUpstream) {
      return { ok: false, status: 503, text: async () => "upstream error" };
    }
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        candidates: [{ content: { parts: [{ text: JSON.stringify({ conversationalReply: "Hi!", hasMistake: false }) }] } }]
      })
    };
  };

  const day1 = Date.parse("2026-12-22T23:55:00Z");
  const { db, service, setNow } = setupAiHarness({ initialNowMs: day1, fetchImpl: fetchMock });
  await db.collection("subscriptions").doc("paid_u").set({
    tier: "PREMIUM_WEEKLY",
    planId: "weekly",
    active: true,
    fairUseDailyAiLimit: 10, // minimum allowed override in aiService
    expiresAt: new FakeTimestamp(day1 + 7 * DAY_MS)
  });

  // Pre-fill 9/10 for UTC day 1
  const date1 = utcDateKey(day1);
  await db.collection("ai_daily_usage").doc(`paid_u_${date1}`).set({ uid: "paid_u", dateUtc: date1, count: 9 });

  // Concurrent burst of 3 requests when only 1 slot remains -> exactly 1 succeeds, 2 get 429
  const responses = await Promise.all(
    [1, 2, 3].map(async () => {
      const r = makeRes();
      await service.handleAiTutor(
        { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "Burst" } },
        r
      );
      return r;
    })
  );
  const statuses = responses.map((r) => r.statusCode).sort();
  assert.deepEqual(statuses, [200, 429, 429]);

  // Roll over to next UTC day (00:01 UTC) -> automatically resets to 0
  const day2 = Date.parse("2026-12-23T00:01:00Z");
  setNow(day2);
  failUpstream = true;
  const failRes = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "Should refund" } },
    failRes
  );
  assert.equal(failRes.statusCode, 503);
  const date2 = utcDateKey(day2);
  assert.equal((await db.collection("ai_daily_usage").doc(`paid_u_${date2}`).get()).data().count, 0);

  // Subsequent valid request succeeds with used=1
  failUpstream = false;
  const okDay2 = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "Next day!" } },
    okDay2
  );
  assert.equal(okDay2.statusCode, 200);
  assert.equal(okDay2.body.usage.dateUtc, date2);
  assert.equal(okDay2.body.usage.used, 1);
  assert.equal(okDay2.body.usage.remaining, 9);
});

test("validates input and returns 400 without consuming quota or calling Gemini", async () => {
  const { db, service, capturedCalls, getNow } = setupAiHarness();
  await db.collection("subscriptions").doc("paid_u").set({
    tier: "PREMIUM_MONTHLY", active: true, fairUseDailyAiLimit: 250, expiresAt: new FakeTimestamp(getNow() + DAY_MS)
  });

  const res = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "   " } },
    res
  );
  assert.equal(res.statusCode, 400);
  assert.equal(capturedCalls.length, 0);
  assert.equal((await db.collection("ai_daily_usage").doc(`paid_u_${utcDateKey(getNow())}`).get()).exists, false);
});
