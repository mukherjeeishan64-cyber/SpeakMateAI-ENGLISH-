import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import { createPaymentService } from "./service.js";
import { DAY_MS } from "./core.js";

const TEST_API_KEY = "unit_test_secret_key_never_real";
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
  let autoId = 1;

  function key(col, id) {
    return `${col}/${id}`;
  }

  function clone(v) {
    if (v instanceof FakeTimestamp) return new FakeTimestamp(v.ms);
    if (Array.isArray(v)) return v.map(clone);
    if (v && typeof v === "object") {
      const out = {};
      for (const [k, val] of Object.entries(v)) out[k] = clone(val);
      return out;
    }
    return v;
  }

  function makeSnap(id, data) {
    return {
      id,
      exists: data !== undefined,
      data: () => (data === undefined ? undefined : clone(data))
    };
  }

  function makeDocRef(col, id) {
    return {
      _col: col,
      _id: id,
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
    };
  }

  function makeColRef(col) {
    const filters = [];
    let maxLimit = Infinity;
    const queryObj = {
      _col: col,
      doc(id) {
        return makeDocRef(col, id || `auto_${autoId++}`);
      },
      where(field, op, val) {
        filters.push({ field, op, val });
        return queryObj;
      },
      limit(n) {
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
  }

  let txQueue = Promise.resolve();
  const db = {
    _store: store,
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
      const run = txQueue.then(async () => {
        const tx = {
          get: (target) => target.get(),
          set: (ref, data, opts) => ref.set(data, opts),
          update: (ref, data) => ref.update(data),
          delete: (ref) => ref.delete()
        };
        return await fn(tx);
      });
      txQueue = run.catch(() => {});
      return run;
    }
  };
  return db;
}

function makeRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    set(k, v) {
      this.headers[k] = v;
      return this;
    },
    status(c) {
      this.statusCode = c;
      return this;
    },
    json(p) {
      this.body = p;
      return this;
    },
    send(b) {
      this.body = b;
      return this;
    }
  };
}

function setupHarness(initialNowMs = 1_700_000_000_000, fetchImpl = null, opts = {}) {
  let currentNow = initialNowMs;
  const db = createFakeFirestore();
  const tokens = {
    alice_token: { uid: "alice", email: "alice@example.com", email_verified: true },
    bob_token: { uid: "bob", email: "bob@example.com", email_verified: true },
    staff_token: { uid: "staff1", email: "staff@example.com", email_verified: true },
    admin_token: { uid: "admin1", email: ADMIN_EMAIL, email_verified: true }
  };
  const creationTimes = opts.creationTimes || {
    alice: new Date(initialNowMs).toISOString(),
    bob: new Date(initialNowMs).toISOString()
  };
  const auth = {
    async verifyIdToken(t) {
      if (!tokens[t]) throw new Error("Invalid token");
      return tokens[t];
    },
    async getUser(uid) {
      return {
        uid,
        metadata: {
          creationTime: creationTimes[uid] || null
        }
      };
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
    getApiKey: () => TEST_API_KEY,
    getWebhookUrl: () => "https://example.test/famgatewayWebhook",
    getAllowedOrigins: () => new Set(["https://gen-lang-client-0077075850.web.app"]),
    primaryAdminEmail: ADMIN_EMAIL,
    getTrialCutoffMs: () => opts.trialCutoffMs ?? null,
    getOrderExpiryMs: () => opts.orderExpiryMs ?? (15 * 60 * 1000),
    nowMs: () => currentNow,
    logWarn: () => {},
    logError: () => {}
  });
  return {
    db,
    service,
    setNow: (ms) => { currentNow = ms; },
    getNow: () => currentNow
  };
}

async function seedAlice(db) {
  await db.collection("users").doc("alice").set({
    userId: "alice",
    username: "Alice",
    premiumActive: false,
    subscriptionTier: "NONE"
  });
}

function signWebhook(bodyObj, key = TEST_API_KEY) {
  const rawBody = Buffer.from(JSON.stringify(bodyObj));
  const sig = crypto.createHmac("sha256", key).update(rawBody).digest("hex");
  return { rawBody, sig };
}

test("unauthenticated requests are rejected with 401 across protected endpoints", async () => {
  const { service } = setupHarness();
  for (const fn of [
    service.handleCreateFamOrder,
    service.handleVerifyFamOrder,
    service.handleCheckMySubscription,
    service.handleAdminManagePlan,
    service.handleAdminUpdateUserSubscription,
    service.handleAdminMarkRefund
  ]) {
    const res = makeRes();
    await fn({ method: "POST", headers: {}, body: {} }, res);
    assert.equal(res.statusCode, 401);
  }
});

test("non-admin users receive 403 on admin endpoints and other users' orders", async () => {
  const { db, service } = setupHarness();
  await seedAlice(db);
  await db.collection("payment_orders").doc("fg_ALICE_1").set({
    orderId: "fg_ALICE_1",
    uid: "alice",
    amountInr: 99,
    durationDays: 30,
    status: "PENDING"
  });

  for (const [fn, body] of [
    [service.handleAdminManagePlan, { action: "seed" }],
    [service.handleAdminUpdateUserSubscription, { targetUid: "alice", tier: "PREMIUM_YEARLY" }],
    [service.handleAdminMarkRefund, { transactionId: "utr_1", refundStatus: "REFUNDED" }],
    [service.handleVerifyFamOrder, { orderId: "fg_ALICE_1" }]
  ]) {
    const res = makeRes();
    await fn({ method: "POST", headers: { authorization: "Bearer bob_token" }, body }, res);
    assert.equal(res.statusCode, 403);
  }
});

test("successful order creation, pending check, and verified payment activates Premium with renewal stacking", async () => {
  let step = "create";
  const fetchMock = async (url) => {
    if (url.includes("/api/create-order")) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: {
            order_id: step === "create" ? "fg_ORD_1" : "fg_ORD_2",
            qr_url: "https://famgateway.in/qr/test.png",
            checkout_url: "https://famgateway.in/pay/test",
            upi_id: "merchant@upi",
            upi_intent: "upi://pay?pa=merchant@upi&am=99",
            expires_at_ist: "12:10 PM"
          }
        })
      };
    }
    if (step === "pending") {
      return { ok: true, status: 200, text: async () => JSON.stringify({ status: "pending" }) };
    }
    if (step === "paid_1") {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: { amount: "99.00", utr: "UTR111111", transaction_id: "TXN_1", sender_name: "Alice" }
        })
      };
    }
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        status: "success",
        data: { amount: "799.00", utr: "UTR222222", transaction_id: "TXN_2", sender_name: "Alice" }
      })
    };
  };

  const { db, service, getNow } = setupHarness(1_700_000_000_000, fetchMock);
  await seedAlice(db);

  // Create monthly order (₹99)
  const createRes = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    createRes
  );
  assert.equal(createRes.statusCode, 200);
  assert.equal(createRes.body.order.amountInr, 99);

  // Pending check must NOT grant Premium
  step = "pending";
  const pendRes = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_ORD_1" } },
    pendRes
  );
  assert.equal(pendRes.body.status, "PENDING");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);

  // Verified paid activates Premium for 30 days
  step = "paid_1";
  const paidRes = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_ORD_1" } },
    paidRes
  );
  assert.equal(paidRes.statusCode, 200);
  assert.equal(paidRes.body.status, "PAID");
  const expectedFirstExpiry = getNow() + 30 * DAY_MS;
  assert.equal(paidRes.body.expiresAtMs, expectedFirstExpiry);
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, true);

  // Renewal with yearly plan stacks 365 days onto existing expiry
  step = "create_2";
  const create2 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "yearly" } },
    create2
  );
  assert.equal(create2.body.order.orderId, "fg_ORD_2");
  step = "paid_2";
  const paid2 = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_ORD_2" } },
    paid2
  );
  assert.equal(paid2.body.expiresAtMs, expectedFirstExpiry + 365 * DAY_MS);
});

test("failed and expired payments never activate Premium", async () => {
  let statusToReturn = "failed";
  const fetchMock = async () => ({
    ok: true,
    status: 200,
    text: async () => JSON.stringify({ status: statusToReturn })
  });
  const { db, service } = setupHarness(1_700_000_000_000, fetchMock);
  await seedAlice(db);
  await db.collection("payment_orders").doc("fg_FAIL").set({
    orderId: "fg_FAIL", uid: "alice", amountInr: 99, durationDays: 30, status: "PENDING"
  });
  await db.collection("payment_orders").doc("fg_EXP").set({
    orderId: "fg_EXP", uid: "alice", amountInr: 99, durationDays: 30, status: "PENDING"
  });

  const failRes = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_FAIL" } },
    failRes
  );
  assert.equal(failRes.body.status, "FAILED");
  assert.equal((await db.collection("payment_orders").doc("fg_FAIL").get()).data().status, "FAILED");

  statusToReturn = "expired";
  const expRes = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_EXP" } },
    expRes
  );
  assert.equal(expRes.body.status, "EXPIRED");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);
});

test("webhook verifies HMAC signature, enforces idempotency, blocks duplicate UTR and amount mismatch", async () => {
  const { db, service } = setupHarness();
  await seedAlice(db);
  await db.collection("payment_orders").doc("fg_W1").set({
    orderId: "fg_W1", uid: "alice", planId: "monthly", planName: "Monthly", tier: "PREMIUM_MONTHLY",
    amountInr: 99, durationDays: 30, status: "PENDING"
  });
  await db.collection("payment_orders").doc("fg_W2").set({
    orderId: "fg_W2", uid: "alice", planId: "monthly", planName: "Monthly", tier: "PREMIUM_MONTHLY",
    amountInr: 99, durationDays: 30, status: "PENDING"
  });
  await db.collection("payment_orders").doc("fg_BADAMT").set({
    orderId: "fg_BADAMT", uid: "alice", planId: "monthly", planName: "Monthly", tier: "PREMIUM_MONTHLY",
    amountInr: 99, durationDays: 30, status: "PENDING"
  });

  // Invalid signature -> 401
  const payload1 = { event: "payment.success", order_id: "fg_W1", amount: "99.00", utr: "UTR_UNIQ_1" };
  const badSig = signWebhook(payload1, "wrong_key");
  const rBadSig = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": badSig.sig }, rawBody: badSig.rawBody, body: payload1 },
    rBadSig
  );
  assert.equal(rBadSig.statusCode, 401);

  // Valid signature -> fulfilled
  const good1 = signWebhook(payload1);
  const rOk = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": good1.sig }, rawBody: good1.rawBody, body: payload1 },
    rOk
  );
  assert.equal(rOk.statusCode, 200);
  assert.equal(rOk.body.status, "fulfilled");
  const expiryAfterFirst = (await db.collection("payment_orders").doc("fg_W1").get()).data().grantedExpiresAtMs;

  // Duplicate webhook replay -> already_processed (no double-extension)
  const rDupOrder = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": good1.sig }, rawBody: good1.rawBody, body: payload1 },
    rDupOrder
  );
  assert.equal(rDupOrder.statusCode, 200);
  assert.equal(rDupOrder.body.status, "already_processed");
  assert.equal((await db.collection("subscriptions").doc("alice").get()).data().expiresAt.toMillis(), expiryAfterFirst);

  // Same UTR reused on different order -> 409 duplicate_utr
  const payloadDupUtr = { event: "payment.success", order_id: "fg_W2", amount: "99.00", utr: "UTR_UNIQ_1" };
  const signedDup = signWebhook(payloadDupUtr);
  const rDupUtr = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedDup.sig }, rawBody: signedDup.rawBody, body: payloadDupUtr },
    rDupUtr
  );
  assert.equal(rDupUtr.statusCode, 409);
  assert.equal(rDupUtr.body.status, "duplicate_utr");

  // Amount mismatch -> 409 amount_mismatch
  const payloadBadAmt = { event: "payment.success", order_id: "fg_BADAMT", amount: "1.00", utr: "UTR_AMT_1" };
  const signedAmt = signWebhook(payloadBadAmt);
  const rAmt = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedAmt.sig }, rawBody: signedAmt.rawBody, body: payloadBadAmt },
    rAmt
  );
  assert.equal(rAmt.statusCode, 409);
  assert.equal(rAmt.body.status, "amount_mismatch");
  assert.equal((await db.collection("payment_security_events").get()).size, 2);
});

test("expired subscriptions automatically downgrade to NONE on checkMySubscription", async () => {
  const { db, service, setNow, getNow } = setupHarness();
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

  // Still active
  const activeRes = makeRes();
  await service.handleCheckMySubscription(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: {} },
    activeRes
  );
  assert.equal(activeRes.body.premiumActive, true);

  // Advance past expiry -> downgrades to NONE
  setNow(getNow() + 5000);
  const expRes = makeRes();
  await service.handleCheckMySubscription(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: {} },
    expRes
  );
  assert.equal(expRes.body.premiumActive, false);
  assert.equal(expRes.body.subscriptionTier, "NONE");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);
});

test("admin plan management blocks deactivating/deleting last active regular plan and rejects inactive purchases", async () => {
  const { db, service } = setupHarness();
  await seedAlice(db);

  // Seed default plans as admin (trial_1day + weekly + monthly + yearly)
  const seedRes = makeRes();
  await service.handleAdminManagePlan(
    { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { action: "seed" } },
    seedRes
  );
  assert.equal(seedRes.body.seededCount, 4);

  // Deactivate weekly and monthly -> OK
  for (const planId of ["weekly", "monthly"]) {
    const r = makeRes();
    await service.handleAdminManagePlan(
      { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { action: "toggle", planId, active: false } },
      r
    );
    assert.equal(r.statusCode, 200);
  }

  // Attempting to deactivate or delete last active plan (yearly) -> 409 blocked
  const blockToggle = makeRes();
  await service.handleAdminManagePlan(
    { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { action: "toggle", planId: "yearly", active: false } },
    blockToggle
  );
  assert.equal(blockToggle.statusCode, 409);

  const blockDelete = makeRes();
  await service.handleAdminManagePlan(
    { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { action: "delete", planId: "yearly" } },
    blockDelete
  );
  assert.equal(blockDelete.statusCode, 409);

  // Purchasing an inactive plan (weekly) -> 409 rejected
  const buyInactive = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    buyInactive
  );
  assert.equal(buyInactive.statusCode, 409);
});

test("incremental payable_amount (₹99 -> ₹99.03) is stored separately, validated strictly, and rejects invalid provider increments", async () => {
  let providerPayable = "99.03";
  let verifyPayload = { status: "success", data: { amount: "99.00", payable_amount: "99.03", utr: "UTR_PARITY_VERIFY" } };
  const fetchMock = async (url) => {
    if (url.includes("/api/create-order")) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: {
            order_id: providerPayable === "99.03" ? "fg_INC_OK" : "fg_INC_BAD",
            payable_amount: providerPayable,
            qr_url: "https://famgateway.in/qr/inc.png",
            upi_intent: "upi://pay?pa=merchant@upi&am=99.03"
          }
        })
      };
    }
    return { ok: true, status: 200, text: async () => JSON.stringify(verifyPayload) };
  };

  const { db, service } = setupHarness(1_700_000_000_000, fetchMock);
  await seedAlice(db);

  // Order creation with invalid increment (> 99 paise) -> 502, nothing persisted
  providerPayable = "100.00";
  const badCreate = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    badCreate
  );
  assert.equal(badCreate.statusCode, 502);
  assert.equal((await db.collection("payment_orders").doc("fg_INC_BAD").get()).exists, false);

  // Order creation with valid +3 paise increment (₹99 -> ₹99.03) stores both separately
  providerPayable = "99.03";
  const okCreate = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    okCreate
  );
  assert.equal(okCreate.statusCode, 200);
  assert.equal(okCreate.body.order.amountInr, 99);
  assert.equal(okCreate.body.order.payableAmountInr, 99.03);
  const storedOrder = (await db.collection("payment_orders").doc("fg_INC_OK").get()).data();
  assert.equal(storedOrder.amountInr, 99);
  assert.equal(storedOrder.payableAmountInr, 99.03);
  assert.equal(storedOrder.payableOffsetPaise, 3);

  // Underpayment (99.00) and overpayment (99.04) rejected identically via verify-order and webhook
  verifyPayload = { status: "success", data: { amount: "99.00", utr: "UTR_UNDER" } };
  const underRes = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_INC_OK" } },
    underRes
  );
  assert.equal(underRes.statusCode, 409);

  verifyPayload = { status: "success", data: { amount: "99.04", utr: "UTR_OVER" } };
  const overVerifyRes = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_INC_OK" } },
    overVerifyRes
  );
  assert.equal(overVerifyRes.statusCode, 409);

  const overHookPayload = { event: "payment.success", order_id: "fg_INC_OK", amount: "99.04", utr: "UTR_OVER" };
  const signedOver = signWebhook(overHookPayload);
  const overHookRes = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedOver.sig }, rawBody: signedOver.rawBody, body: overHookPayload },
    overHookRes
  );
  assert.equal(overHookRes.statusCode, 409);
  assert.equal(overHookRes.body.status, "amount_mismatch");

  // Conflicting amount & payable_amount rejected identically via webhook AND verify-order
  verifyPayload = { status: "success", data: { amount: "99.00", payable_amount: "99.05", utr: "UTR_CONFLICT" } };
  const verifyConflict = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_INC_OK" } },
    verifyConflict
  );
  assert.equal(verifyConflict.statusCode, 409);

  const conflictHookPayload = { event: "payment.success", order_id: "fg_INC_OK", amount: "99.00", payable_amount: "99.05", utr: "UTR_CONFLICT" };
  const signedConflict = signWebhook(conflictHookPayload);
  const hookConflict = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedConflict.sig }, rawBody: signedConflict.rawBody, body: conflictHookPayload },
    hookConflict
  );
  assert.equal(hookConflict.statusCode, 409);
  assert.equal(hookConflict.body.status, "amount_mismatch");

  // Valid payment fulfills identically and stores original amountInr + payableAmountInr + paidAmountInr
  const validHookPayload = { event: "payment.success", order_id: "fg_INC_OK", amount: "99.00", payable_amount: "99.03", utr: "UTR_INC_PAID" };
  const signedValid = signWebhook(validHookPayload);
  const hookOk = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedValid.sig }, rawBody: signedValid.rawBody, body: validHookPayload },
    hookOk
  );
  assert.equal(hookOk.statusCode, 200);
  assert.equal(hookOk.body.status, "fulfilled");

  const paidOrder = (await db.collection("payment_orders").doc("fg_INC_OK").get()).data();
  assert.equal(paidOrder.amountInr, 99);
  assert.equal(paidOrder.payableAmountInr, 99.03);
  assert.equal(paidOrder.paidAmountInr, 99.03);
  const paidTxn = (await db.collection("payment_transactions").doc("utr_UTR_INC_PAID").get()).data();
  assert.equal(paidTxn.amountInr, 99);
  assert.equal(paidTxn.payableAmountInr, 99.03);
  assert.equal(paidTxn.paidAmountInr, 99.03);

  // Duplicate UTR replay remains blocked even for incremented orders
  await db.collection("payment_orders").doc("fg_INC_DUP").set({
    orderId: "fg_INC_DUP", uid: "alice", planId: "monthly", planName: "Monthly", tier: "PREMIUM_MONTHLY",
    amountInr: 99, payableAmountInr: 99.03, durationDays: 30, status: "PENDING"
  });
  const dupPayload = { event: "payment.success", order_id: "fg_INC_DUP", amount: "99.03", utr: "UTR_INC_PAID" };
  const signedDup = signWebhook(dupPayload);
  const dupRes = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedDup.sig }, rawBody: signedDup.rawBody, body: dupPayload },
    dupRes
  );
  assert.equal(dupRes.statusCode, 409);
  assert.equal(dupRes.body.status, "duplicate_utr");
});

test("verify-order sends API key only in X-Api-Key header and never in query string", async () => {
  const captured = [];
  const fetchMock = async (url, options = {}) => {
    captured.push({ url, options });
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        status: "success",
        data: { amount: "99.00", utr: "UTR_HDR_ONLY", transaction_id: "TXN_HDR" }
      })
    };
  };

  const { db, service } = setupHarness(1_700_000_000_000, fetchMock);
  await seedAlice(db);
  // Legacy order without payableAmountInr
  await db.collection("payment_orders").doc("fg_HDR_ONLY").set({
    orderId: "fg_HDR_ONLY",
    uid: "alice",
    planId: "monthly",
    planName: "Monthly",
    tier: "PREMIUM_MONTHLY",
    amountInr: 99,
    durationDays: 30,
    status: "PENDING"
  });

  const res = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_HDR_ONLY" } },
    res
  );
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.status, "PAID");
  assert.equal(captured.length, 1);

  const reqUrl = String(captured[0].url);
  assert.equal(reqUrl.includes("verify-order.php"), true);
  assert.equal(reqUrl.includes("order_id=fg_HDR_ONLY"), true);
  assert.equal(reqUrl.includes("api_key"), false, "API key query param must not be present in URL");
  assert.equal(reqUrl.includes(TEST_API_KEY), false, "API key value must not be present in URL");
  assert.equal(captured[0].options?.headers?.["X-Api-Key"], TEST_API_KEY);

  // Confirm legacy order fulfills and persists all three reconciliation fields
  const orderAfter = (await db.collection("payment_orders").doc("fg_HDR_ONLY").get()).data();
  assert.equal(orderAfter.amountInr, 99);
  assert.equal(orderAfter.paidAmountInr, 99);
  const txnAfter = (await db.collection("payment_transactions").doc("utr_UTR_HDR_ONLY").get()).data();
  assert.equal(txnAfter.amountInr, 99);
  assert.equal(txnAfter.payableAmountInr, 99);
  assert.equal(txnAfter.paidAmountInr, 99);
  const subAfter = (await db.collection("subscriptions").doc("alice").get()).data();
  assert.equal(subAfter.lastAmountInr, 99);
  assert.equal(subAfter.lastPaidAmountInr, 99);
});

test("one-time ₹1 trial: enforces new-account cutoff, allows retry after failed/expired order, consumes once on paid, survives profile delete", async () => {
  const cutoffMs = Date.parse("2026-12-22T06:00:00Z");
  const startNow = cutoffMs + 60_000;
  let nextOrderId = "fg_TRIAL_1";
  let verifyMode = "failed";

  const fetchMock = async (url) => {
    if (url.includes("/api/create-order")) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: {
            order_id: nextOrderId,
            payable_amount: "1.00",
            qr_url: "https://famgateway.in/qr/trial.png",
            upi_intent: "upi://pay?pa=merchant@upi&am=1"
          }
        })
      };
    }
    if (verifyMode === "failed") {
      return { ok: true, status: 200, text: async () => JSON.stringify({ status: "failed" }) };
    }
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        status: "success",
        data: { amount: "1.00", utr: "UTR_TRIAL_OK", transaction_id: "TXN_TRIAL_1" }
      })
    };
  };

  const { db, service, setNow } = setupHarness(startNow, fetchMock, {
    trialCutoffMs: cutoffMs,
    creationTimes: {
      alice: new Date(cutoffMs + 5000).toISOString(), // new account
      bob: new Date(cutoffMs - 5000).toISOString()    // old account before cutoff
    }
  });
  await seedAlice(db);
  await db.collection("users").doc("bob").set({
    userId: "bob", username: "Bob", premiumActive: false, subscriptionTier: "NONE"
  });

  // Pre-cutoff account rejected with 403
  const bobTry = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer bob_token" }, body: { planId: "trial_1day" } },
    bobTry
  );
  assert.equal(bobTry.statusCode, 403);

  // Eligible new account starts trial order
  const firstOrder = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "trial_1day" } },
    firstOrder
  );
  assert.equal(firstOrder.statusCode, 200);
  assert.equal(firstOrder.body.order.amountInr, 1);

  // Concurrent duplicate pending trial order blocked with 409
  nextOrderId = "fg_TRIAL_DUP_PENDING";
  const dupPending = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "trial_1day" } },
    dupPending
  );
  assert.equal(dupPending.statusCode, 409);

  // Failed unpaid trial releases lock and does NOT consume trial eligibility
  const failCheck = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_TRIAL_1" } },
    failCheck
  );
  assert.equal(failCheck.body.status, "FAILED");
  assert.equal((await db.collection("trial_claims").doc("alice").get()).exists, false);
  assert.equal((await db.collection("pending_trial_locks").doc("alice").get()).exists, false);

  // Retry succeeds and fulfills trial, writing permanent trial_claims/{uid}
  nextOrderId = "fg_TRIAL_2";
  const retryOrder = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "trial_1day" } },
    retryOrder
  );
  assert.equal(retryOrder.statusCode, 200);

  verifyMode = "paid";
  const paidCheck = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_TRIAL_2" } },
    paidCheck
  );
  assert.equal(paidCheck.statusCode, 200);
  assert.equal(paidCheck.body.status, "PAID");
  assert.equal(paidCheck.body.tier, "TRIAL_1DAY");
  assert.equal((await db.collection("trial_claims").doc("alice").get()).exists, true);
  assert.equal((await db.collection("pending_trial_locks").doc("alice").get()).exists, false);

  // Deleting user profile doc and expiring subscription does NOT restore trial eligibility
  setNow(startNow + 2 * DAY_MS);
  await service.runExpireSubscriptions();
  assert.equal((await db.collection("users").doc("alice").get()).data().subscriptionTier, "NONE");
  await db.collection("users").doc("alice").delete();
  await db.collection("users").doc("alice").set({
    userId: "alice", username: "Alice Again", premiumActive: false, subscriptionTier: "NONE"
  });

  const subStatus = makeRes();
  await service.handleCheckMySubscription(
    { method: "GET", headers: { authorization: "Bearer alice_token" }, body: {} },
    subStatus
  );
  assert.equal(subStatus.body.trialEligible, false);
  assert.equal(subStatus.body.trialUsed, true);
  assert.equal(subStatus.body.trialIneligibilityReason, "trial_already_used");

  const secondTrial = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "trial_1day" } },
    secondTrial
  );
  assert.equal(secondTrial.statusCode, 403);

  // Duplicate paid trial race via webhook is blocked with 409 and logs security event
  await db.collection("payment_orders").doc("fg_TRIAL_RACE").set({
    orderId: "fg_TRIAL_RACE", uid: "alice", planId: "trial_1day", planName: "One-Day Trial",
    tier: "TRIAL_1DAY", amountInr: 1, payableAmountInr: 1, durationDays: 1, status: "PENDING"
  });
  const racePayload = { event: "payment.success", order_id: "fg_TRIAL_RACE", amount: "1.00", utr: "UTR_TRIAL_RACE" };
  const signedRace = signWebhook(racePayload);
  const raceRes = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedRace.sig }, rawBody: signedRace.rawBody, body: racePayload },
    raceRes
  );
  assert.equal(raceRes.statusCode, 409);
  assert.equal(raceRes.body.status, "trial_already_used");
  assert.equal((await db.collection("payment_security_events").get()).size, 1);
});

test("blocks duplicate pending orders for same regular plan and enforces valid admin tiers", async () => {
  const fetchMock = async (url) => ({
    ok: true,
    status: 200,
    text: async () => JSON.stringify({
      status: "success",
      data: {
        order_id: url.includes("create-order") ? "fg_REG_1" : "fg_REG_2",
        payable_amount: "99.00",
        qr_url: "https://famgateway.in/qr/reg.png",
        upi_intent: "upi://pay?pa=merchant@upi&am=99"
      }
    })
  });
  const { db, service } = setupHarness(1_700_000_000_000, fetchMock);
  await seedAlice(db);

  const ord1 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    ord1
  );
  assert.equal(ord1.statusCode, 200);

  const ordDup = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    ordDup
  );
  assert.equal(ordDup.statusCode, 409);

  // Admin rejects FREE tier
  const badTier = makeRes();
  await service.handleAdminUpdateUserSubscription(
    { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { targetUid: "alice", tier: "FREE" } },
    badTier
  );
  assert.equal(badTier.statusCode, 400);

  // Admin sets TRIAL_1DAY and then revokes to NONE
  const setTrial = makeRes();
  await service.handleAdminUpdateUserSubscription(
    { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { targetUid: "alice", tier: "TRIAL_1DAY" } },
    setTrial
  );
  assert.equal(setTrial.statusCode, 200);
  assert.equal((await db.collection("subscriptions").doc("alice").get()).data().planName, "One-Day Trial");

  const revoke = makeRes();
  await service.handleAdminUpdateUserSubscription(
    { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { targetUid: "alice", tier: "NONE" } },
    revoke
  );
  assert.equal(revoke.statusCode, 200);
  assert.equal((await db.collection("users").doc("alice").get()).data().subscriptionTier, "NONE");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);
});

test("regular-plan pending lock blocks duplicate concurrent orders and releases cleanly on failed verification", async () => {
  let step = "create";
  let nextId = "fg_LOCK_1";
  const fetchMock = async (url) => {
    if (url.includes("create-order")) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: {
            order_id: nextId,
            payable_amount: "49.00",
            qr_url: "https://famgateway.in/qr/lock.png",
            upi_intent: "upi://pay?pa=merchant@upi&am=49"
          }
        })
      };
    }
    return { ok: true, status: 200, text: async () => JSON.stringify({ status: "failed" }) };
  };

  const { db, service } = setupHarness(1_700_000_000_000, fetchMock);
  await seedAlice(db);

  // First order creates pending_plan_locks/alice_weekly
  const r1 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    r1
  );
  assert.equal(r1.statusCode, 200);
  const lockDoc = await db.collection("pending_plan_locks").doc("alice_weekly").get();
  assert.equal(lockDoc.exists, true);
  assert.equal(lockDoc.data().orderId, "fg_LOCK_1");
  assert.equal(typeof lockDoc.data().nonce, "string");

  // Second attempt for same plan blocked by pending lock with 409
  nextId = "fg_LOCK_2";
  const r2 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    r2
  );
  assert.equal(r2.statusCode, 409);

  // Failed verify releases pending_plan_locks/alice_weekly
  step = "verify";
  const rv = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_LOCK_1" } },
    rv
  );
  assert.equal(rv.body.status, "FAILED");
  assert.equal((await db.collection("pending_plan_locks").doc("alice_weekly").get()).exists, false);

  // Retry succeeds now that lock is released
  step = "create";
  nextId = "fg_LOCK_3";
  const r3 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    r3
  );
  assert.equal(r3.statusCode, 200);
  assert.equal(r3.body.order.orderId, "fg_LOCK_3");
});

test("Staff accounts receive 403 on plan management, subscription grant, and refund endpoints", async () => {
  const { db, service } = setupHarness();
  await seedAlice(db);
  await db.collection("admins").doc("staff1").set({
    userId: "staff1",
    label: "Support Staff",
    role: "STAFF"
  });

  for (const [fn, body] of [
    [service.handleAdminManagePlan, { action: "seed" }],
    [service.handleAdminManagePlan, { action: "toggle", planId: "yearly", active: false }],
    [service.handleAdminUpdateUserSubscription, { targetUid: "alice", tier: "PREMIUM_YEARLY" }],
    [service.handleAdminMarkRefund, { transactionId: "utr_1", refundStatus: "REFUNDED" }]
  ]) {
    const res = makeRes();
    await fn({ method: "POST", headers: { authorization: "Bearer staff_token" }, body }, res);
    assert.equal(res.statusCode, 403);
  }
});

test("pending_plan_locks cleans up on PAID, stale lock drops duplicate order, invalid cutoff fails closed (503), and checkMySubscription enforces HTTP methods", async () => {
  const startNow = 1_700_000_000_000;
  let verifyPaid = false;
  let expireLockDuringCreate = false;
  let currentNowRef = null;
  let dbRef = null;

  const fetchMock = async (url) => {
    if (String(url).includes("create-order")) {
      if (expireLockDuringCreate && dbRef) {
        if (currentNowRef) currentNowRef(startNow + 20 * 60 * 1000);
        await dbRef.collection("pending_plan_locks").doc("alice_monthly").set({
          uid: "alice",
          planId: "monthly",
          orderId: "fg_WINNER",
          nonce: "competing_winner_nonce",
          expiresAtMs: startNow + 35 * 60 * 1000
        });
      }
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: {
            order_id: expireLockDuringCreate ? "fg_STALE_DROP" : "fg_PAID_CLEAN",
            payable_amount: expireLockDuringCreate ? "99.00" : "49.00",
            qr_url: "https://famgateway.in/qr/clean.png",
            upi_intent: "upi://pay?pa=merchant@upi&am=49"
          }
        })
      };
    }
    if (verifyPaid) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: { amount: "49.00", utr: "UTR_PLAN_CLEAN", transaction_id: "TXN_PLAN_CLEAN" }
        })
      };
    }
    return { ok: true, status: 200, text: async () => JSON.stringify({ status: "pending" }) };
  };

  const { db, service, setNow } = setupHarness(startNow, fetchMock);
  currentNowRef = setNow;
  dbRef = db;
  await seedAlice(db);

  // Create regular order -> pending_plan_locks/alice_weekly exists; verify PAID -> lock cleaned up
  const okOrder = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    okOrder
  );
  assert.equal(okOrder.statusCode, 200);
  assert.equal((await db.collection("pending_plan_locks").doc("alice_weekly").get()).exists, true);

  verifyPaid = true;
  const paidRes = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: "fg_PAID_CLEAN" } },
    paidRes
  );
  assert.equal(paidRes.statusCode, 200);
  assert.equal(paidRes.body.status, "PAID");
  assert.equal((await db.collection("pending_plan_locks").doc("alice_weekly").get()).exists, false);

  // Missing locked order doc fails closed with 409
  await db.collection("pending_plan_locks").doc("alice_monthly").set({
    uid: "alice",
    planId: "monthly",
    orderId: "fg_MISSING_DOC",
    nonce: "nonce_x",
    expiresAtMs: startNow + 60_000
  });
  const missingLockOrder = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    missingLockOrder
  );
  assert.equal(missingLockOrder.statusCode, 409);

  // Stale lock after slow gateway call drops duplicate order and logs security event
  await db.collection("pending_plan_locks").doc("alice_monthly").delete();
  expireLockDuringCreate = true;
  const staleRes = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    staleRes
  );
  assert.equal(staleRes.statusCode, 409);
  assert.equal((await db.collection("payment_orders").doc("fg_STALE_DROP").get()).exists, false);
  const events = await db.collection("payment_security_events").get();
  assert.equal(events.docs.some((d) => d.data().type === "STALE_LOCK_ORDER_DROPPED"), true);

  // Unsupported method on checkMySubscription -> 405
  const methodRes = makeRes();
  await service.handleCheckMySubscription(
    { method: "DELETE", headers: { authorization: "Bearer alice_token" }, body: {} },
    methodRes
  );
  assert.equal(methodRes.statusCode, 405);

  // Invalid TRIAL_ELIGIBILITY_CUTOFF_ISO (NaN) fails closed with 503
  const badCutoff = setupHarness(startNow, fetchMock, { trialCutoffMs: Number.NaN });
  await seedAlice(badCutoff.db);
  const badCutoffRes = makeRes();
  await badCutoff.service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "trial_1day" } },
    badCutoffRes
  );
  assert.equal(badCutoffRes.statusCode, 503);
});

test("Pending order expiration, PROCESSING protection, pre-lock healing, EXPIRED fulfillment block, and concurrent create guard", async () => {
  const startNow = 1_700_000_000_000;
  let seq = 0;
  const verifyMap = new Map();
  const fetchMock = async (url, opts) => {
    const s = String(url);
    if (s.includes("create-order")) {
      const payload = JSON.parse(opts.body);
      seq += 1;
      const oid = `fg_fn_${seq}`;
      verifyMap.set(oid, { status: "pending" });
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          status: "success",
          data: {
            order_id: oid,
            payable_amount: String(payload.amount),
            qr_url: `https://famgateway.in/qr/${oid}`,
            upi_intent: `upi://pay?pa=merchant@upi&am=${payload.amount}`
          }
        })
      };
    }
    const oid = new URL(s).searchParams.get("order_id");
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify(verifyMap.get(oid) || { status: "pending" })
    };
  };

  const { db, service, setNow } = setupHarness(startNow, fetchMock, { orderExpiryMs: 10 * 60 * 1000 });
  await seedAlice(db);

  // 1. Weekly order stays PENDING and does NOT block Monthly order
  const w1 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    w1
  );
  assert.equal(w1.statusCode, 200);
  const w1Id = w1.body.order.orderId;
  assert.equal(w1.body.order.expiresAtMs, startNow + 10 * 60 * 1000);

  const m1 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    m1
  );
  assert.equal(m1.statusCode, 200);
  const m1Id = m1.body.order.orderId;

  // 2. Concurrent requests for weekly get 409 with status + existing order payload
  const [c1, c2] = [makeRes(), makeRes()];
  await Promise.all([
    service.handleCreateFamOrder(
      { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
      c1
    ),
    service.handleCreateFamOrder(
      { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
      c2
    )
  ]);
  assert.equal(c1.statusCode, 409);
  assert.equal(c2.statusCode, 409);
  assert.equal(c1.body.status, "PENDING");
  assert.equal(c1.body.orderId, w1Id);

  // 3. Past configurable 10m expiry: Cron protects PROCESSING m1 and expires unpaid w1
  verifyMap.set(m1Id, { status: "processing" });
  setNow(startNow + 11 * 60 * 1000);
  const cronStats = await service.runExpireSubscriptions();
  assert.equal(cronStats.expiredOrders, 1);
  assert.equal(cronStats.processingOrders, 1);
  assert.equal((await db.collection("payment_orders").doc(w1Id).get()).data().status, "EXPIRED");
  assert.equal((await db.collection("payment_orders").doc(m1Id).get()).data().status, "PROCESSING");

  // 4. EXPIRED order cannot be fulfilled via webhook
  const expHook = { event: "payment.success", order_id: w1Id, amount: "49.00", utr: "UTR_EXP_FN" };
  const signedExp = signWebhook(expHook);
  const expRes = makeRes();
  await service.handleFamgatewayWebhook(
    { method: "POST", headers: { "x-famgateway-signature": signedExp.sig }, rawBody: signedExp.rawBody, body: expHook },
    expRes
  );
  assert.equal(expRes.statusCode, 409);
  assert.equal(expRes.body.status, "order_expired");

  // 5. Retrying Weekly succeeds after expiration
  const w2 = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    w2
  );
  assert.equal(w2.statusCode, 200);
  assert.notEqual(w2.body.order.orderId, w1Id);

  // 6. Delayed payment on PROCESSING m1 succeeds and activates Premium
  verifyMap.set(m1Id, { status: "success", data: { amount: "99.00", utr: "UTR_DELAYED_FN" } });
  const vProc = makeRes();
  await service.handleVerifyFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: m1Id } },
    vProc
  );
  assert.equal(vProc.statusCode, 200);
  assert.equal(vProc.body.status, "PAID");
  assert.equal(vProc.body.message, "Payment successfully verified.");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, true);
});

test("Wrapped FamGateway {status:'success', data:{status:'pending'}} never misclassifies as PAID and self-heals stale order", async () => {
  const startNow = 1_700_000_000_000;
  const fetchMock = async (url) => {
    if (String(url).includes("verify-order.php")) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({ status: "success", data: { status: "pending" } })
      };
    }
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        status: "success",
        data: {
          order_id: "fg_wrap_new_49",
          payable_amount: "49.02",
          qr_url: "https://famgateway.in/qr/fg_wrap_new_49",
          checkout_url: "https://famgateway.in/pay/fg_wrap_new_49",
          upi_id: "merchant@upi",
          upi_intent: "upi://pay?pa=merchant@upi&am=49.02"
        }
      })
    };
  };

  const { db, service } = setupHarness(startNow, fetchMock, { orderExpiryMs: 15 * 60 * 1000 });
  await seedAlice(db);
  await db.collection("payment_orders").doc("fg_wrap_old_49").set({
    orderId: "fg_wrap_old_49",
    uid: "alice",
    planId: "weekly",
    planName: "Weekly Premium",
    tier: "PREMIUM_WEEKLY",
    amountInr: 49,
    payableAmountInr: 49.01,
    durationDays: 7,
    status: "PENDING"
  });
  await db.collection("pending_plan_locks").doc("alice_weekly").set({
    uid: "alice",
    planId: "weekly",
    orderId: "fg_wrap_old_49",
    nonce: "old_nonce",
    status: "PENDING",
    expiresAtMs: startNow + 600_000
  });

  const retryRes = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "weekly" } },
    retryRes
  );
  assert.equal(retryRes.statusCode, 200);
  assert.equal(retryRes.body.order.orderId, "fg_wrap_new_49");
  assert.equal((await db.collection("payment_orders").doc("fg_wrap_old_49").get()).data().status, "EXPIRED");
});

test("FamGateway HTTP 408 expired response unblocks checkout and non-2xx responses never mark PAID or blindly FAIL", async () => {
  const startNow = 1_700_000_000_000;
  const responses = new Map([
    ["fg_2XD89HY5", { status: 408, body: { status: "expired", message: "Order expired" } }],
    ["fg_400_FAILED", { status: 400, body: { status: "failed", message: "Declined" } }],
    ["fg_400_ERROR", { status: 400, body: { status: "error", message: "Bad request" } }],
    ["fg_401_UNAUTH", { status: 401, body: { status: "unauthorized", message: "Missing api_key" } }],
    ["fg_500_ERR", { status: 500, body: { status: "expired", message: "Server error" } }],
    ["fg_408_FAKE_PAID", { status: 408, body: { status: "success", data: { status: "success", amount: "99.00", utr: "UTR_FAKE" } } }]
  ]);
  const fetchMock = async (url) => {
    const s = String(url);
    if (s.includes("verify-order.php")) {
      const oid = new URL(s).searchParams.get("order_id");
      const mock = responses.get(oid) || { status: 200, body: { status: "pending" } };
      return { ok: mock.status >= 200 && mock.status < 300, status: mock.status, text: async () => JSON.stringify(mock.body) };
    }
    return {
      ok: true,
      status: 200,
      text: async () => JSON.stringify({
        status: "success",
        data: {
          order_id: "fg_monthly_retry_ok",
          payable_amount: "99.00",
          qr_url: "https://famgateway.in/qr/fg_monthly_retry_ok",
          checkout_url: "https://famgateway.in/pay/fg_monthly_retry_ok",
          upi_id: "merchant@upi",
          upi_intent: "upi://pay?pa=merchant@upi&am=99.00"
        }
      })
    };
  };

  const { db, service } = setupHarness(startNow, fetchMock, { orderExpiryMs: 15 * 60 * 1000 });
  await seedAlice(db);
  await db.collection("payment_orders").doc("fg_2XD89HY5").set({
    orderId: "fg_2XD89HY5", uid: "alice", planId: "monthly", planName: "Monthly Premium",
    tier: "PREMIUM_MONTHLY", amountInr: 99, payableAmountInr: 99, durationDays: 30,
    status: "PENDING", expiresAtMs: startNow - 60_000
  });
  await db.collection("pending_plan_locks").doc("alice_monthly").set({
    uid: "alice", planId: "monthly", orderId: "fg_2XD89HY5", nonce: "n1",
    status: "PENDING", expiresAtMs: startNow - 60_000
  });
  for (const oid of ["fg_400_FAILED", "fg_400_ERROR", "fg_401_UNAUTH", "fg_500_ERR", "fg_408_FAKE_PAID"]) {
    await db.collection("payment_orders").doc(oid).set({
      orderId: oid, uid: "alice", planId: "weekly", planName: "Weekly Premium",
      tier: "PREMIUM_WEEKLY", amountInr: 49, payableAmountInr: 49, durationDays: 7,
      status: "PENDING", expiresAtMs: startNow + 600_000
    });
  }

  const createRes = makeRes();
  await service.handleCreateFamOrder(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { planId: "monthly" } },
    createRes
  );
  assert.equal(createRes.statusCode, 200);
  assert.equal(createRes.body.order.orderId, "fg_monthly_retry_ok");
  assert.equal((await db.collection("payment_orders").doc("fg_2XD89HY5").get()).data().status, "EXPIRED");

  for (const [oid, expected] of [
    ["fg_400_FAILED", "FAILED"],
    ["fg_400_ERROR", "PENDING"],
    ["fg_401_UNAUTH", "PENDING"],
    ["fg_500_ERR", "PENDING"],
    ["fg_408_FAKE_PAID", "PENDING"]
  ]) {
    const r = makeRes();
    await service.handleVerifyFamOrder(
      { method: "POST", headers: { authorization: "Bearer alice_token" }, body: { orderId: oid } },
      r
    );
    assert.equal(r.statusCode, 200);
    assert.equal(r.body.status, expected);
    assert.equal((await db.collection("payment_orders").doc(oid).get()).data().status, expected);
  }
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);
});



