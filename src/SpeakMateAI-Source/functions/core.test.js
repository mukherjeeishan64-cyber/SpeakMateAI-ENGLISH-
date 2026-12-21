import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";

import {
  DAY_MS,
  buildDefaultPlans,
  canChangePlanAvailability,
  computeStackedExpiry,
  isSubscriptionCurrentlyActive,
  normalizeFamGatewayStatus,
  validateOrderAmount,
  validatePlanInput,
  verifyWebhookSignature
} from "./core.js";

const TEST_SECRET = "test_merchant_secret_placeholder_value";

test("HMAC-SHA256 webhook verification accepts valid raw body signature", () => {
  const rawBody = Buffer.from(JSON.stringify({ event: "payment.success", order_id: "fg_TEST1234", amount: "99.00" }));
  const sig = crypto.createHmac("sha256", TEST_SECRET).update(rawBody).digest("hex");
  assert.equal(verifyWebhookSignature(rawBody, sig, TEST_SECRET), true);
});

test("HMAC-SHA256 webhook verification rejects tampered body, wrong secret, missing or malformed signature", () => {
  const rawBody = Buffer.from(JSON.stringify({ event: "payment.success", order_id: "fg_TEST1234", amount: "99.00" }));
  const tampered = Buffer.from(JSON.stringify({ event: "payment.success", order_id: "fg_TEST1234", amount: "1.00" }));
  const validSig = crypto.createHmac("sha256", TEST_SECRET).update(rawBody).digest("hex");

  assert.equal(verifyWebhookSignature(tampered, validSig, TEST_SECRET), false);
  assert.equal(verifyWebhookSignature(rawBody, validSig, "wrong_secret"), false);
  assert.equal(verifyWebhookSignature(rawBody, "", TEST_SECRET), false);
  assert.equal(verifyWebhookSignature(rawBody, "not-a-hex-sig", TEST_SECRET), false);
  assert.equal(verifyWebhookSignature(rawBody, validSig.slice(0, 32), TEST_SECRET), false);
});

test("Order amount validation matches paise-exact INR amounts and rejects tampering", () => {
  assert.equal(validateOrderAmount(49, "49.00"), true);
  assert.equal(validateOrderAmount(99, 99), true);
  assert.equal(validateOrderAmount(599, "599.0"), true);
  assert.equal(validateOrderAmount(99, "98.99"), false);
  assert.equal(validateOrderAmount(99, "0"), false);
  assert.equal(validateOrderAmount(599, "-599"), false);
  assert.equal(validateOrderAmount(49, "abc"), false);
});

test("Renewal stacking extends active subscription without losing remaining days", () => {
  const now = 1_700_000_000_000;
  const activeExpiry = now + 5 * DAY_MS;
  assert.equal(computeStackedExpiry(activeExpiry, 30, now), activeExpiry + 30 * DAY_MS);

  // Expired subscription restarts from now
  const expiredExpiry = now - 2 * DAY_MS;
  assert.equal(computeStackedExpiry(expiredExpiry, 7, now), now + 7 * DAY_MS);
  assert.equal(computeStackedExpiry(null, 365, now), now + 365 * DAY_MS);
});

test("Subscription active check respects expiration timestamp", () => {
  const now = 1_700_000_000_000;
  assert.equal(isSubscriptionCurrentlyActive(true, now + 60_000, now), true);
  assert.equal(isSubscriptionCurrentlyActive(true, now - 1, now), false);
  assert.equal(isSubscriptionCurrentlyActive(false, now + 60_000, now), false);
  assert.equal(isSubscriptionCurrentlyActive(true, null, now), false);
});

test("Mandatory rule: blocks deactivating or deleting the last active Premium plan", () => {
  const plans = buildDefaultPlans();
  // Deactivating one when 3 are active is allowed
  assert.equal(canChangePlanAvailability(plans, "weekly", false, false).allowed, true);

  // Only one active plan remaining
  const singleActive = [
    { ...plans[0], active: false },
    { ...plans[1], active: true },
    { ...plans[2], active: false }
  ];
  assert.equal(canChangePlanAvailability(singleActive, "monthly", false, false).allowed, false);
  assert.equal(canChangePlanAvailability(singleActive, "monthly", false, true).allowed, false);
  // Deleting an inactive plan is still allowed
  assert.equal(canChangePlanAvailability(singleActive, "weekly", false, true).allowed, true);
});

test("Default plans match ₹49 Weekly, ₹99 Monthly, ₹599 Yearly", () => {
  const plans = buildDefaultPlans();
  assert.equal(plans.length, 3);
  assert.deepEqual(
    plans.map((p) => [p.planId, p.priceInr, p.durationDays, p.tier]),
    [
      ["weekly", 49, 7, "PREMIUM_WEEKLY"],
      ["monthly", 99, 30, "PREMIUM_MONTHLY"],
      ["yearly", 599, 365, "PREMIUM_YEARLY"]
    ]
  );
});

test("FamGateway status normalization covers success, pending, expired, failed", () => {
  assert.equal(normalizeFamGatewayStatus({ status: "success" }), "PAID");
  assert.equal(normalizeFamGatewayStatus({ event: "payment.success" }), "PAID");
  assert.equal(normalizeFamGatewayStatus({ data: { status: "completed" } }), "PAID");
  assert.equal(normalizeFamGatewayStatus({ status: "pending" }), "PENDING");
  assert.equal(normalizeFamGatewayStatus({ status: "expired" }), "EXPIRED");
  assert.equal(normalizeFamGatewayStatus({ status: "failed" }), "FAILED");
});

test("Plan input validator enforces price, duration, and tier bounds", () => {
  const valid = validatePlanInput({
    planId: "monthly",
    name: "Monthly Premium",
    tier: "PREMIUM_MONTHLY",
    priceInr: 99,
    durationDays: 30,
    benefits: ["Ad-free", "Unlimited AI"]
  });
  assert.equal(valid.priceInr, 99);
  assert.equal(valid.active, true);
  assert.throws(() => validatePlanInput({ planId: "bad id!", name: "X", tier: "FREE", priceInr: 0, durationDays: 0 }));
});
