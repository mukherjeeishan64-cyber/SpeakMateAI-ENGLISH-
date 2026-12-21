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
      const tx = {
        get: (target) => target.get(),
        set: (ref, data, opts) => ref.set(data, opts),
        update: (ref, data) => ref.update(data),
        delete: (ref) => ref.delete()
      };
      return await fn(tx);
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

function setupHarness(initialNowMs = 1_700_000_000_000, fetchImpl = null) {
  let currentNow = initialNowMs;
  const db = createFakeFirestore();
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
    getApiKey: () => TEST_API_KEY,
    getWebhookUrl: () => "https://example.test/famgatewayWebhook",
    getAllowedOrigins: () => new Set(["https://gen-lang-client-0077075850.web.app"]),
    primaryAdminEmail: ADMIN_EMAIL,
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
    subscriptionTier: "FREE"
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
        data: { amount: "599.00", utr: "UTR222222", transaction_id: "TXN_2", sender_name: "Alice" }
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

test("expired subscriptions automatically downgrade to FREE on checkMySubscription", async () => {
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

  // Advance past expiry -> downgrades to FREE
  setNow(getNow() + 5000);
  const expRes = makeRes();
  await service.handleCheckMySubscription(
    { method: "POST", headers: { authorization: "Bearer alice_token" }, body: {} },
    expRes
  );
  assert.equal(expRes.body.premiumActive, false);
  assert.equal(expRes.body.subscriptionTier, "FREE");
  assert.equal((await db.collection("users").doc("alice").get()).data().premiumActive, false);
});

test("admin plan management blocks deactivating/deleting last active plan and rejects inactive purchases", async () => {
  const { db, service } = setupHarness();
  await seedAlice(db);

  // Seed default plans as admin
  const seedRes = makeRes();
  await service.handleAdminManagePlan(
    { method: "POST", headers: { authorization: "Bearer admin_token" }, body: { action: "seed" } },
    seedRes
  );
  assert.equal(seedRes.body.seededCount, 3);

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
