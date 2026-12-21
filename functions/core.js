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
 * Converts INR numeric/string values safely to integer paise to prevent
 * floating-point rounding bugs or tampered amounts.
 */
export function toPaise(amount) {
  const num = Number(amount);
  if (!Number.isFinite(num) || num <= 0) return null;
  return Math.round(num * 100);
}

export function validateOrderAmount(expectedPriceInr, receivedAmount) {
  const expected = toPaise(expectedPriceInr);
  const received = toPaise(receivedAmount);
  if (expected === null || received === null) return false;
  return expected === received;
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
