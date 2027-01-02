import { verifyHmacSha256Hex } from "../crypto.js";

export const TRIAL_TIER = "TRIAL_1DAY";
export const INACTIVE_TIER = "NONE";

export const REGULAR_PREMIUM_TIERS = new Set([
  "PREMIUM_WEEKLY",
  "PREMIUM_MONTHLY",
  "PREMIUM_YEARLY"
]);

export const VALID_TIERS = new Set([
  INACTIVE_TIER,
  TRIAL_TIER,
  ...REGULAR_PREMIUM_TIERS
]);

export const DEFAULT_TIER_AI_LIMITS = Object.freeze({
  TRIAL_1DAY: 100,
  PREMIUM_WEEKLY: 200,
  PREMIUM_MONTHLY: 250,
  PREMIUM_YEARLY: 300
});

export function isPaidOrTrialTier(tier) {
  const normalized = String(tier || "").trim().toUpperCase();
  return normalized === TRIAL_TIER || REGULAR_PREMIUM_TIERS.has(normalized);
}

export const DAY_MS = 24 * 60 * 60 * 1000;

export function buildDefaultPlans() {
  return [
    {
      planId: "trial_1day",
      name: "One-Day Trial",
      tier: TRIAL_TIER,
      priceInr: 1,
      durationDays: 1,
      badge: "New Users",
      description: "Full SpeakMate AI access for 24 hours. One-time offer for newly registered accounts.",
      benefits: [
        "Full access to all 120+ lessons",
        "AI speaking conversations (fair-use)",
        "Grammar & pronunciation feedback",
        "60-Second Fluency X-Ray",
        "Ad-free experience",
        "One-time trial — no auto-debit"
      ],
      features: [
        "Full access to all 120+ lessons",
        "AI speaking conversations (fair-use)",
        "Grammar & pronunciation feedback",
        "60-Second Fluency X-Ray",
        "Ad-free experience",
        "One-time trial — no auto-debit"
      ],
      fairUseDailyAiLimit: 100,
      sortOrder: 0,
      isTrial: true,
      published: true,
      active: true
    },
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
      features: [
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
      isTrial: false,
      published: true,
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
      features: [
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
      isTrial: false,
      published: true,
      active: true
    },
    {
      planId: "yearly",
      name: "Yearly Premium",
      tier: "PREMIUM_YEARLY",
      priceInr: 799,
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
      features: [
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
      isTrial: false,
      published: true,
      active: true
    }
  ];
}

/**
 * Verifies FamGateway X-FamGateway-Signature using Web Crypto HMAC-SHA256
 * over the exact raw POST body bytes and merchant API key.
 */
export async function verifyWebhookSignature(rawBody, signatureHeader, apiKey) {
  return await verifyHmacSha256Hex(rawBody, signatureHeader, apiKey);
}

export const MAX_PAYABLE_OFFSET_PAISE = 99;

const STRICT_INR_PATTERN = /^\d+(?:\.\d{1,2})?$/;

function isAmountPresent(value) {
  if (value === undefined || value === null) return false;
  if (typeof value === "string") return value.trim().length > 0;
  return true;
}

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

export function computeStackedExpiry(currentExpiresAtMs, durationDays, nowMs = Date.now()) {
  const days = Math.max(1, Math.floor(Number(durationDays) || 0));
  const baseMs =
    typeof currentExpiresAtMs === "number" && currentExpiresAtMs > nowMs
      ? currentExpiresAtMs
      : nowMs;
  return baseMs + days * DAY_MS;
}

export function canChangePlanAvailability(allPlans, targetPlanId, nextActive, isDelete = false) {
  const isRegularPlan = (p) => {
    if (!p) return false;
    const t = String(p.tier || "").trim().toUpperCase();
    return t ? REGULAR_PREMIUM_TIERS.has(t) : p.planId !== "trial_1day";
  };

  const activeOtherRegularCount = allPlans.filter(
    (p) => p.planId !== targetPlanId && p.active === true && isRegularPlan(p)
  ).length;

  const target = allPlans.find((p) => p.planId === targetPlanId);
  const targetIsRegular = target ? isRegularPlan(target) : true;

  if (isDelete) {
    if (target && target.active === true && targetIsRegular && activeOtherRegularCount === 0) {
      return {
        allowed: false,
        reason: "Cannot delete the last active Premium plan. Activate another Weekly, Monthly, or Yearly plan first."
      };
    }
    return { allowed: true, reason: null };
  }

  if (nextActive === false && targetIsRegular && activeOtherRegularCount === 0) {
    return {
      allowed: false,
      reason: "At least one regular Premium subscription plan (Weekly, Monthly, or Yearly) must remain active."
    };
  }
  return { allowed: true, reason: null };
}

export const PAYMENT_STATUS_MESSAGES = Object.freeze({
  PENDING: "Payment is awaiting confirmation.",
  PROCESSING: "Payment confirmation is still pending.",
  EXPIRED: "Payment session expired. You can try again.",
  FAILED: "Payment was unsuccessful. Try again.",
  PAID: "Payment successfully verified."
});

export function getPaymentStatusMessage(status) {
  const key = String(status || "").trim().toUpperCase();
  return PAYMENT_STATUS_MESSAGES[key] || PAYMENT_STATUS_MESSAGES.PENDING;
}

export function normalizeFamGatewayStatus(payload) {
  if (!payload || typeof payload !== "object") return "PENDING";
  const raw = String(
    payload.data?.status ||
    payload.data?.payment_status ||
    payload.payment_status ||
    payload.status ||
    payload.event ||
    ""
  ).trim().toLowerCase();

  if (
    raw === "success" ||
    raw === "completed" ||
    raw === "paid" ||
    raw === "captured" ||
    raw === "payment.success"
  ) {
    return "PAID";
  }
  if (
    raw === "processing" ||
    raw === "in_progress" ||
    raw === "inprogress" ||
    raw === "verifying" ||
    raw === "authorized" ||
    raw === "initiated" ||
    raw === "awaiting_settlement" ||
    raw === "payment.processing"
  ) {
    return "PROCESSING";
  }
  if (
    raw === "expired" ||
    raw === "timeout" ||
    raw === "timed_out" ||
    raw === "payment.expired"
  ) {
    return "EXPIRED";
  }
  if (
    raw === "failed" ||
    raw === "failure" ||
    raw === "cancelled" ||
    raw === "canceled" ||
    raw === "declined" ||
    raw === "rejected" ||
    raw === "error" ||
    raw === "payment.failed"
  ) {
    return "FAILED";
  }
  return "PENDING";
}

export function isSubscriptionCurrentlyActive(premiumActive, expiresAtMs, nowMs = Date.now(), tier = null) {
  if (!premiumActive) return false;
  if (tier !== null && !isPaidOrTrialTier(tier)) return false;
  if (typeof expiresAtMs !== "number" || !Number.isFinite(expiresAtMs)) return false;
  return expiresAtMs > nowMs;
}

function toTimestampMillis(value, isTimestamp) {
  if (!value) return null;
  if (isTimestamp && isTimestamp(value)) return value.toMillis();
  if (typeof value?.toMillis === "function") return value.toMillis();
  if (typeof value === "number" && Number.isFinite(value)) return value;
  return null;
}

/**
 * Resolves the authoritative subscription state across both Spark `user_subscriptions/{uid}`
 * and legacy `subscriptions/{uid}` so expiry, revocation, AI quota, and gamification checks
 * never drift out of sync.
 */
export function resolveEffectiveSubscription({
  subData = null,
  userSubData = null,
  userData = null,
  isTimestamp = () => false,
  nowMs = Date.now()
} = {}) {
  const hasUserSub = Boolean(userSubData && typeof userSubData === "object");
  const hasSub = Boolean(subData && typeof subData === "object");

  const userSubUpdatedMs = hasUserSub ? (toTimestampMillis(userSubData.updatedAt, isTimestamp) ?? 0) : -1;
  const subUpdatedMs = hasSub ? (toTimestampMillis(subData.updatedAt, isTimestamp) ?? 0) : -1;

  const userSubStatus = hasUserSub ? String(userSubData.status || "").trim().toLowerCase() : "";
  const subStatus = hasSub ? String(subData.status || "").trim().toLowerCase() : "";
  const userSubTier = hasUserSub ? String(userSubData.tier || INACTIVE_TIER).trim().toUpperCase() : INACTIVE_TIER;
  const subTier = hasSub ? String(subData.tier || INACTIVE_TIER).trim().toUpperCase() : INACTIVE_TIER;

  const userSubExpiresMs = hasUserSub ? toTimestampMillis(userSubData.endDate ?? userSubData.expiresAt, isTimestamp) : null;
  const subExpiresMs = hasSub ? toTimestampMillis(subData.expiresAt ?? subData.endDate, isTimestamp) : null;

  const userSubActiveFlag = hasUserSub && (userSubStatus === "active" || (userSubStatus === "" && userSubData.active === true));
  const subActiveFlag = hasSub && subData.active === true;

  // Decide canonical source (if both exist, newer updatedAt wins; tie favors user_subscriptions).
  let source = "none";
  if (hasUserSub && hasSub) {
    source = userSubUpdatedMs >= subUpdatedMs ? "user_subscriptions" : "subscriptions";
    // Fail-closed: if either record was explicitly revoked with an equal/newer timestamp, block.
    if (userSubStatus === "revoked" && userSubUpdatedMs >= subUpdatedMs) source = "user_subscriptions";
    if (subStatus === "revoked" && subUpdatedMs >= userSubUpdatedMs) source = "subscriptions";
  } else if (hasUserSub) {
    source = "user_subscriptions";
  } else if (hasSub) {
    source = "subscriptions";
  }

  let candidateTier = INACTIVE_TIER;
  let expiresAtMs = null;
  let rawActiveFlag = false;
  let planId = "";
  let rawLimit = undefined;
  let hasExplicitLimitField = false;

  if (source === "user_subscriptions") {
    candidateTier = userSubTier;
    expiresAtMs = userSubExpiresMs;
    rawActiveFlag = userSubActiveFlag;
    planId = safeString(userSubData.planId || "", 40);
    if ("fairUseDailyAiLimit" in userSubData && userSubData.fairUseDailyAiLimit !== undefined) {
      rawLimit = userSubData.fairUseDailyAiLimit;
      hasExplicitLimitField = true;
    } else if (hasSub && "fairUseDailyAiLimit" in subData && subData.fairUseDailyAiLimit !== undefined) {
      rawLimit = subData.fairUseDailyAiLimit;
      hasExplicitLimitField = true;
    }
  } else if (source === "subscriptions") {
    candidateTier = subTier;
    expiresAtMs = subExpiresMs;
    rawActiveFlag = subActiveFlag;
    planId = safeString(subData.planId || "", 40);
    if ("fairUseDailyAiLimit" in subData && subData.fairUseDailyAiLimit !== undefined) {
      rawLimit = subData.fairUseDailyAiLimit;
      hasExplicitLimitField = true;
    }
  } else if (userData) {
    candidateTier = String(userData.subscriptionTier || INACTIVE_TIER).trim().toUpperCase();
    expiresAtMs = toTimestampMillis(userData.subscriptionExpiresAt, isTimestamp);
    rawActiveFlag = userData.premiumActive === true;
    planId = safeString(userData.activePlanId || "", 40);
  }

  const active = isPaidOrTrialTier(candidateTier) && isSubscriptionCurrentlyActive(rawActiveFlag, expiresAtMs, nowMs, candidateTier);
  const needsDowngrade =
    !active && (
      userData?.premiumActive === true ||
      subData?.active === true ||
      (hasUserSub && userSubStatus === "active")
    );

  return {
    source,
    exists: hasUserSub || hasSub,
    active,
    tier: active ? candidateTier : INACTIVE_TIER,
    candidateTier,
    planId: active ? planId : "",
    expiresAtMs,
    trialUsed: Boolean(hasUserSub && userSubData.trialUsed === true),
    rawLimit,
    hasExplicitLimitField,
    needsDowngrade
  };
}

export function evaluateTrialEligibility({
  authCreatedAtMs = null,
  cutoffMs = null,
  hasTrialClaim = false,
  hasPriorPaidOrder = false,
  hasPriorTransaction = false,
  hasPriorSubscription = false
} = {}) {
  if (hasTrialClaim) {
    return { eligible: false, reason: "trial_already_used" };
  }
  if (hasPriorPaidOrder || hasPriorTransaction || hasPriorSubscription) {
    return { eligible: false, reason: "existing_paid_history" };
  }
  if (typeof cutoffMs === "number" && Number.isFinite(cutoffMs)) {
    if (typeof authCreatedAtMs !== "number" || !Number.isFinite(authCreatedAtMs) || authCreatedAtMs < cutoffMs) {
      return { eligible: false, reason: "not_new_account" };
    }
  }
  return { eligible: true, reason: null };
}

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
  if (![TRIAL_TIER, ...REGULAR_PREMIUM_TIERS].includes(tier)) {
    throw new Error("Plan tier must be TRIAL_1DAY, PREMIUM_WEEKLY, PREMIUM_MONTHLY, or PREMIUM_YEARLY.");
  }
  const priceInr = Number(input?.priceInr);
  if (!Number.isFinite(priceInr) || priceInr < 1 || priceInr > 100000) {
    throw new Error("Plan price must be between ₹1 and ₹1,00,000.");
  }
  const durationDays = Math.floor(Number(input?.durationDays));
  if (!Number.isFinite(durationDays) || durationDays < 1 || durationDays > 3660) {
    throw new Error("Plan duration must be between 1 and 3660 days.");
  }
  if (tier === TRIAL_TIER && durationDays !== 1) {
    throw new Error("One-Day Trial duration must be exactly 1 day.");
  }
  const rawList = Array.isArray(input?.features)
    ? input.features
    : (Array.isArray(input?.benefits) ? input.benefits : []);
  const benefits = rawList
    .map((b) => String(b || "").trim().slice(0, 120))
    .filter(Boolean)
    .slice(0, 15);
  const fairUseDailyAiLimit = Math.max(
    10,
    Math.min(2000, Math.floor(Number(input?.fairUseDailyAiLimit) || 200))
  );
  const published = input?.published !== undefined ? Boolean(input.published) : input?.active !== false;
  return {
    planId,
    name,
    tier,
    priceInr: Math.round(priceInr * 100) / 100,
    durationDays,
    badge: String(input?.badge || "").trim().slice(0, 24),
    description: String(input?.description || "").trim().slice(0, 200),
    benefits,
    features: benefits,
    fairUseDailyAiLimit,
    sortOrder: Math.max(0, Math.min(99, Math.floor(Number(input?.sortOrder) || 10))),
    isTrial: tier === TRIAL_TIER,
    published,
    active: published
  };
}

export function safeString(val, maxLen = 120) {
  return String(val ?? "").trim().slice(0, maxLen);
}
