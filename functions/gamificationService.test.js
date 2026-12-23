import test from "node:test";
import assert from "node:assert/strict";
import { createGamificationService } from "./gamificationService.js";
import { createAiProxyService } from "./aiService.js";
import { DAY_MS } from "./core.js";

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
  const makeSnap = (path, id, data) => ({
    id,
    exists: data !== undefined,
    ref: makeDocRef(path),
    data: () => (data === undefined ? undefined : clone(data))
  });
  const makeDocRef = (path) => {
    const id = path.split("/").pop();
    return {
      id,
      path,
      collection: (sub) => makeColRef(`${path}/${sub}`),
      async get() {
        return makeSnap(path, id, store.get(path));
      },
      async set(data, opts) {
        if (opts?.merge && store.has(path)) {
          store.set(path, { ...store.get(path), ...clone(data) });
        } else {
          store.set(path, clone(data));
        }
      },
      async update(data) {
        if (!store.has(path)) throw new Error(`Missing doc ${path}`);
        store.set(path, { ...store.get(path), ...clone(data) });
      },
      async delete() {
        store.delete(path);
      }
    };
  };
  const makeColRef = (prefix) => ({
    doc: (id) => makeDocRef(`${prefix}/${id}`),
    async get() {
      const docs = [];
      for (const [k, val] of store.entries()) {
        if (!k.startsWith(`${prefix}/`)) continue;
        const rest = k.slice(prefix.length + 1);
        if (rest.includes("/")) continue;
        docs.push(makeSnap(k, rest, val));
      }
      return { empty: docs.length === 0, size: docs.length, docs };
    }
  });

  let txChain = Promise.resolve();
  return {
    _store: store,
    collection: (col) => makeColRef(col),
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

function setupHarness() {
  const now = Date.parse("2026-12-22T12:00:00Z");
  const db = createFakeFirestore();
  const tokens = {
    alice_tok: { uid: "alice", email: "alice@example.com", email_verified: true },
    suspended_tok: { uid: "sus", email: "sus@example.com", email_verified: true },
    expired_tok: { uid: "exp", email: "exp@example.com", email_verified: true },
    admin_tok: { uid: "admin_1", email: ADMIN_EMAIL, email_verified: true }
  };
  const auth = {
    async verifyIdToken(tok) {
      if (!tokens[tok]) throw new Error("invalid");
      return tokens[tok];
    }
  };
  const gamification = createGamificationService({
    db,
    auth,
    serverTimestamp: () => new FakeTimestamp(now),
    isTimestamp: (v) => v instanceof FakeTimestamp,
    nowMs: () => now,
    primaryAdminEmail: ADMIN_EMAIL
  });
  const ai = createAiProxyService({
    db,
    auth,
    serverTimestamp: () => new FakeTimestamp(now),
    isTimestamp: (v) => v instanceof FakeTimestamp,
    nowMs: () => now,
    getGeminiApiKey: () => "unit_test_key_never_real",
    getAllowedOrigins: () => new Set(),
    primaryAdminEmail: ADMIN_EMAIL
  });
  return { db, now, gamification, ai };
}

test("gamificationService enforces server-authoritative XP, idempotency, ignores forged client xpDelta, and syncs leaderboard", async () => {
  const { db, now, gamification } = setupHarness();
  await db.collection("users").doc("alice").set({
    userId: "alice",
    username: "Alice",
    cefrLevel: "B1",
    xp: 0,
    streakDays: 1,
    lastActiveDate: "2026-12-21",
    lessonsCompletedCount: 0,
    speakingMinutes: 0,
    placementCompleted: false,
    leaderboardOptIn: true,
    accountSuspended: false
  });
  await db.collection("subscriptions").doc("alice").set({
    active: true,
    tier: "PREMIUM_MONTHLY",
    expiresAt: new FakeTimestamp(now + 7 * DAY_MS)
  });
  await db.collection("users").doc("alice").collection("lesson_progress").doc("l1").set({
    completed: true,
    score: 90
  });
  await db.collection("users").doc("alice").collection("test_results").doc("t1").set({
    testType: "PLACEMENT",
    score: 80
  });

  // First lesson credit awards 35 XP, +1 lesson, streak 1->2, ignores client xpDelta=99999
  const res1 = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "LESSON_COMPLETED", entityId: "l1", xpDelta: 99999 } },
    res1
  );
  assert.equal(res1.statusCode, 200);
  assert.equal(res1.body.xpAwarded, 35);
  assert.equal(res1.body.xp, 35);
  assert.equal(res1.body.streakDays, 2);
  assert.equal(res1.body.lessonsCompletedCount, 1);

  // Duplicate replay is idempotent (0 XP)
  const res2 = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "LESSON_COMPLETED", entityId: "l1" } },
    res2
  );
  assert.equal(res2.statusCode, 200);
  assert.equal(res2.body.duplicate, true);
  assert.equal(res2.body.xp, 35);

  // Assessment reads server-stored score (80/2 = 40 XP) and sets placementCompleted=true
  const res3 = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "ASSESSMENT_COMPLETED", entityId: "t1", score: 100 } },
    res3
  );
  assert.equal(res3.statusCode, 200);
  assert.equal(res3.body.xpAwarded, 40);
  assert.equal(res3.body.xp, 75);
  assert.equal(res3.body.placementCompleted, true);

  // Leaderboard reflects authoritative XP (75), ignoring forged body
  const lbSnap = await db.collection("leaderboard").doc("alice").get();
  assert.equal(lbSnap.exists, true);
  assert.equal(lbSnap.data().xp, 75);
  assert.equal(lbSnap.data().streakDays, 2);
});

test("Suspended accounts are blocked from gamification, leaderboard sync, and AI usage; expired accounts retain delete-my-account while preserving trial_claims", async () => {
  const { db, now, gamification, ai } = setupHarness();
  await db.collection("users").doc("sus").set({
    userId: "sus",
    username: "Suspended",
    cefrLevel: "A2",
    xp: 50,
    streakDays: 3,
    leaderboardOptIn: true,
    accountSuspended: true
  });
  await db.collection("subscriptions").doc("sus").set({
    active: true,
    tier: "PREMIUM_YEARLY",
    fairUseDailyAiLimit: 300,
    expiresAt: new FakeTimestamp(now + 30 * DAY_MS)
  });

  // Suspended user blocked from gamification, leaderboard sync, and AI usage
  const gRes = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer suspended_tok" }, body: { eventType: "AI_TUTOR_TURN", entityId: "turn_1234" } },
    gRes
  );
  assert.equal(gRes.statusCode, 403);

  const lRes = makeRes();
  await gamification.handleSyncLeaderboard(
    { method: "POST", headers: { authorization: "Bearer suspended_tok" }, body: {} },
    lRes
  );
  assert.equal(lRes.statusCode, 403);

  const aiRes = makeRes();
  await ai.handleGetAiUsage(
    { method: "GET", headers: { authorization: "Bearer suspended_tok" } },
    aiRes
  );
  assert.equal(aiRes.statusCode, 403);
  assert.match(aiRes.body.error, /suspended/i);

  // Expired user can delete own profile + learning subcollections via /account/delete, preserving trial_claims & payments
  await db.collection("users").doc("exp").set({ userId: "exp", username: "Expired" });
  await db.collection("users").doc("exp").collection("lesson_progress").doc("l1").set({ completed: true });
  await db.collection("leaderboard").doc("exp").set({ userId: "exp", xp: 10 });
  await db.collection("trial_claims").doc("exp").set({ uid: "exp", orderId: "fg_trial_1" });
  await db.collection("payment_transactions").doc("txn_1").set({ uid: "exp", amountInr: 99 });

  const delRes = makeRes();
  await gamification.handleDeleteMyAccount(
    { method: "POST", headers: { authorization: "Bearer expired_tok" }, body: {} },
    delRes
  );
  assert.equal(delRes.statusCode, 200);
  assert.equal((await db.collection("users").doc("exp").get()).exists, false);
  assert.equal((await db.collection("users").doc("exp").collection("lesson_progress").doc("l1").get()).exists, false);
  assert.equal((await db.collection("leaderboard").doc("exp").get()).exists, false);
  // Anti-abuse and billing records MUST survive account deletion
  assert.equal((await db.collection("trial_claims").doc("exp").get()).exists, true);
  assert.equal((await db.collection("payment_transactions").doc("txn_1").get()).exists, true);
});

test("gamificationService prevents concurrent duplicate rewards, cross-type turn replays, same-day vocab replays, and enforces 200/day cap", async () => {
  const { db, now, gamification } = setupHarness();
  await db.collection("users").doc("alice").set({
    userId: "alice",
    username: "Alice",
    cefrLevel: "B1",
    xp: 0,
    streakDays: 1,
    lastActiveDate: "2026-12-22",
    lessonsCompletedCount: 0,
    speakingMinutes: 0,
    placementCompleted: false,
    leaderboardOptIn: true,
    accountSuspended: false
  });
  await db.collection("subscriptions").doc("alice").set({
    active: true,
    tier: "PREMIUM_MONTHLY",
    expiresAt: new FakeTimestamp(now + 7 * DAY_MS)
  });
  await db.collection("users").doc("alice").collection("saved_words").doc("w1").set({ word: "eloquent" });

  // Concurrent duplicate requests with identical entityId award XP exactly once
  const responses = await Promise.all(
    Array.from({ length: 5 }, async () => {
      const r = makeRes();
      await gamification.handleRecordGamificationActivity(
        { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "AI_TUTOR_TURN", entityId: "race_turn_1" } },
        r
      );
      return r;
    })
  );
  assert.equal(responses.every((r) => r.statusCode === 200), true);
  assert.equal(responses.filter((r) => r.body.xpAwarded === 15).length, 1);
  assert.equal(responses.filter((r) => r.body.duplicate === true && r.body.xpAwarded === 0).length, 4);

  // Replaying same entityId under a different turn eventType is deduplicated
  const crossRes = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "AI_VOICE_CALL_TURN", entityId: "race_turn_1" } },
    crossRes
  );
  assert.equal(crossRes.statusCode, 200);
  assert.equal(crossRes.body.duplicate, true);
  assert.equal(crossRes.body.xpAwarded, 0);
  assert.equal(crossRes.body.xp, 15);
  assert.equal(crossRes.body.speakingMinutes, 1);

  // Same-day VOCAB_REVIEW replay awards XP only once
  const v1 = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "VOCAB_REVIEW", entityId: "w1" } },
    v1
  );
  const v2 = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "VOCAB_REVIEW", entityId: "w1" } },
    v2
  );
  assert.equal(v1.body.xpAwarded, 10);
  assert.equal(v2.body.duplicate, true);
  assert.equal(v2.body.xpAwarded, 0);

  // Daily cap (200) is enforced: seed counter to 200 and verify next distinct event awards 0 XP
  await db.collection("gamification_events").doc("daily_cap_alice_2026-12-22").set({
    uid: "alice",
    dateUtc: "2026-12-22",
    count: 200
  });
  const capRes = makeRes();
  await gamification.handleRecordGamificationActivity(
    { method: "POST", headers: { authorization: "Bearer alice_tok" }, body: { eventType: "AI_TEACHER_QA", entityId: "qa_over_cap" } },
    capRes
  );
  assert.equal(capRes.statusCode, 200);
  assert.equal(capRes.body.capped, true);
  assert.equal(capRes.body.duplicate, false);
  assert.equal(capRes.body.xpAwarded, 0);
  assert.equal(capRes.body.xp, 25);
  assert.equal((await db.collection("leaderboard").doc("alice").get()).data().xp, 25);
});

