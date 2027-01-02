import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";

import {
  DAY_MS,
  INACTIVE_TIER,
  MAX_PAYABLE_OFFSET_PAISE,
  TRIAL_TIER,
  buildDefaultPlans,
  canChangePlanAvailability,
  computeStackedExpiry,
  evaluateTrialEligibility,
  isSubscriptionCurrentlyActive,
  normalizeFamGatewayStatus,
  toPaise,
  validateOrderAmount,
  validatePayableIncrement,
  validatePlanInput,
  validateReportedPaymentAmount,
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

test("Order amount validation matches paise-exact INR amounts and rejects tampering and malformed values", () => {
  assert.equal(validateOrderAmount(49, "49.00"), true);
  assert.equal(validateOrderAmount(99, 99), true);
  assert.equal(validateOrderAmount(799, "799.0"), true);
  assert.equal(validateOrderAmount(99, "99.03"), false);
  assert.equal(validateOrderAmount(99, "98.99"), false);
  assert.equal(validateOrderAmount(99, "0"), false);
  assert.equal(validateOrderAmount(799, "-799"), false);
  assert.equal(validateOrderAmount(49, "abc"), false);

  // Strict parsing rejects scientific notation, >2 decimals, currency suffixes, booleans, empty strings
  for (const bad of ["99.004", "9.9e1", "1e2", "99.00INR", "NaN", "Infinity", "+99", "1,000", ".99", "99.", "", null, undefined, true, {}]) {
    assert.equal(toPaise(bad), null, `Expected toPaise(${String(bad)}) to be null`);
  }
  assert.equal(toPaise("99.03"), 9903);
  assert.equal(toPaise(99.03), 9903);
});

test("validatePayableIncrement enforces 0..99 paise bounds above original plan price", () => {
  assert.deepEqual(validatePayableIncrement(99, undefined), {
    valid: true,
    provided: false,
    basePaise: 9900,
    payablePaise: 9900,
    offsetPaise: 0,
    payableAmountInr: 99
  });
  assert.equal(validatePayableIncrement(99, "99.03").payableAmountInr, 99.03);
  assert.equal(validatePayableIncrement(99, "99.03").offsetPaise, 3);
  assert.equal(validatePayableIncrement(99, "99.99").valid, true);
  assert.equal(validatePayableIncrement(99, "99.99").offsetPaise, 99);

  // Rejects increment above 99 paise, below base, or malformed
  assert.equal(validatePayableIncrement(99, "100.00").valid, false);
  assert.equal(validatePayableIncrement(99, "100.00").reason, "payable_increment_exceeded");
  assert.equal(validatePayableIncrement(99, "98.99").valid, false);
  assert.equal(validatePayableIncrement(99, "98.99").reason, "payable_below_base");
  assert.equal(validatePayableIncrement(99, "99.005").valid, false);
  assert.equal(validatePayableIncrement(99, "9.9e1").valid, false);
});

test("validateReportedPaymentAmount handles incremental payable amounts, empty-string fallback, and conflicts", () => {
  const order = { amountInr: 99, payableAmountInr: 99.03 };

  // Valid representations
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.03" }).paidAmountInr, 99.03);
  assert.equal(validateReportedPaymentAmount(order, { payable_amount: "99.03" }).paidAmountInr, 99.03);
  assert.equal(validateReportedPaymentAmount(order, { amount: "", payable_amount: "99.03" }).paidAmountInr, 99.03);
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.00", payable_amount: "99.03" }).paidAmountInr, 99.03);
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.03", payable_amount: "99.03" }).paidAmountInr, 99.03);

  // Underpayment & overpayment rejected
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.00" }).valid, false);
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.02" }).valid, false);
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.04" }).valid, false);
  assert.equal(validateReportedPaymentAmount(order, { payable_amount: "99.04" }).valid, false);

  // Conflicting amount vs payable_amount rejected
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.00", payable_amount: "99.05" }).reason, "conflicting_amount_fields");
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.05", payable_amount: "99.03" }).reason, "conflicting_amount_fields");
  assert.equal(validateReportedPaymentAmount({ amountInr: 99, payableAmountInr: 99 }, { amount: "99.00", payable_amount: "99.05" }).reason, "conflicting_amount_fields");

  // Missing & malformed rejected
  assert.equal(validateReportedPaymentAmount(order, {}).reason, "missing_amount");
  assert.equal(validateReportedPaymentAmount(order, { amount: "99.034" }).reason, "malformed_amount");
  assert.equal(validateReportedPaymentAmount(order, { payable_amount: "9.903e1" }).reason, "malformed_payable_amount");

  // Tampered stored payableAmountInr beyond 99 paise rejected
  assert.equal(MAX_PAYABLE_OFFSET_PAISE, 99);
  assert.equal(validateReportedPaymentAmount({ amountInr: 99, payableAmountInr: 105 }, { amount: "105.00" }).reason, "invalid_order_payable_amount");

  // Legacy order without payableAmountInr falls back cleanly to original amountInr
  const legacyOrder = { amountInr: 99 };
  assert.equal(validateReportedPaymentAmount(legacyOrder, { amount: "99.00" }).valid, true);
  assert.equal(validateReportedPaymentAmount(legacyOrder, { amount: "99.00" }).paidAmountInr, 99);
  assert.equal(validateReportedPaymentAmount(legacyOrder, { amount: "99.03" }).reason, "amount_mismatch");
  assert.equal(validateReportedPaymentAmount(legacyOrder, { amount: "99.00", payable_amount: "99.03" }).reason, "conflicting_amount_fields");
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

test("Subscription active check respects expiration timestamp and tier", () => {
  const now = 1_700_000_000_000;
  assert.equal(isSubscriptionCurrentlyActive(true, now + 60_000, now, "PREMIUM_MONTHLY"), true);
  assert.equal(isSubscriptionCurrentlyActive(true, now + 60_000, now, TRIAL_TIER), true);
  assert.equal(isSubscriptionCurrentlyActive(true, now + 60_000, now, "FREE"), false);
  assert.equal(isSubscriptionCurrentlyActive(true, now + 60_000, now, INACTIVE_TIER), false);
  assert.equal(isSubscriptionCurrentlyActive(true, now - 1, now), false);
  assert.equal(isSubscriptionCurrentlyActive(false, now + 60_000, now), false);
  assert.equal(isSubscriptionCurrentlyActive(true, null, now), false);
});

test("Mandatory rule: blocks deactivating or deleting the last active regular Premium plan even if trial is active", () => {
  const plans = buildDefaultPlans();
  // Deactivating one regular plan when 3 regular plans are active is allowed
  assert.equal(canChangePlanAvailability(plans, "weekly", false, false).allowed, true);
  // Deactivating the trial plan is always allowed
  assert.equal(canChangePlanAvailability(plans, "trial_1day", false, false).allowed, true);

  // Only one regular active plan remaining (+ active trial does NOT count as regular)
  const singleRegularActive = plans.map((p) => ({
    ...p,
    active: p.planId === "monthly" || p.planId === "trial_1day"
  }));
  assert.equal(canChangePlanAvailability(singleRegularActive, "monthly", false, false).allowed, false);
  assert.equal(canChangePlanAvailability(singleRegularActive, "monthly", false, true).allowed, false);
  // Deleting an inactive plan or trial plan is still allowed
  assert.equal(canChangePlanAvailability(singleRegularActive, "weekly", false, true).allowed, true);
  assert.equal(canChangePlanAvailability(singleRegularActive, "trial_1day", false, true).allowed, true);
});

test("Default plans match ₹1 Trial, ₹49 Weekly, ₹99 Monthly, ₹799 Yearly", () => {
  const plans = buildDefaultPlans();
  assert.equal(plans.length, 4);
  assert.deepEqual(
    plans.map((p) => [p.planId, p.priceInr, p.durationDays, p.tier]),
    [
      ["trial_1day", 1, 1, "TRIAL_1DAY"],
      ["weekly", 49, 7, "PREMIUM_WEEKLY"],
      ["monthly", 99, 30, "PREMIUM_MONTHLY"],
      ["yearly", 799, 365, "PREMIUM_YEARLY"]
    ]
  );
});

test("evaluateTrialEligibility enforces new-account cutoff, single claim, and zero paid history", () => {
  const cutoff = Date.parse("2026-12-22T06:00:00Z");
  assert.deepEqual(
    evaluateTrialEligibility({
      authCreatedAtMs: cutoff + 1000,
      cutoffMs: cutoff,
      hasTrialClaim: false,
      hasPriorPaidOrder: false,
      hasPriorTransaction: false,
      hasPriorSubscription: false
    }),
    { eligible: true, reason: null }
  );
  assert.equal(
    evaluateTrialEligibility({ authCreatedAtMs: cutoff + 1000, cutoffMs: cutoff, hasTrialClaim: true }).reason,
    "trial_already_used"
  );
  assert.equal(
    evaluateTrialEligibility({ authCreatedAtMs: cutoff + 1000, cutoffMs: cutoff, hasPriorPaidOrder: true }).reason,
    "existing_paid_history"
  );
  assert.equal(
    evaluateTrialEligibility({ authCreatedAtMs: cutoff + 1000, cutoffMs: cutoff, hasPriorTransaction: true }).reason,
    "existing_paid_history"
  );
  assert.equal(
    evaluateTrialEligibility({ authCreatedAtMs: cutoff + 1000, cutoffMs: cutoff, hasPriorSubscription: true }).reason,
    "existing_paid_history"
  );
  assert.equal(
    evaluateTrialEligibility({ authCreatedAtMs: cutoff - 1000, cutoffMs: cutoff }).reason,
    "not_new_account"
  );
  assert.equal(
    evaluateTrialEligibility({ authCreatedAtMs: null, cutoffMs: cutoff }).reason,
    "not_new_account"
  );
});

test("FamGateway status normalization covers success, pending, expired, failed", () => {
  assert.equal(normalizeFamGatewayStatus({ status: "success" }), "PAID");
  assert.equal(normalizeFamGatewayStatus({ event: "payment.success" }), "PAID");
  assert.equal(normalizeFamGatewayStatus({ data: { status: "completed" } }), "PAID");
  assert.equal(normalizeFamGatewayStatus({ status: "success", data: { status: "pending" } }), "PENDING");
  assert.equal(normalizeFamGatewayStatus({ status: "success", data: { status: "processing" } }), "PROCESSING");
  assert.equal(normalizeFamGatewayStatus({ status: "success", data: { status: "expired" } }), "EXPIRED");
  assert.equal(normalizeFamGatewayStatus({ status: "success", data: { status: "failed" } }), "FAILED");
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
  const validTrial = validatePlanInput({
    planId: "trial_1day",
    name: "One-Day Trial",
    tier: "TRIAL_1DAY",
    priceInr: 1,
    durationDays: 1,
    benefits: ["Full access for 24 hours"]
  });
  assert.equal(validTrial.tier, "TRIAL_1DAY");
  assert.equal(validTrial.durationDays, 1);
  assert.throws(() => validatePlanInput({ planId: "bad_trial", name: "Trial", tier: "TRIAL_1DAY", priceInr: 1, durationDays: 3 }));
  assert.throws(() => validatePlanInput({ planId: "none_plan", name: "None", tier: "NONE", priceInr: 1, durationDays: 1 }));
  assert.throws(() => validatePlanInput({ planId: "bad id!", name: "X", tier: "FREE", priceInr: 0, durationDays: 0 }));
});
