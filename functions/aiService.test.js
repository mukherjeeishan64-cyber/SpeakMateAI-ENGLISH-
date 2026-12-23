import test from "node:test";
import assert from "node:assert/strict";
import { createAiProxyService, ENDPOINT_MODEL_POLICY, utcDateKey } from "./aiService.js";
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
    collection: (col) => ({
      doc: (id) => makeDocRef(col, id),
      async get() {
        const docs = [];
        for (const [k, val] of store.entries()) {
          if (!k.startsWith(`${col}/`)) continue;
          const id = k.slice(col.length + 1);
          docs.push({ id, exists: true, data: () => clone(val) });
        }
        return { empty: docs.length === 0, size: docs.length, docs };
      }
    }),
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

function setupAiHarness({
  initialNowMs = Date.parse("2026-12-22T12:00:00Z"),
  fetchImpl = null,
  geminiKey = TEST_GEMINI_KEY,
  adminLimit = null,
  beforeUpstreamDispatch = null,
  allowLocalhostCors = false
} = {}) {
  let currentNow = initialNowMs;
  const db = createFakeFirestore();
  const capturedCalls = [];
  const verifyChecks = [];
  const warnLogs = [];
  const tokens = {
    unsub_token: { uid: "unsub", email: "unsub@example.com", email_verified: true },
    free_token: { uid: "legacy_free", email: "free@example.com", email_verified: true },
    noexp_token: { uid: "no_exp", email: "noexp@example.com", email_verified: true },
    expired_token: { uid: "expired_u", email: "exp@example.com", email_verified: true },
    bad_quota_token: { uid: "bad_quota_u", email: "badq@example.com", email_verified: true },
    trial_token: { uid: "trial_u", email: "trial@example.com", email_verified: true },
    paid_token: { uid: "paid_u", email: "paid@example.com", email_verified: true },
    fake_admin_token: { uid: "fake_admin", email: "fake@example.com", email_verified: true },
    unverified_primary_token: { uid: "unver_admin", email: ADMIN_EMAIL, email_verified: false },
    super_admin_token: { uid: "super_admin", email: "IshanMukherjee60@gmail.com", email_verified: true },
    staff_no_ai_token: { uid: "staff_no_ai", email: "staff1@example.com", email_verified: true },
    staff_ai_token: { uid: "staff_ai", email: "staff2@example.com", email_verified: true },
    revoked_token: { __error: { code: "auth/id-token-revoked", message: "revoked" } }
  };
  const auth = {
    async verifyIdToken(t, checkRevoked) {
      verifyChecks.push({ token: t, checkRevoked });
      const entry = tokens[t];
      if (!entry) throw new Error("Invalid token");
      if (entry.__error) {
        const e = new Error(entry.__error.message);
        e.code = entry.__error.code;
        throw e;
      }
      return entry;
    }
  };
  const defaultFetch = async (url, opts = {}) => {
    capturedCalls.push({ url: String(url), opts });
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
    allowLocalhostCors: () => allowLocalhostCors,
    primaryAdminEmail: ADMIN_EMAIL,
    beforeUpstreamDispatch,
    nowMs: () => currentNow,
    logWarn: (msg, meta) => warnLogs.push({ msg, meta }),
    logError: () => {}
  });

  return {
    db,
    service,
    capturedCalls,
    verifyChecks,
    warnLogs,
    setNow: (ms) => { currentNow = ms; },
    getNow: () => currentNow
  };
}

test("all AI proxy endpoints reject missing, invalid, and revoked bearer tokens with 401 and enforce checkRevoked=true", async () => {
  const { service, verifyChecks } = setupAiHarness();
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

  const revokedRes = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer revoked_token" }, body: { userMessage: "Hi" } },
    revokedRes
  );
  assert.equal(revokedRes.statusCode, 401);
  assert.match(revokedRes.body.error, /no longer active/i);
  assert.equal(verifyChecks.every((c) => c.checkRevoked === true), true);
});

test("blocks unsubscribed, legacy FREE, missing expiry, expired, spoofed role, and unverified primary admin with 403", async () => {
  const { db, service, getNow } = setupAiHarness();

  await db.collection("subscriptions").doc("legacy_free").set({
    tier: "FREE", active: true, fairUseDailyAiLimit: 100, expiresAt: new FakeTimestamp(getNow() + DAY_MS)
  });
  await db.collection("subscriptions").doc("no_exp").set({
    tier: "PREMIUM_MONTHLY", active: true, fairUseDailyAiLimit: 250, expiresAt: null
  });
  await db.collection("subscriptions").doc("expired_u").set({
    tier: "PREMIUM_WEEKLY", active: true, fairUseDailyAiLimit: 200, expiresAt: new FakeTimestamp(getNow() - 1000)
  });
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

test("fails closed with 503 when active subscription has missing or invalid fairUseDailyAiLimit", async () => {
  const { db, service, capturedCalls, getNow } = setupAiHarness();
  for (const badLimit of [undefined, null, 0, -5, 5, 5000, "200"]) {
    await db.collection("subscriptions").doc("bad_quota_u").set({
      tier: "PREMIUM_MONTHLY",
      planId: "monthly",
      active: true,
      fairUseDailyAiLimit: badLimit,
      expiresAt: new FakeTimestamp(getNow() + DAY_MS)
    });
    const res = makeRes();
    await service.handleAiTutor(
      { method: "POST", headers: { authorization: "Bearer bad_quota_token" }, body: { userMessage: "Hi" } },
      res
    );
    assert.equal(res.statusCode, 503, `Expected 503 for invalid fairUseDailyAiLimit=${String(badLimit)}`);
  }
  assert.equal(capturedCalls.length, 0);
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
    assert.equal(typeof res.body.requestId, "string");
    assert.equal(res.body.usage.limit, expectedLimit);
    assert.equal(res.body.usage.used, 1);
    assert.equal(JSON.stringify(res.body).includes(TEST_GEMINI_KEY), false);
    assert.equal(JSON.stringify(res.body).includes(token), false);
  }

  assert.equal(capturedCalls.length, 2);
  for (const call of capturedCalls) {
    assert.equal(call.url.includes(TEST_GEMINI_KEY), false, "API key must never appear in URL");
    assert.equal(call.url.includes("key="), false);
    assert.equal(call.opts.headers["x-goog-api-key"], TEST_GEMINI_KEY);
  }
});

test("separates Primary Admin and aiAccessAuthorized Staff from ordinary Staff without active subscription", async () => {
  const { db, service } = setupAiHarness({ adminLimit: 15 });
  await db.collection("admins").doc("staff_no_ai").set({ userId: "staff_no_ai", role: "STAFF" });
  await db.collection("admins").doc("staff_ai").set({ userId: "staff_ai", role: "STAFF", aiAccessAuthorized: true });

  // Ordinary Staff without subscription or aiAccessAuthorized -> 403
  const staffUsage = makeRes();
  await service.handleGetAiUsage({ method: "GET", headers: { authorization: "Bearer staff_no_ai_token" } }, staffUsage);
  assert.equal(staffUsage.statusCode, 403);
  const staffTutor = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer staff_no_ai_token" }, body: { userMessage: "Hello" } },
    staffTutor
  );
  assert.equal(staffTutor.statusCode, 403);

  // Primary Admin (case-insensitive email) and explicitly authorized Staff -> 200
  for (const token of ["super_admin_token", "staff_ai_token"]) {
    const usageRes = makeRes();
    await service.handleGetAiUsage({ method: "GET", headers: { authorization: `Bearer ${token}` } }, usageRes);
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

test("ignores client fastMode flag and enforces server-side ENDPOINT_MODEL_POLICY", async () => {
  const usedUrls = [];
  const fetchMock = async (url) => {
    const urlStr = String(url);
    usedUrls.push(urlStr);
    if (urlStr.includes("tts")) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          candidates: [{ content: { parts: [{ inlineData: { data: "AAAA", mimeType: "audio/L16" } }] } }]
        })
      };
    }
    if (urlStr.includes("hydrogen")) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          candidates: [{
            content: {
              parts: [{
                text: JSON.stringify({
                  overallScore: 80,
                  fluencyScore: 78,
                  grammarScore: 82,
                  vocabularyScore: 79,
                  confidenceScore: 81,
                  title: "Travel Lesson",
                  introduction: "Welcome",
                  grammarSummary: "Past tense",
                  speakingTask: "Talk about a trip"
                })
              }]
            }
          }]
        })
      };
    }
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        candidates: [{ content: { parts: [{ text: JSON.stringify({ conversationalReply: "Hi!", hasMistake: false }) }] } }]
      })
    };
  };

  const { db, service, getNow } = setupAiHarness({ fetchImpl: fetchMock });
  await db.collection("subscriptions").doc("paid_u").set({
    tier: "PREMIUM_YEARLY", planId: "yearly", active: true, fairUseDailyAiLimit: 300, expiresAt: new FakeTimestamp(getNow() + DAY_MS)
  });

  // Client tries to force deep model via fastMode: false on /ai/tutor -> server still uses fast
  const rTutor = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "Hi", fastMode: false, model: "gemini-4-hydrogen" } },
    rTutor
  );
  assert.equal(rTutor.statusCode, 200);
  assert.equal(usedUrls[0].includes("flash-lite"), true);

  // /ai/fluency-xray uses deep model even if client sends fastMode: true
  const rXray = makeRes();
  await service.handleAiFluencyXRay(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { topic: "Work", transcript: "I enjoy my job very much every day.", durationSeconds: 20, fastMode: true } },
    rXray
  );
  assert.equal(rXray.statusCode, 200);
  assert.equal(usedUrls[1].includes("hydrogen"), true);

  // /ai/lesson-generator uses deep model
  const rLesson = makeRes();
  await service.handleAiLessonGenerator(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { goal: "Travel", topic: "Airport", fastMode: true } },
    rLesson
  );
  assert.equal(rLesson.statusCode, 200);
  assert.equal(usedUrls[2].includes("hydrogen"), true);

  // /ai/tts uses tts model
  const rTts = makeRes();
  await service.handleAiTts(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { text: "Hello learner", voiceName: "Kore" } },
    rTts
  );
  assert.equal(rTts.statusCode, 200);
  assert.equal(usedUrls[3].includes("tts"), true);

  assert.equal(ENDPOINT_MODEL_POLICY["/ai/tutor"].primaryTier, "fast");
  assert.equal(ENDPOINT_MODEL_POLICY["/ai/fluency-xray"].primaryTier, "deep");
  assert.equal(ENDPOINT_MODEL_POLICY["/ai/lesson-generator"].primaryTier, "deep");
  assert.equal(ENDPOINT_MODEL_POLICY["/ai/tts"].primaryTier, "tts");
});

test("enforces atomic UTC daily quota, retains quota on uncertain post-dispatch failures, logs safe diagnostics, and resets at 00:00 UTC", async () => {
  let mode = "ok";
  const fetchMock = async () => {
    if (mode === "http503") return { ok: false, status: 503, text: async () => "upstream error" };
    if (mode === "timeout") {
      const e = new Error("aborted");
      e.name = "AbortError";
      throw e;
    }
    if (mode === "badjson") {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({ candidates: [{ content: { parts: [{ text: "{truncated" }] } }] })
      };
    }
    if (mode === "noaudio") {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({ candidates: [{ content: { parts: [{ text: "no audio" }] } }] })
      };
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
  const { db, service, warnLogs, setNow } = setupAiHarness({ initialNowMs: day1, fetchImpl: fetchMock });
  await db.collection("subscriptions").doc("paid_u").set({
    tier: "PREMIUM_WEEKLY",
    planId: "weekly",
    active: true,
    fairUseDailyAiLimit: 10,
    expiresAt: new FakeTimestamp(day1 + 7 * DAY_MS)
  });

  // Pre-fill 9/10 for UTC day 1
  const date1 = utcDateKey(day1);
  await db.collection("ai_daily_usage").doc(`paid_u_${date1}`).set({ uid: "paid_u", dateUtc: date1, count: 9 });

  // Concurrent burst of 3 when 1 slot remains -> exactly 1 succeeds, 2 get 429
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
  assert.deepEqual(responses.map((r) => r.statusCode).sort(), [200, 429, 429]);

  // Roll over to next UTC day (00:01 UTC) -> automatically resets to 0
  const day2 = Date.parse("2026-12-23T00:01:00Z");
  const date2 = utcDateKey(day2);
  setNow(day2);

  // Uncertain post-dispatch failures must ALL keep quota consumed
  mode = "http503";
  const r503 = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "SENSITIVE_PROMPT_SHOULD_NOT_LOG" } },
    r503
  );
  assert.equal(r503.statusCode, 503);

  mode = "timeout";
  const rTimeout = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "Timeout prompt" } },
    rTimeout
  );
  assert.equal(rTimeout.statusCode, 504);

  mode = "badjson";
  const rBadJson = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "Malformed prompt" } },
    rBadJson
  );
  assert.equal(rBadJson.statusCode, 502);

  mode = "noaudio";
  const rNoAudio = makeRes();
  await service.handleAiTts(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { text: "Say hello", voiceName: "Kore" } },
    rNoAudio
  );
  assert.equal(rNoAudio.statusCode, 502);

  // All 4 dispatched calls remain counted (4/10)
  assert.equal((await db.collection("ai_daily_usage").doc(`paid_u_${date2}`).get()).data().count, 4);

  // Safe diagnostics contain zero prompt text, API keys, or emails
  const serializedLogs = JSON.stringify(warnLogs);
  assert.equal(serializedLogs.includes("SENSITIVE_PROMPT_SHOULD_NOT_LOG"), false);
  assert.equal(serializedLogs.includes(TEST_GEMINI_KEY), false);
  assert.equal(serializedLogs.includes("paid@example.com"), false);

  // Verify reservation records exist and attempting to refund a dispatched reservation fails idempotently
  const reservations = await db.collection("ai_usage_reservations").get();
  assert.equal(reservations.size >= 5, true);
  const dispatchedDoc = reservations.docs.find((d) => d.data().dispatched === true);
  assert.ok(dispatchedDoc);
  const blockedRefund = await service.refundPreDispatchReservation(
    db.collection("ai_daily_usage").doc(`paid_u_${date2}`),
    db.collection("ai_usage_reservations").doc(dispatchedDoc.id),
    "MANUAL_TEST"
  );
  assert.equal(blockedRefund.refunded, false);
  assert.equal(blockedRefund.reason, "already_dispatched");
  assert.equal((await db.collection("ai_daily_usage").doc(`paid_u_${date2}`).get()).data().count, 4);
});

test("pre-dispatch failure refunds once idempotently and never double-refunds", async () => {
  let failBeforeDispatch = true;
  const { db, service, capturedCalls, getNow } = setupAiHarness({
    beforeUpstreamDispatch: async () => {
      if (failBeforeDispatch) {
        const e = new Error("Pre-dispatch transient failure");
        e.status = 503;
        throw e;
      }
    }
  });
  await db.collection("subscriptions").doc("paid_u").set({
    tier: "PREMIUM_MONTHLY", planId: "monthly", active: true, fairUseDailyAiLimit: 250, expiresAt: new FakeTimestamp(getNow() + DAY_MS)
  });

  const dateUtc = utcDateKey(getNow());
  const usageRef = db.collection("ai_daily_usage").doc(`paid_u_${dateUtc}`);

  const res = makeRes();
  await service.handleAiTutor(
    { method: "POST", headers: { authorization: "Bearer paid_token" }, body: { userMessage: "Should refund pre-dispatch" } },
    res
  );
  assert.equal(res.statusCode, 503);
  assert.equal(capturedCalls.length, 0);
  assert.equal((await usageRef.get()).data().count, 0);

  // Calling refund again on the same reservation MUST NOT decrement below 0 or double-refund
  const allRes = await db.collection("ai_usage_reservations").get();
  assert.equal(allRes.size, 1);
  const resId = allRes.docs[0].id;
  assert.equal(allRes.docs[0].data().refunded, true);
  assert.equal(allRes.docs[0].data().dispatched, false);

  await usageRef.update({ count: 5 });
  const duplicateRefund = await service.refundPreDispatchReservation(
    usageRef,
    db.collection("ai_usage_reservations").doc(resId),
    "DUPLICATE_RETRY"
  );
  assert.equal(duplicateRefund.refunded, false);
  assert.equal(duplicateRefund.reason, "already_refunded");
  assert.equal((await usageRef.get()).data().count, 5);

  failBeforeDispatch = false;
});

test("enforces burst rate limit on /ai/usage and rejects localhost CORS in production", async () => {
  const { db, service, getNow } = setupAiHarness({ allowLocalhostCors: false });
  await db.collection("subscriptions").doc("paid_u").set({
    tier: "PREMIUM_MONTHLY", planId: "monthly", active: true, fairUseDailyAiLimit: 250, expiresAt: new FakeTimestamp(getNow() + DAY_MS)
  });

  // Localhost origin blocked when allowLocalhostCors=false
  const corsRes = makeRes();
  await service.handleGetAiUsage(
    { method: "OPTIONS", headers: { origin: "http://localhost:3000" } },
    corsRes
  );
  assert.equal(corsRes.headers["Access-Control-Allow-Origin"], undefined);

  // Burst rate limit applies to /ai/usage (20 allowed per minute, 21st -> 429)
  let lastStatus = 200;
  for (let i = 0; i < 21; i++) {
    const r = makeRes();
    await service.handleGetAiUsage(
      { method: "GET", headers: { authorization: "Bearer paid_token" } },
      r
    );
    lastStatus = r.statusCode;
  }
  assert.equal(lastStatus, 429);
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
