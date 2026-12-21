import crypto from "node:crypto";

export const VALID_TIERS = new Set([
  "FREE",
  "PREMIUM_WEEKLY",
  "PREMIUM_MONTHLY",
  "PREMIUM_YEARLY"
]);

export const DAY_MS = 24 * 60 * 60 * 1000;

/**
 * Default SpeakMate AI Premium plans seeded if /subscription_plans is empty.
 * Admin can customize prices, benefits, and availability — at least ONE plan
 * must always remain active.
 */
export function buildDefaultPlans() {
  return [
    {
      planId: "weekly",
      name: "Weekly Premium",
      tier: "PREMIUM_WEEKLY",
      priceInr: 49,
      durationDays: 7,
      badge: "Starter",
      description: "Full SpeakMate AI Premium access for 7 days.",
      benefits: [
        "Unlimited AI speaking conversations (fair-use)",
        "Advanced grammar correction",
        "Detailed pronunciation feedback",
        "CEFR progress tracking",
        "Ad-free experience",
        "Priority AI response",
        "All 120+ lessons unlocked"
      ],
      fairUseDailyAiLimit: 200,
      sortOrder: 1,
      active: true
    },
    {
      planId: "monthly",
      name: "Monthly Premium",
      tier: "PREMIUM_MONTHLY",
      priceInr: 99,
      durationDays: 30,
      badge: "Popular",
      description: "Best balance for daily speaking fluency over 30 days.",
      benefits: [
        "Unlimited AI speaking conversations (fair-use)",
        "Advanced grammar correction",
        "Detailed pronunciation feedback",
        "CEFR progress tracking",
        "Ad-free experience",
        "Priority AI response",
        "All 120+ lessons unlocked"
      ],
      fairUseDailyAiLimit: 250,
      sortOrder: 2,
      active: true
    },
    {
      planId: "yearly",
      name: "Yearly Premium",
      tier: "PREMIUM_YEARLY",
      priceInr: 599,
      durationDays: 365,
      badge: "Best Value",
      description: "Complete year of fluent English & Bengali AI coaching.",
      benefits: [
        "Unlimited AI speaking conversations (fair-use)",
        "Advanced grammar correction",
        "Detailed pronunciation feedback",
        "CEFR progress tracking",
        "Ad-free experience",
        "Priority AI response",
        "All 120+ lessons unlocked"
      ],
      fairUseDailyAiLimit: 300,
      sortOrder: 3,
      active: true
    }
  ];
}

/**
 * Verifies FamGateway X-FamGateway-Signature using timing-safe HMAC-SHA256
 * over the exact raw POST body bytes and the merchant API key.
 */
export function verifyWebhookSignature(rawBody, signatureHeader, apiKey) {
  if (!rawBody || !signatureHeader || !apiKey) return false;
  const sigHex = String(signatureHeader).trim().toLowerCase();
  if (!/^[a-f0-9]{64}$/.test(sigHex)) return false;

  const bodyBuf = Buffer.isBuffer(rawBody) ? rawBody : Buffer.from(String(rawBody), "utf8");
  const expectedHex = crypto
    .createHmac("sha256", String(apiKey))
    .update(bodyBuf)
    .digest("hex");

  const actualBuf = Buffer.from(sigHex, "hex");
  const expectedBuf = Buffer.from(expectedHex, "hex");
  if (actualBuf.length !== expectedBuf.length) return false;
  return crypto.timingSafeEqual(actualBuf, expectedBuf);
}

/**
 * UNVERIFIED DEFENSIVE LIMIT — NOT an official FamGateway specification.
 * Official famgateway.in docs mention minor micro-paisa adjustments (e.g., +₹0.01)
 * via Concurrency Engine 2.0, without specifying a maximum offset cap.
 * Kept fail-closed at +99 paise until a higher bound is confirmed by provider docs
 * or live payload evidence.
 */
export const MAX_PAYABLE_OFFSET_PAISE = 99;

const STRICT_INR_PATTERN = /^\d+(?:\.\d{1,2})?$/;

function isAmountPresent(value) {
  if (value === undefined || value === null) return false;
  if (typeof value === "string") return value.trim().length > 0;
  return true;
}

/**
 * Strictly converts INR numeric/string values to exact integer paise.
 * Rejects malformed strings, scientific notation, negatives, zero,
 * booleans/objects, and values with more than two decimal places.
 */
export function toPaise(amount) {
  if (amount === undefined || amount === null) return null;
  if (typeof amount !== "number" && typeof amount !== "string") return null;

  let raw;
  if (typeof amount === "number") {
    if (!Number.isFinite(amount) || amount <= 0) return null;
    raw = String(amount);
  } else {
    raw = amount.trim();
  }

  if (!raw || !STRICT_INR_PATTERN.test(raw)) return null;

  const [rupeesPart, paisePart = ""] = raw.split(".");
  const rupees = Number(rupeesPart);
  const paise = Number(paisePart.padEnd(2, "0"));
  if (!Number.isSafeInteger(rupees) || !Number.isSafeInteger(paise)) return null;

  const totalPaise = rupees * 100 + paise;
  if (!Number.isSafeInteger(totalPaise) || totalPaise <= 0) return null;
  return totalPaise;
}

export function validateOrderAmount(expectedPriceInr, receivedAmount) {
  const expected = toPaise(expectedPriceInr);
  const received = toPaise(receivedAmount);
  if (expected === null || received === null) return false;
  return expected === received;
}

/**
 * Validates FamGateway's assigned payable_amount against the original plan price.
 * Allows only 0..maxOffsetPaise (default: 99 paise) above the base price.
 */
export function validatePayableIncrement(
  basePriceInr,
  payableAmount,
  maxOffsetPaise = MAX_PAYABLE_OFFSET_PAISE
) {
  const basePaise = toPaise(basePriceInr);
  if (basePaise === null) {
    return { valid: false, reason: "invalid_base_amount" };
  }
  if (!isAmountPresent(payableAmount)) {
    return {
      valid: true,
      provided: false,
      basePaise,
      payablePaise: basePaise,
      offsetPaise: 0,
      payableAmountInr: basePaise / 100
    };
  }
  const payablePaise = toPaise(payableAmount);
  if (payablePaise === null) {
    return { valid: false, reason: "malformed_payable_amount" };
  }
  if (payablePaise < basePaise) {
    return { valid: false, reason: "payable_below_base" };
  }
  const offsetPaise = payablePaise - basePaise;
  if (offsetPaise > maxOffsetPaise) {
    return { valid: false, reason: "payable_increment_exceeded" };
  }
  return {
    valid: true,
    provided: true,
    basePaise,
    payablePaise,
    offsetPaise,
    payableAmountInr: payablePaise / 100
  };
}

/**
 * Consistently validates reported payment amount fields (amount and/or payable_amount)
 * from both FamGateway webhooks and verify-order responses against the stored order.
 * Rejects missing, malformed, underpaid, overpaid, and conflicting amount fields.
 */
export function validateReportedPaymentAmount(
  order,
  { amount, payable_amount: payableAmount } = {},
  maxOffsetPaise = MAX_PAYABLE_OFFSET_PAISE
) {
  const basePaise = toPaise(order?.amountInr);
  if (basePaise === null) {
    return {
      valid: false,
      reason: "invalid_order_amount",
      expectedPayableInr: null,
      paidAmountInr: null,
      rawReceived: ""
    };
  }

  const hasStoredPayable = isAmountPresent(order?.payableAmountInr);
  const expectedPayablePaise = hasStoredPayable ? toPaise(order.payableAmountInr) : basePaise;
  if (
    expectedPayablePaise === null ||
    expectedPayablePaise < basePaise ||
    expectedPayablePaise - basePaise > maxOffsetPaise
  ) {
    return {
      valid: false,
      reason: "invalid_order_payable_amount",
      expectedPayableInr: null,
      paidAmountInr: null,
      rawReceived: ""
    };
  }

  const expectedPayableInr = expectedPayablePaise / 100;
  const hasAmount = isAmountPresent(amount);
  const hasPayable = isAmountPresent(payableAmount);

  const formatRaw = () => {
    const parts = [];
    if (hasAmount) parts.push(`amount=${String(amount).trim()}`);
    if (hasPayable) parts.push(`payable_amount=${String(payableAmount).trim()}`);
    return parts.join(", ");
  };

  if (!hasAmount && !hasPayable) {
    return {
      valid: false,
      reason: "missing_amount",
      expectedPayableInr,
      paidAmountInr: null,
      rawReceived: ""
    };
  }

  const amountPaise = hasAmount ? toPaise(amount) : null;
  const payablePaise = hasPayable ? toPaise(payableAmount) : null;

  if (hasAmount && amountPaise === null) {
    return {
      valid: false,
      reason: "malformed_amount",
      expectedPayableInr,
      paidAmountInr: null,
      rawReceived: formatRaw()
    };
  }
  if (hasPayable && payablePaise === null) {
    return {
      valid: false,
      reason: "malformed_payable_amount",
      expectedPayableInr,
      paidAmountInr: null,
      rawReceived: formatRaw()
    };
  }

  if (hasAmount && hasPayable) {
    if (payablePaise !== expectedPayablePaise) {
      return {
        valid: false,
        reason: amountPaise === basePaise || amountPaise === expectedPayablePaise
          ? "conflicting_amount_fields"
          : "amount_mismatch",
        expectedPayableInr,
        paidAmountInr: null,
        rawReceived: formatRaw()
      };
    }
    // Accept amount equal to either base price (original order price) or exact payable amount.
    if (amountPaise !== expectedPayablePaise && amountPaise !== basePaise) {
      return {
        valid: false,
        reason: "conflicting_amount_fields",
        expectedPayableInr,
        paidAmountInr: null,
        rawReceived: formatRaw()
      };
    }
    return {
      valid: true,
      reason: null,
      expectedPayableInr,
      paidPaise: expectedPayablePaise,
      paidAmountInr: expectedPayableInr,
      rawReceived: formatRaw()
    };
  }

  const reportedPaise = hasPayable ? payablePaise : amountPaise;
  if (reportedPaise !== expectedPayablePaise) {
    return {
      valid: false,
      reason: "amount_mismatch",
      expectedPayableInr,
      paidAmountInr: null,
      rawReceived: formatRaw()
    };
  }

  return {
    valid: true,
    reason: null,
    expectedPayableInr,
    paidPaise: expectedPayablePaise,
    paidAmountInr: expectedPayableInr,
    rawReceived: formatRaw()
  };
}

/**
 * Stacks renewal time from the current expiry if the user still has an active
 * subscription; otherwise starts from nowMs.
 */
export function computeStackedExpiry(currentExpiresAtMs, durationDays, nowMs = Date.now()) {
  const days = Math.max(1, Math.floor(Number(durationDays) || 0));
  const baseMs =
    typeof currentExpiresAtMs === "number" && currentExpiresAtMs > nowMs
      ? currentExpiresAtMs
      : nowMs;
  return baseMs + days * DAY_MS;
}

/**
 * Enforces the mandatory rule: at least ONE Premium plan must remain active.
 */
export function canChangePlanAvailability(allPlans, targetPlanId, nextActive, isDelete = false) {
  const activeOtherCount = allPlans.filter(
    (p) => p.planId !== targetPlanId && p.active === true
  ).length;

  if (isDelete) {
    const target = allPlans.find((p) => p.planId === targetPlanId);
    if (target && target.active === true && activeOtherCount === 0) {
      return {
        allowed: false,
        reason: "Cannot delete the last active Premium plan. Activate another plan first."
      };
    }
    return { allowed: true, reason: null };
  }

  if (nextActive === false && activeOtherCount === 0) {
    return {
      allowed: false,
      reason: "At least one Premium subscription plan must remain active. Activate another plan before deactivating this one."
    };
  }
  return { allowed: true, reason: null };
}

/**
 * Normalizes FamGateway status strings from verify-order / checkout-status / webhooks.
 */
export function normalizeFamGatewayStatus(payload) {
  if (!payload || typeof payload !== "object") return "PENDING";
  const raw = String(
    payload.status ||
    payload.data?.status ||
    payload.event ||
    ""
  ).trim().toLowerCase();

  if (raw === "success" || raw === "completed" || raw === "paid" || raw === "payment.success") {
    return "PAID";
  }
  if (raw === "expired" || raw === "timeout") {
    return "EXPIRED";
  }
  if (raw === "failed" || raw === "failure" || raw === "cancelled" || raw === "canceled") {
    return "FAILED";
  }
  return "PENDING";
}

/**
 * Computes whether a user's subscription should currently be treated as active.
 */
export function isSubscriptionCurrentlyActive(premiumActive, expiresAtMs, nowMs = Date.now()) {
  if (!premiumActive) return false;
  if (typeof expiresAtMs !== "number" || !Number.isFinite(expiresAtMs)) return false;
  return expiresAtMs > nowMs;
}

/**
 * Sanitizes plan input sent by an authenticated Admin.
 */
export function validatePlanInput(input) {
  const planId = String(input?.planId || "").trim().toLowerCase();
  if (!/^[a-z0-9_-]{2,40}$/.test(planId)) {
    throw new Error("Invalid planId (use 2-40 lowercase letters, numbers, _ or -).");
  }
  const name = String(input?.name || "").trim();
  if (name.length < 2 || name.length > 60) {
    throw new Error("Plan name must be between 2 and 60 characters.");
  }
  const tier = String(input?.tier || "").trim().toUpperCase();
  if (!["PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY"].includes(tier)) {
    throw new Error("Plan tier must be PREMIUM_WEEKLY, PREMIUM_MONTHLY, or PREMIUM_YEARLY.");
  }
  const priceInr = Number(input?.priceInr);
  if (!Number.isFinite(priceInr) || priceInr < 1 || priceInr > 100000) {
    throw new Error("Plan price must be between ₹1 and ₹1,00,000.");
  }
  const durationDays = Math.floor(Number(input?.durationDays));
  if (!Number.isFinite(durationDays) || durationDays < 1 || durationDays > 3660) {
    throw new Error("Plan duration must be between 1 and 3660 days.");
  }
  const benefitsRaw = Array.isArray(input?.benefits) ? input.benefits : [];
  const benefits = benefitsRaw
    .map((b) => String(b || "").trim().slice(0, 120))
    .filter(Boolean)
    .slice(0, 15);
  const fairUseDailyAiLimit = Math.max(
    10,
    Math.min(2000, Math.floor(Number(input?.fairUseDailyAiLimit) || 200))
  );
  return {
    planId,
    name,
    tier,
    priceInr: Math.round(priceInr * 100) / 100,
    durationDays,
    badge: String(input?.badge || "").trim().slice(0, 24),
    description: String(input?.description || "").trim().slice(0, 200),
    benefits,
    fairUseDailyAiLimit,
    sortOrder: Math.max(0, Math.min(99, Math.floor(Number(input?.sortOrder) || 10))),
    active: input?.active !== false
  };
}

/**
 * Masks sensitive UTR/order identifiers lightly only where needed, keeps safe display strings.
 */
export function safeString(val, maxLen = 120) {
  return String(val ?? "").trim().slice(0, maxLen);
}
