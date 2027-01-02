import {
  INACTIVE_TIER,
  TRIAL_TIER,
  VALID_TIERS,
  buildDefaultPlans,
  canChangePlanAvailability,
  computeStackedExpiry,
  evaluateTrialEligibility,
  getPaymentStatusMessage,
  isPaidOrTrialTier,
  normalizeFamGatewayStatus,
  resolveEffectiveSubscription,
  safeString,
  validatePayableIncrement,
  validatePlanInput,
  validateReportedPaymentAmount,
  verifyWebhookSignature
} from "./core.js";

const FAMGATEWAY_BASE_URL = "https://famgateway.in";

/**
 * Dependency-injected payment & subscription service for Cloudflare Workers.
 * Uses pure Web APIs + async Web Crypto HMAC verification, keeps full parity
 * across both `subscriptions/{uid}` and Spark `user_subscriptions/{uid}`,
 * and batches Cron lock cleanup to stay well inside Workers' subrequest limit.
 */
export function createPaymentService({
  db,
  auth,
  serverTimestamp,
  fromMillis,
  nowTimestamp,
  isTimestamp,
  fetchFn = globalThis.fetch,
  getApiKey = () => null,
  getWebhookUrl,
  getAllowedOrigins,
  allowLocalhostCors = () => false,
  primaryAdminEmail = "ishanmukherjee60@gmail.com",
  getTrialCutoffMs = () => null,
  getOrderExpiryMs = () => 15 * 60 * 1000,
  nowMs = () => Date.now(),
  logWarn = console.warn,
  logError = console.error
}) {
  const DEFAULT_ORDER_EXPIRY_MS = 15 * 60 * 1000;
  const CREATING_LOCK_MS = 60 * 1000;
  const CRON_ORDER_RECONCILE_LIMIT = 15;

  function resolveOrderExpiryMs() {
    const raw = typeof getOrderExpiryMs === "function" ? Number(getOrderExpiryMs()) : DEFAULT_ORDER_EXPIRY_MS;
    if (!Number.isFinite(raw) || raw < 60_000) return DEFAULT_ORDER_EXPIRY_MS;
    return Math.floor(raw);
  }

  function parseEpochMillis(value) {
    if (!value) return 0;
    if (isTimestamp(value)) return value.toMillis();
    if (typeof value?.toMillis === "function") return value.toMillis();
    if (typeof value === "number" && Number.isFinite(value) && value > 0) return value;
    if (typeof value === "string") {
      const parsed = Date.parse(value.trim());
      if (Number.isFinite(parsed) && parsed > 0) return parsed;
    }
    return 0;
  }

  function extractOrderExpiryMs(order, fallbackExpiryMs = 0) {
    if (!order) return 0;
    const exp = parseEpochMillis(order.expiresAt);
    if (exp > 0) return exp;
    if (typeof order.expiresAtMs === "number" && Number.isFinite(order.expiresAtMs) && order.expiresAtMs > 0) {
      return order.expiresAtMs;
    }
    if (fallbackExpiryMs > 0) {
      const createdMs = parseEpochMillis(order.createdAt);
      if (createdMs > 0) return createdMs + fallbackExpiryMs;
    }
    return 0;
  }

  function resolveEffectiveLockExpiryMs(lock, now) {
    const rawLockExpMs =
      parseEpochMillis(lock?.expiresAt) ||
      (typeof lock?.expiresAtMs === "number" && Number.isFinite(lock.expiresAtMs) ? lock.expiresAtMs : 0);
    if (rawLockExpMs <= 0) return 0;
    const lockStatus = String(lock?.status || "").trim().toUpperCase();
    if (!lock?.orderId || lockStatus === "CREATING") {
      const updatedMs = parseEpochMillis(lock?.updatedAt);
      if (updatedMs > 0) {
        return Math.min(rawLockExpMs, updatedMs + CREATING_LOCK_MS);
      }
      return Math.min(rawLockExpMs, now + CREATING_LOCK_MS);
    }
    return rawLockExpMs;
  }

  function buildClientOrderPayload(order, orderId) {
    if (!order || !orderId) return null;
    const expMs = extractOrderExpiryMs(order);
    return {
      orderId,
      planId: safeString(order.planId, 40),
      planName: safeString(order.planName, 60),
      tier: safeString(order.tier, 32),
      amountInr: Number(order.amountInr || 0),
      payableAmountInr: Number(order.payableAmountInr ?? order.amountInr ?? 0),
      durationDays: Number(order.durationDays || 1),
      qrUrl: safeString(order.qrUrl, 500),
      checkoutUrl: safeString(order.checkoutUrl, 500),
      upiId: safeString(order.upiId, 120),
      upiIntent: safeString(order.upiIntent, 600),
      expiresAtIst: safeString(order.expiresAtIst, 40),
      expiresAtMs: expMs
    };
  }

  function trialIneligibilityMessage(reason) {
    if (reason === "trial_already_used") {
      return "You have already used your one-time ₹1 One-Day Trial. Please choose a Weekly, Monthly, or Yearly Premium plan.";
    }
    if (reason === "existing_paid_history") {
      return "The ₹1 One-Day Trial is only available to new learners with no prior paid plans.";
    }
    if (reason === "not_new_account") {
      return "The ₹1 One-Day Trial is available only for newly registered accounts.";
    }
    return "Your account is not eligible for the ₹1 One-Day Trial.";
  }

  function planNameForTier(tier) {
    if (tier === TRIAL_TIER) return "One-Day Trial";
    if (tier === "PREMIUM_WEEKLY") return "Weekly Premium";
    if (tier === "PREMIUM_MONTHLY") return "Monthly Premium";
    if (tier === "PREMIUM_YEARLY") return "Yearly Premium";
    return "No Active Plan";
  }

  async function resolveAuthCreatedAtMs(uid) {
    if (typeof auth?.getUser !== "function") return null;
    try {
      const userRecord = await auth.getUser(uid);
      const raw = userRecord?.metadata?.creationTime;
      if (!raw) return null;
      const ms = Date.parse(raw);
      return Number.isFinite(ms) ? ms : null;
    } catch {
      return null;
    }
  }

  async function checkTrialEligibilityForUid(uid) {
    const cutoffRaw = getTrialCutoffMs();
    const cutoffMs = typeof cutoffRaw === "number" && Number.isFinite(cutoffRaw) ? cutoffRaw : null;

    const [claimSnap, subSnap, userSubSnap, paidOrdersSnap, paidTxnsSnap, authCreatedAtMs] = await Promise.all([
      db.collection("trial_claims").doc(uid).get(),
      db.collection("subscriptions").doc(uid).get(),
      db.collection("user_subscriptions").doc(uid).get(),
      db.collection("payment_orders").where("uid", "==", uid).where("status", "==", "PAID").limit(1).get(),
      db.collection("payment_transactions").where("uid", "==", uid).where("status", "==", "PAID").limit(1).get(),
      cutoffMs !== null ? resolveAuthCreatedAtMs(uid) : Promise.resolve(null)
    ]);

    const userSubTrialUsed = Boolean(userSubSnap.exists && userSubSnap.data()?.trialUsed === true);
    const hasTrialClaim = claimSnap.exists || userSubTrialUsed;

    const verdict = evaluateTrialEligibility({
      authCreatedAtMs,
      cutoffMs,
      hasTrialClaim,
      hasPriorPaidOrder: !paidOrdersSnap.empty,
      hasPriorTransaction: !paidTxnsSnap.empty,
      hasPriorSubscription: subSnap.exists || userSubSnap.exists
    });

    return {
      ...verdict,
      trialUsed: hasTrialClaim
    };
  }

  async function releaseTrialLockIfOwned(uid, orderId = null, nonce = null) {
    if (!uid) return;
    const lockRef = db.collection("pending_trial_locks").doc(uid);
    try {
      await db.runTransaction(async (tx) => {
        const snap = await tx.get(lockRef);
        if (!snap.exists) return;
        const lock = snap.data();
        const ownsByNonce = Boolean(nonce && lock.nonce === nonce);
        const ownsByOrder = Boolean(orderId && lock.orderId === orderId);
        const ownsLegacyUnbound = !nonce && !orderId && !lock.orderId;
        if (ownsByNonce || ownsByOrder || ownsLegacyUnbound) {
          tx.delete(lockRef);
        }
      });
    } catch (err) {
      logWarn("Could not release trial lock", { message: err?.message });
    }
  }

  async function releasePlanLockIfOwned(uid, planId, orderId = null, nonce = null) {
    if (!uid || !planId) return;
    const lockRef = db.collection("pending_plan_locks").doc(`${uid}_${planId}`);
    try {
      await db.runTransaction(async (tx) => {
        const snap = await tx.get(lockRef);
        if (!snap.exists) return;
        const lock = snap.data();
        const ownsByNonce = Boolean(nonce && lock.nonce === nonce);
        const ownsByOrder = Boolean(orderId && lock.orderId === orderId);
        if (ownsByNonce || ownsByOrder) {
          tx.delete(lockRef);
        }
      });
    } catch (err) {
      logWarn("Could not release plan lock", { message: err?.message });
    }
  }

  async function batchReleaseOwnedLocks(trialItems, planItems) {
    const entries = [];
    const seen = new Set();

    for (const item of trialItems) {
      const ref = db.collection("pending_trial_locks").doc(item.uid);
      if (seen.has(ref.path)) continue;
      seen.add(ref.path);
      entries.push({ kind: "trial", ref, ...item });
    }
    for (const item of planItems) {
      const ref = db.collection("pending_plan_locks").doc(`${item.uid}_${item.planId}`);
      if (seen.has(ref.path)) continue;
      seen.add(ref.path);
      entries.push({ kind: "plan", ref, ...item });
    }
    if (entries.length === 0) return;

    if (typeof db.batchGet === "function" && typeof db.commitWrites === "function") {
      try {
        const snaps = await db.batchGet(entries.map((e) => e.ref));
        const writes = [];
        for (let i = 0; i < entries.length; i += 1) {
          const snap = snaps[i];
          const entry = entries[i];
          if (!snap?.exists) continue;
          const lock = snap.data() || {};
          if (lock.orderId && lock.orderId === entry.orderId) {
            const deleteWrite = { delete: entry.ref.name };
            if (snap.updateTime) {
              deleteWrite.currentDocument = { updateTime: snap.updateTime };
            }
            writes.push(deleteWrite);
          }
        }
        if (writes.length > 0) {
          await db.commitWrites(writes);
        }
        return;
      } catch (err) {
        logWarn("Batch lock release fell back to transactional cleanup", { message: err?.message });
      }
    }

    for (const item of trialItems) {
      await releaseTrialLockIfOwned(item.uid, item.orderId);
    }
    for (const item of planItems) {
      await releasePlanLockIfOwned(item.uid, item.planId, item.orderId);
    }
  }

  function applyCors(req, res) {
    const origin = req.headers?.origin;
    const allowed = getAllowedOrigins();
    if (origin && (allowed.has(origin) || (allowLocalhostCors() && origin.startsWith("http://localhost:")))) {
      res.set("Access-Control-Allow-Origin", origin);
    }
    res.set("Vary", "Origin");
    res.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    res.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return true;
    }
    return false;
  }

  async function requireAuth(req) {
    const header = String(req.headers?.authorization || "");
    if (!header.startsWith("Bearer ")) {
      const err = new Error("Authentication required.");
      err.status = 401;
      throw err;
    }
    const token = header.slice("Bearer ".length).trim();
    if (!token) {
      const err = new Error("Empty bearer token.");
      err.status = 401;
      throw err;
    }
    try {
      return await auth.verifyIdToken(token, true);
    } catch (verifyErr) {
      const code = String(verifyErr?.code || "");
      const err = new Error(
        code === "auth/id-token-revoked" || code === "auth/user-disabled"
          ? "Your session is no longer active. Please sign in again."
          : "Your session has expired. Please sign in again."
      );
      err.status = 401;
      throw err;
    }
  }

  function isPrimaryAdminDecodedToken(decoded) {
    if (!decoded) return false;
    return (
      decoded.email_verified === true &&
      String(decoded.email || "").trim().toLowerCase() === primaryAdminEmail.trim().toLowerCase()
    );
  }

  async function isAdminOrStaffDecodedToken(decoded) {
    if (isPrimaryAdminDecodedToken(decoded)) return true;
    if (!decoded?.uid) return false;
    const staffSnap = await db.collection("admins").doc(decoded.uid).get();
    return staffSnap.exists;
  }

  async function requirePrimaryAdmin(req) {
    const decoded = await requireAuth(req);
    if (!isPrimaryAdminDecodedToken(decoded)) {
      const err = new Error("Primary Administrator permission is required for this operation.");
      err.status = 403;
      throw err;
    }
    return decoded;
  }

  function sendError(res, err) {
    const status = Number.isInteger(err?.status) ? err.status : 500;
    if (status >= 500) {
      logError("Backend error", { message: err?.message });
    }
    const payload = {
      ok: false,
      error: status >= 500 ? "Server error. Please try again." : (err?.message || "Request failed.")
    };
    if (status < 500) {
      if (err?.orderStatus) payload.status = err.orderStatus;
      if (err?.orderId) payload.orderId = err.orderId;
      if (err?.orderPayload) payload.order = err.orderPayload;
      if (err?.tier) payload.tier = err.tier;
      if (err?.utr) payload.utr = err.utr;
      if (err?.expiresAtMs) payload.expiresAtMs = err.expiresAtMs;
    }
    res.status(status).json(payload);
  }

  async function ensureDefaultPlansExist() {
    const [sparkSnap, legacySnap] = await Promise.all([
      db.collection("plans").limit(1).get(),
      db.collection("subscription_plans").limit(1).get()
    ]);
    if (!sparkSnap.empty || !legacySnap.empty) return;
    const plansCol = db.collection("subscription_plans");
    const batch = db.batch();
    for (const plan of buildDefaultPlans()) {
      batch.set(plansCol.doc(plan.planId), {
        ...plan,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
    }
    await batch.commit();
  }

  async function fulfillVerifiedOrder({
    orderId,
    paidAmount,
    reportedAmount,
    reportedPayableAmount,
    utr,
    gatewayTxnId,
    senderName,
    paymentTime,
    source
  }) {
    const orderRef = db.collection("payment_orders").doc(orderId);
    const cleanUtr = safeString(utr, 80);
    const txnDocId = cleanUtr ? `utr_${cleanUtr.replace(/[^a-zA-Z0-9_-]/g, "_")}` : `order_${orderId}`;
    const txnRef = db.collection("payment_transactions").doc(txnDocId);

    return await db.runTransaction(async (tx) => {
      const orderSnap = await tx.get(orderRef);
      if (!orderSnap.exists) {
        return { status: "order_not_found" };
      }
      const order = orderSnap.data();

      if (order.status === "PAID") {
        return {
          status: "already_processed",
          orderId,
          uid: order.uid,
          tier: order.tier,
          utr: order.utr || "",
          expiresAtMs: order.grantedExpiresAtMs || null
        };
      }

      if (order.status === "EXPIRED" || order.status === "FAILED") {
        tx.set(db.collection("payment_security_events").doc(), {
          type: order.status === "EXPIRED"
            ? "EXPIRED_ORDER_FULFILLMENT_BLOCKED"
            : "FAILED_ORDER_FULFILLMENT_BLOCKED",
          orderId,
          uid: order.uid,
          orderStatus: order.status,
          utr: cleanUtr,
          source,
          createdAt: serverTimestamp()
        });
        return {
          status: order.status === "EXPIRED" ? "order_expired" : "order_failed",
          orderId,
          uid: order.uid,
          tier: order.tier
        };
      }

      const amountCheck = validateReportedPaymentAmount(order, {
        amount: reportedAmount !== undefined ? reportedAmount : paidAmount,
        payable_amount: reportedPayableAmount
      });

      if (!amountCheck.valid) {
        tx.set(db.collection("payment_security_events").doc(), {
          type: "AMOUNT_MISMATCH",
          reason: amountCheck.reason,
          orderId,
          expectedInr: order.amountInr,
          expectedPayableInr: order.payableAmountInr ?? order.amountInr,
          receivedAmount: safeString(amountCheck.rawReceived, 64),
          source,
          createdAt: serverTimestamp()
        });
        return { status: "amount_mismatch" };
      }

      const existingTxnSnap = await tx.get(txnRef);
      if (existingTxnSnap.exists && existingTxnSnap.data().orderId !== orderId) {
        tx.set(db.collection("payment_security_events").doc(), {
          type: "DUPLICATE_UTR_BLOCKED",
          orderId,
          utr: cleanUtr,
          existingOrderId: existingTxnSnap.data().orderId,
          source,
          createdAt: serverTimestamp()
        });
        return { status: "duplicate_utr" };
      }

      const isTrial = order.tier === TRIAL_TIER;
      const userRef = db.collection("users").doc(order.uid);
      const subRef = db.collection("subscriptions").doc(order.uid);
      const userSubRef = db.collection("user_subscriptions").doc(order.uid);
      const claimRef = db.collection("trial_claims").doc(order.uid);
      const lockRef = isTrial
        ? db.collection("pending_trial_locks").doc(order.uid)
        : (order.planId ? db.collection("pending_plan_locks").doc(`${order.uid}_${order.planId}`) : null);

      const reads = [tx.get(userRef), tx.get(subRef), tx.get(userSubRef)];
      if (isTrial) {
        reads.push(tx.get(claimRef));
      }
      if (lockRef) {
        reads.push(tx.get(lockRef));
      }
      const results = await Promise.all(reads);
      const userSnap = results[0];
      const subSnap = results[1];
      const userSubSnap = results[2];
      let idx = 3;
      const claimSnap = isTrial ? results[idx++] : null;
      const lockSnap = lockRef ? results[idx++] : null;

      const existingTrialUsed = Boolean(userSubSnap?.exists && userSubSnap.data()?.trialUsed === true);

      if (isTrial && (claimSnap?.exists || existingTrialUsed)) {
        tx.set(db.collection("payment_security_events").doc(), {
          type: "DUPLICATE_TRIAL_PAYMENT_BLOCKED",
          orderId,
          uid: order.uid,
          existingOrderId: claimSnap?.data()?.orderId || "",
          utr: cleanUtr,
          source,
          createdAt: serverTimestamp()
        });
        tx.update(orderRef, {
          status: "FAILED",
          failureReason: "DUPLICATE_TRIAL_PAYMENT_BLOCKED",
          paidAmountInr: amountCheck.paidAmountInr,
          utr: cleanUtr,
          gatewayTransactionId: safeString(gatewayTxnId, 100),
          senderName: safeString(senderName, 80),
          paymentTime: safeString(paymentTime, 60),
          verifiedSource: source,
          verifiedAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        });
        if (lockSnap?.exists && lockSnap.data().orderId === orderId) {
          tx.delete(lockRef);
        }
        return { status: "trial_already_used" };
      }

      const now = nowMs();
      const existingSubExpiryMs =
        subSnap.exists && isTimestamp(subSnap.data().expiresAt)
          ? subSnap.data().expiresAt.toMillis()
          : 0;
      const existingUserSubExpiryMs =
        userSubSnap?.exists && isTimestamp(userSubSnap.data()?.endDate)
          ? userSubSnap.data().endDate.toMillis()
          : 0;
      const existingUserExpiryMs =
        userSnap.exists && isTimestamp(userSnap.data().subscriptionExpiresAt)
          ? userSnap.data().subscriptionExpiresAt.toMillis()
          : 0;
      const existingExpiryMs = Math.max(existingSubExpiryMs, existingUserSubExpiryMs, existingUserExpiryMs);

      const newExpiryMs = isTrial
        ? computeStackedExpiry(0, 1, now)
        : computeStackedExpiry(existingExpiryMs, order.durationDays, now);
      const newExpiryTs = fromMillis(newExpiryMs);

      tx.update(orderRef, {
        status: "PAID",
        paidAmountInr: amountCheck.paidAmountInr,
        utr: cleanUtr,
        gatewayTransactionId: safeString(gatewayTxnId, 100),
        senderName: safeString(senderName, 80),
        paymentTime: safeString(paymentTime, 60),
        verifiedSource: source,
        grantedExpiresAtMs: newExpiryMs,
        verifiedAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });

      tx.set(
        txnRef,
        {
          transactionId: txnDocId,
          orderId,
          uid: order.uid,
          planId: order.planId,
          planName: order.planName,
          tier: order.tier,
          amountInr: order.amountInr,
          payableAmountInr: amountCheck.expectedPayableInr,
          paidAmountInr: amountCheck.paidAmountInr,
          durationDays: order.durationDays,
          status: "PAID",
          refundStatus: "NONE",
          refundNote: "",
          utr: cleanUtr,
          gatewayTransactionId: safeString(gatewayTxnId, 100),
          senderName: safeString(senderName, 80),
          paymentTime: safeString(paymentTime, 60),
          verifiedSource: source,
          receiptUrl: `${FAMGATEWAY_BASE_URL}/transaction-details.php?id=${encodeURIComponent(orderId)}&download=pdf`,
          expiresAtAfterGrant: newExpiryTs,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        },
        { merge: true }
      );

      if (isTrial) {
        tx.set(claimRef, {
          uid: order.uid,
          orderId,
          planId: order.planId,
          tier: TRIAL_TIER,
          amountInr: order.amountInr,
          payableAmountInr: amountCheck.expectedPayableInr,
          paidAmountInr: amountCheck.paidAmountInr,
          utr: cleanUtr,
          verifiedSource: source,
          claimedAt: serverTimestamp()
        });
      }
      if (lockRef && lockSnap?.exists && (!lockSnap.data().orderId || lockSnap.data().orderId === orderId)) {
        tx.delete(lockRef);
      }

      const existingStartDate =
        userSubSnap?.exists && userSubSnap.data().startDate
          ? userSubSnap.data().startDate
          : (subSnap.exists && subSnap.data().startedAt ? subSnap.data().startedAt : fromMillis(now));
      const dailyLimit = Number(order.fairUseDailyAiLimit || 200);

      tx.set(
        subRef,
        {
          userId: order.uid,
          planId: order.planId,
          planName: order.planName,
          tier: order.tier,
          status: "ACTIVE",
          active: true,
          startedAt: existingStartDate,
          expiresAt: newExpiryTs,
          lastOrderId: orderId,
          lastAmountInr: order.amountInr,
          lastPaidAmountInr: amountCheck.paidAmountInr,
          lastUtr: cleanUtr,
          fairUseDailyAiLimit: dailyLimit,
          updatedAt: serverTimestamp()
        },
        { merge: true }
      );

      // Sync Spark `user_subscriptions/{uid}` schema. trialUsed is ONLY set true on verified successful trial payment.
      tx.set(
        userSubRef,
        {
          userId: order.uid,
          planId: order.planId,
          planName: order.planName,
          tier: order.tier,
          status: "active",
          startDate: existingStartDate,
          endDate: newExpiryTs,
          trialUsed: existingTrialUsed || isTrial,
          fairUseDailyAiLimit: dailyLimit,
          lastOrderId: orderId,
          lastAmountInr: amountCheck.paidAmountInr,
          lastUtr: cleanUtr,
          updatedAt: serverTimestamp()
        },
        { merge: true }
      );

      if (userSnap.exists) {
        tx.update(userRef, {
          premiumActive: true,
          subscriptionTier: order.tier,
          subscriptionExpiresAt: newExpiryTs,
          activePlanId: order.planId,
          lastVerifiedOrderId: orderId,
          updatedAt: serverTimestamp()
        });
      }

      return {
        status: "fulfilled",
        orderId,
        uid: order.uid,
        tier: order.tier,
        utr: cleanUtr,
        expiresAtMs: newExpiryMs
      };
    });
  }

  async function fetchFamGatewayJson(url, options = {}) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 15000);
    try {
      const res = await fetchFn(url, { ...options, signal: controller.signal });
      const text = await res.text();
      let json = null;
      try {
        json = JSON.parse(text);
      } catch {
        json = null;
      }
      return { ok: res.ok, status: res.status, json, text };
    } finally {
      clearTimeout(timer);
    }
  }

  async function applyOrderStatusTransition({
    orderId,
    orderRef,
    nextStatus,
    extraFields = {}
  }) {
    return await db.runTransaction(async (tx) => {
      const snap = await tx.get(orderRef);
      if (!snap.exists) {
        return { outcome: "order_not_found" };
      }
      const fresh = snap.data();
      const currentStatus = String(fresh.status || "PENDING").trim().toUpperCase();
      if (currentStatus === "PAID") {
        return {
          outcome: "already_paid",
          order: fresh
        };
      }
      if (
        (currentStatus === "EXPIRED" || currentStatus === "FAILED") &&
        (nextStatus === "EXPIRED" || nextStatus === "FAILED" || nextStatus === "PROCESSING")
      ) {
        const isTrial = fresh.tier === TRIAL_TIER;
        const lockRef = isTrial && fresh.uid
          ? db.collection("pending_trial_locks").doc(fresh.uid)
          : (fresh.uid && fresh.planId ? db.collection("pending_plan_locks").doc(`${fresh.uid}_${fresh.planId}`) : null);
        if (lockRef) {
          const lockSnap = await tx.get(lockRef);
          if (lockSnap.exists && lockSnap.data().orderId === orderId) {
            tx.delete(lockRef);
          }
        }
        return { outcome: "already_terminal", status: currentStatus, order: fresh };
      }

      const isTrial = fresh.tier === TRIAL_TIER;
      const lockRef = isTrial && fresh.uid
        ? db.collection("pending_trial_locks").doc(fresh.uid)
        : (fresh.uid && fresh.planId ? db.collection("pending_plan_locks").doc(`${fresh.uid}_${fresh.planId}`) : null);
      const lockSnap = lockRef ? await tx.get(lockRef) : null;

      tx.update(orderRef, {
        status: nextStatus,
        ...extraFields,
        updatedAt: serverTimestamp()
      });

      if (nextStatus === "EXPIRED" || nextStatus === "FAILED") {
        if (lockRef && lockSnap?.exists && lockSnap.data().orderId === orderId) {
          tx.delete(lockRef);
        }
      } else if (nextStatus === "PROCESSING" && lockRef && lockSnap?.exists && lockSnap.data().orderId === orderId) {
        const extendedMs = nowMs() + resolveOrderExpiryMs();
        tx.update(lockRef, {
          status: "PROCESSING",
          expiresAtMs: extendedMs,
          expiresAt: fromMillis(extendedMs),
          updatedAt: serverTimestamp()
        });
      }

      return { outcome: "updated", status: nextStatus, order: { ...fresh, status: nextStatus } };
    });
  }

  async function reconcileOrderWithGateway({
    orderId,
    orderRef,
    order,
    apiKey,
    now = nowMs(),
    orderExpiryMs = resolveOrderExpiryMs(),
    source = "reconcile"
  }) {
    const currentStatus = String(order?.status || "PENDING").trim().toUpperCase();
    if (currentStatus === "PAID") {
      return {
        status: "PAID",
        orderId,
        tier: order.tier,
        utr: order.utr || "",
        expiresAtMs: order.grantedExpiresAtMs || null
      };
    }
    if (currentStatus === "EXPIRED" || currentStatus === "FAILED") {
      if (order.tier === TRIAL_TIER && order.uid) {
        await releaseTrialLockIfOwned(order.uid, orderId);
      } else if (order.uid && order.planId) {
        await releasePlanLockIfOwned(order.uid, order.planId, orderId);
      }
      return { status: currentStatus, orderId, tier: order.tier };
    }
    if (!apiKey) {
      return { status: currentStatus, orderId, tier: order.tier, gatewayUnavailable: true };
    }

    const verifyUrl =
      `${FAMGATEWAY_BASE_URL}/api/verify-order.php?order_id=${encodeURIComponent(orderId)}`;
    let fgRes;
    try {
      fgRes = await fetchFamGatewayJson(verifyUrl, {
        method: "GET",
        headers: {
          "X-Api-Key": apiKey,
          "Cache-Control": "no-cache"
        }
      });
    } catch {
      return { status: currentStatus, orderId, tier: order.tier, gatewayUnavailable: true };
    }

    if (!fgRes.ok || !fgRes.json) {
      const orderExpMs = extractOrderExpiryMs(order, orderExpiryMs);
      const isClientOrTimeoutStatus =
        fgRes.status === 400 ||
        fgRes.status === 402 ||
        fgRes.status === 404 ||
        fgRes.status === 408 ||
        fgRes.status === 410 ||
        fgRes.status === 422;
      const nonOkRawStatus = String(
        fgRes.json?.data?.status ||
        fgRes.json?.data?.payment_status ||
        fgRes.json?.payment_status ||
        fgRes.json?.status ||
        fgRes.json?.event ||
        ""
      ).trim().toLowerCase();
      const nonOkIsExplicitExpired =
        nonOkRawStatus === "expired" ||
        nonOkRawStatus === "timeout" ||
        nonOkRawStatus === "timed_out" ||
        nonOkRawStatus === "payment.expired";
      const nonOkIsExplicitFailed =
        nonOkRawStatus === "failed" ||
        nonOkRawStatus === "failure" ||
        nonOkRawStatus === "cancelled" ||
        nonOkRawStatus === "canceled" ||
        nonOkRawStatus === "declined" ||
        nonOkRawStatus === "rejected" ||
        nonOkRawStatus === "payment.failed";
      const errHint = String(fgRes.json?.message || fgRes.json?.error || fgRes.text || "");
      const gatewaySaysMissing =
        fgRes.status === 404 ||
        (fgRes.status === 400 && /not found|invalid|expired|unknown|does not exist/i.test(errHint));

      if (isClientOrTimeoutStatus && (nonOkIsExplicitExpired || (gatewaySaysMissing && (orderExpMs === 0 || orderExpMs <= now)))) {
        const tr = await applyOrderStatusTransition({
          orderId,
          orderRef,
          nextStatus: "EXPIRED",
          extraFields: {
            expiryReason: nonOkIsExplicitExpired ? "GATEWAY_EXPIRED" : "GATEWAY_NOT_FOUND_AFTER_TIMEOUT",
            expiredAt: serverTimestamp()
          }
        });
        if (tr.outcome === "already_paid") {
          return {
            status: "PAID",
            orderId,
            tier: tr.order.tier,
            utr: tr.order.utr || "",
            expiresAtMs: tr.order.grantedExpiresAtMs || null
          };
        }
        return { status: tr.status || "EXPIRED", orderId, tier: order.tier };
      }

      if (isClientOrTimeoutStatus && nonOkIsExplicitFailed) {
        const tr = await applyOrderStatusTransition({
          orderId,
          orderRef,
          nextStatus: "FAILED",
          extraFields: {
            failedAt: serverTimestamp(),
            failureReason: safeString(fgRes.json?.message || fgRes.json?.error || "GATEWAY_FAILED", 80)
          }
        });
        if (tr.outcome === "already_paid") {
          return {
            status: "PAID",
            orderId,
            tier: tr.order.tier,
            utr: tr.order.utr || "",
            expiresAtMs: tr.order.grantedExpiresAtMs || null
          };
        }
        return { status: tr.status || "FAILED", orderId, tier: order.tier };
      }

      logWarn("FamGateway verify-order returned non-2xx response", {
        httpStatus: fgRes.status,
        gatewayStatus: safeString(nonOkRawStatus, 40)
      });
      return { status: currentStatus, orderId, tier: order.tier, gatewayUnavailable: true };
    }

    const payloadData = fgRes.json.data && typeof fgRes.json.data === "object" ? fgRes.json.data : fgRes.json;
    let normalized = normalizeFamGatewayStatus(fgRes.json);
    // Guard against outer API envelope {"status":"success","data":{}} with no payment details or inner status
    const hasInnerPaymentStatus = Boolean(
      fgRes.json?.data?.status ||
      fgRes.json?.data?.payment_status ||
      fgRes.json?.payment_status ||
      fgRes.json?.event
    );
    const hasAnyPaymentProof = Boolean(
      payloadData?.amount !== undefined ||
      payloadData?.payable_amount !== undefined ||
      safeString(payloadData?.utr, 80)
    );
    if (normalized === "PAID" && !hasInnerPaymentStatus && !hasAnyPaymentProof) {
      normalized = "PENDING";
    }

    if (normalized === "PAID") {
      const fulfillRes = await fulfillVerifiedOrder({
        orderId,
        reportedAmount: payloadData.amount,
        reportedPayableAmount: payloadData.payable_amount,
        utr: payloadData.utr,
        gatewayTxnId: payloadData.transaction_id,
        senderName: payloadData.sender_name,
        paymentTime: payloadData.payment_time,
        source
      });
      return { ...fulfillRes, gatewayStatus: "PAID", payloadData };
    }

    if (normalized === "PROCESSING") {
      const tr = await applyOrderStatusTransition({
        orderId,
        orderRef,
        nextStatus: "PROCESSING",
        extraFields: { lastGatewayCheckAt: serverTimestamp() }
      });
      if (tr.outcome === "already_paid") {
        return {
          status: "PAID",
          orderId,
          tier: tr.order.tier,
          utr: tr.order.utr || "",
          expiresAtMs: tr.order.grantedExpiresAtMs || null
        };
      }
      return { status: tr.status || "PROCESSING", orderId, tier: order.tier };
    }

    if (normalized === "EXPIRED" || normalized === "FAILED") {
      const extraFields = normalized === "EXPIRED"
        ? { expiredAt: serverTimestamp(), expiryReason: "GATEWAY_EXPIRED" }
        : {
            failedAt: serverTimestamp(),
            failureReason: safeString(payloadData.reason || payloadData.message || "GATEWAY_FAILED", 80)
          };
      const tr = await applyOrderStatusTransition({
        orderId,
        orderRef,
        nextStatus: normalized,
        extraFields
      });
      if (tr.outcome === "already_paid") {
        return {
          status: "PAID",
          orderId,
          tier: tr.order.tier,
          utr: tr.order.utr || "",
          expiresAtMs: tr.order.grantedExpiresAtMs || null
        };
      }
      return { status: tr.status || normalized, orderId, tier: order.tier };
    }

    const orderExpMs = extractOrderExpiryMs(order, orderExpiryMs);
    if (orderExpMs === 0 || orderExpMs <= now) {
      const tr = await applyOrderStatusTransition({
        orderId,
        orderRef,
        nextStatus: "EXPIRED",
        extraFields: {
          expiryReason: orderExpMs === 0 ? "MISSING_EXPIRY_UNPAID" : "TIMEOUT_UNPAID",
          expiredAt: serverTimestamp()
        }
      });
      if (tr.outcome === "already_paid") {
        return {
          status: "PAID",
          orderId,
          tier: tr.order.tier,
          utr: tr.order.utr || "",
          expiresAtMs: tr.order.grantedExpiresAtMs || null
        };
      }
      return { status: tr.status || "EXPIRED", orderId, tier: order.tier };
    }

    return {
      status: currentStatus === "PROCESSING" ? "PROCESSING" : "PENDING",
      orderId,
      tier: order.tier,
      expiresAtMs: orderExpMs || null
    };
  }

  async function handleCreateFamOrder(req, res) {
    if (applyCors(req, res)) return;
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    try {
      const decoded = await requireAuth(req);
      const apiKey = getApiKey();
      if (!apiKey) {
        const err = new Error("FAMGATEWAY_API_KEY is not configured in server environment variables.");
        err.status = 503;
        throw err;
      }

      await ensureDefaultPlansExist();

      const planId = safeString(req.body?.planId, 40).toLowerCase();
      if (!planId) {
        const err = new Error("Please select a Premium subscription plan.");
        err.status = 400;
        throw err;
      }

      const sparkPlansSnap = await db.collection("plans").get();
      const plansSnap = sparkPlansSnap.empty
        ? await db.collection("subscription_plans").get()
        : sparkPlansSnap;
      const activePlans = plansSnap.docs
        .map((d) => ({ planId: d.id, ...d.data() }))
        .filter((p) => (typeof p.published === "boolean" ? p.published : p.active) === true);

      if (activePlans.length === 0) {
        const err = new Error("Plans Temporarily Unavailable. Please try again later.");
        err.status = 503;
        throw err;
      }

      const plan = activePlans.find((p) => p.planId === planId);
      if (!plan) {
        const err = new Error("This subscription plan is no longer active. Please pick another available plan.");
        err.status = 409;
        throw err;
      }

      const isTrial = plan.tier === TRIAL_TIER;
      const now = nowMs();
      const orderExpiryMs = resolveOrderExpiryMs();
      const lockNonce = crypto.randomUUID();
      const lockRef = isTrial
        ? db.collection("pending_trial_locks").doc(decoded.uid)
        : db.collection("pending_plan_locks").doc(`${decoded.uid}_${plan.planId}`);

      if (isTrial) {
        const cutoffRaw = getTrialCutoffMs();
        if (cutoffRaw !== null && cutoffRaw !== undefined && (typeof cutoffRaw !== "number" || !Number.isFinite(cutoffRaw))) {
          const err = new Error("Trial eligibility configuration is invalid.");
          err.status = 503;
          throw err;
        }
      }

      // Pre-lock gateway reconciliation for existing PENDING/PROCESSING orders of this plan only
      // (so expired unpaid orders self-heal and unrelated plans never block each other).
      const [preLockSnap, prePendingSnap, preProcessingSnap] = await Promise.all([
        lockRef.get(),
        db
          .collection("payment_orders")
          .where("uid", "==", decoded.uid)
          .where("planId", "==", plan.planId)
          .where("status", "==", "PENDING")
          .limit(50)
          .get(),
        db
          .collection("payment_orders")
          .where("uid", "==", decoded.uid)
          .where("planId", "==", plan.planId)
          .where("status", "==", "PROCESSING")
          .limit(50)
          .get()
      ]);

      const candidates = new Map();
      for (const d of [...prePendingSnap.docs, ...preProcessingSnap.docs]) {
        candidates.set(d.id, { ref: d.ref, data: d.data() });
      }
      if (preLockSnap.exists) {
        const preLock = preLockSnap.data();
        if (preLock?.orderId && !candidates.has(preLock.orderId)) {
          const lockedRef = db.collection("payment_orders").doc(preLock.orderId);
          const lockedSnap = await lockedRef.get();
          if (lockedSnap.exists) {
            candidates.set(lockedSnap.id, { ref: lockedRef, data: lockedSnap.data() });
          }
        }
      }

      for (const [candId, cand] of candidates.entries()) {
        const candStatus = String(cand.data?.status || "").trim().toUpperCase();
        const candExpMs = extractOrderExpiryMs(cand.data, orderExpiryMs);
        const needsGatewayCheck =
          candStatus === "PROCESSING" ||
          (candStatus === "PENDING" && (candExpMs === 0 || candExpMs <= now));

        if (!needsGatewayCheck) {
          continue;
        }

        const rec = await reconcileOrderWithGateway({
          orderId: candId,
          orderRef: cand.ref,
          order: cand.data,
          apiKey,
          now,
          orderExpiryMs,
          source: "create-order-reconcile"
        });

        if (rec.status === "fulfilled" || rec.status === "already_processed" || rec.status === "PAID") {
          if (isTrial) {
            const err = new Error(trialIneligibilityMessage("trial_already_used"));
            err.status = 403;
            throw err;
          }
          const err = new Error(getPaymentStatusMessage("PAID"));
          err.status = 409;
          err.orderStatus = "PAID";
          err.orderId = candId;
          err.tier = rec.tier || plan.tier;
          err.utr = rec.utr || "";
          err.expiresAtMs = rec.expiresAtMs || null;
          throw err;
        }

        if (rec.status === "PROCESSING") {
          const err = new Error(getPaymentStatusMessage("PROCESSING"));
          err.status = 409;
          err.orderStatus = "PROCESSING";
          err.orderId = candId;
          err.orderPayload = buildClientOrderPayload(cand.data, candId);
          throw err;
        }

        if (rec.gatewayUnavailable && (candExpMs === 0 || candExpMs <= now)) {
          const err = new Error("Unable to confirm previous payment session with the gateway. Please verify or try again shortly.");
          err.status = 503;
          throw err;
        }
      }

      if (isTrial) {
        const cutoffRaw = getTrialCutoffMs();
        const cutoffMs = typeof cutoffRaw === "number" ? cutoffRaw : null;
        const authCreatedAtMs = cutoffMs !== null ? await resolveAuthCreatedAtMs(decoded.uid) : null;

        const claimRef = db.collection("trial_claims").doc(decoded.uid);
        const subRef = db.collection("subscriptions").doc(decoded.uid);
        const userSubRef = db.collection("user_subscriptions").doc(decoded.uid);
        const paidOrdersQuery = db
          .collection("payment_orders")
          .where("uid", "==", decoded.uid)
          .where("status", "==", "PAID")
          .limit(1);
        const paidTxnsQuery = db
          .collection("payment_transactions")
          .where("uid", "==", decoded.uid)
          .where("status", "==", "PAID")
          .limit(1);
        const pendingTrialQuery = db
          .collection("payment_orders")
          .where("uid", "==", decoded.uid)
          .where("planId", "==", plan.planId)
          .where("status", "==", "PENDING")
          .limit(50);
        const processingTrialQuery = db
          .collection("payment_orders")
          .where("uid", "==", decoded.uid)
          .where("planId", "==", plan.planId)
          .where("status", "==", "PROCESSING")
          .limit(50);

        await db.runTransaction(async (tx) => {
          const [
            claimSnap,
            lockSnap,
            subSnap,
            userSubSnap,
            paidOrdersSnap,
            paidTxnsSnap,
            pendingSnap,
            processingSnap
          ] = await Promise.all([
            tx.get(claimRef),
            tx.get(lockRef),
            tx.get(subRef),
            tx.get(userSubRef),
            tx.get(paidOrdersQuery),
            tx.get(paidTxnsQuery),
            tx.get(pendingTrialQuery),
            tx.get(processingTrialQuery)
          ]);

          const userSubTrialUsed = Boolean(userSubSnap.exists && userSubSnap.data()?.trialUsed === true);
          const verdict = evaluateTrialEligibility({
            authCreatedAtMs,
            cutoffMs,
            hasTrialClaim: claimSnap.exists || userSubTrialUsed,
            hasPriorPaidOrder: !paidOrdersSnap.empty,
            hasPriorTransaction: !paidTxnsSnap.empty,
            hasPriorSubscription: subSnap.exists || userSubSnap.exists
          });
          if (!verdict.eligible) {
            const err = new Error(trialIneligibilityMessage(verdict.reason));
            err.status = 403;
            throw err;
          }

          if (!processingSnap.empty) {
            const activeProc = processingSnap.docs[0];
            const err = new Error(getPaymentStatusMessage("PROCESSING"));
            err.status = 409;
            err.orderStatus = "PROCESSING";
            err.orderId = activeProc.id;
            err.orderPayload = buildClientOrderPayload(activeProc.data(), activeProc.id);
            throw err;
          }

          const activePending = pendingSnap.docs.find((d) => {
            const exp = extractOrderExpiryMs(d.data(), orderExpiryMs);
            return exp > now;
          });
          if (activePending) {
            const err = new Error(`You already have a pending ₹1 Trial order (${activePending.id}). Complete payment or wait until it expires.`);
            err.status = 409;
            err.orderStatus = "PENDING";
            err.orderId = activePending.id;
            err.orderPayload = buildClientOrderPayload(activePending.data(), activePending.id);
            throw err;
          }

          if (lockSnap.exists) {
            const lock = lockSnap.data();
            const lockExpiresMs = resolveEffectiveLockExpiryMs(lock, now);
            if (lockExpiresMs > now) {
              if (lock.orderId) {
                const lockedOrderSnap = await tx.get(db.collection("payment_orders").doc(lock.orderId));
                if (!lockedOrderSnap.exists) {
                  const lockAgeMs = now - parseEpochMillis(lock.updatedAt);
                  if (parseEpochMillis(lock.updatedAt) === 0 || lockAgeMs < CREATING_LOCK_MS) {
                    const err = new Error("A trial payment session is still synchronizing. Please wait a moment and try again.");
                    err.status = 409;
                    throw err;
                  }
                } else {
                  const lockedOrder = lockedOrderSnap.data();
                  const lockedStatus = String(lockedOrder.status || "").toUpperCase();
                  if (lockedStatus === "PAID") {
                    const err = new Error(trialIneligibilityMessage("trial_already_used"));
                    err.status = 403;
                    throw err;
                  }
                  if (lockedStatus === "PROCESSING") {
                    const err = new Error(getPaymentStatusMessage("PROCESSING"));
                    err.status = 409;
                    err.orderStatus = "PROCESSING";
                    err.orderId = lock.orderId;
                    err.orderPayload = buildClientOrderPayload(lockedOrder, lock.orderId);
                    throw err;
                  }
                  if (lockedStatus === "PENDING") {
                    const orderExpMs = extractOrderExpiryMs(lockedOrder, orderExpiryMs);
                    if (orderExpMs > now) {
                      const err = new Error(`You already have a pending ₹1 Trial order (${lock.orderId}). Complete payment or wait until it expires.`);
                      err.status = 409;
                      err.orderStatus = "PENDING";
                      err.orderId = lock.orderId;
                      err.orderPayload = buildClientOrderPayload(lockedOrder, lock.orderId);
                      throw err;
                    }
                  }
                }
              } else {
                const err = new Error("A trial payment session is already being created. Please wait a moment and try again.");
                err.status = 409;
                throw err;
              }
            }
          }
          tx.set(lockRef, {
            uid: decoded.uid,
            planId: plan.planId,
            nonce: lockNonce,
            orderId: "",
            status: "CREATING",
            expiresAtMs: now + CREATING_LOCK_MS,
            expiresAt: fromMillis(now + CREATING_LOCK_MS),
            updatedAt: serverTimestamp()
          });
        });
      } else {
        const pendingQuery = db
          .collection("payment_orders")
          .where("uid", "==", decoded.uid)
          .where("planId", "==", plan.planId)
          .where("status", "==", "PENDING")
          .limit(50);
        const processingQuery = db
          .collection("payment_orders")
          .where("uid", "==", decoded.uid)
          .where("planId", "==", plan.planId)
          .where("status", "==", "PROCESSING")
          .limit(50);

        await db.runTransaction(async (tx) => {
          const [lockSnap, pendingSnap, processingSnap] = await Promise.all([
            tx.get(lockRef),
            tx.get(pendingQuery),
            tx.get(processingQuery)
          ]);

          if (!processingSnap.empty) {
            const activeProc = processingSnap.docs[0];
            const err = new Error(getPaymentStatusMessage("PROCESSING"));
            err.status = 409;
            err.orderStatus = "PROCESSING";
            err.orderId = activeProc.id;
            err.orderPayload = buildClientOrderPayload(activeProc.data(), activeProc.id);
            throw err;
          }

          const activePending = pendingSnap.docs.find((d) => {
            const exp = extractOrderExpiryMs(d.data(), orderExpiryMs);
            return exp > now;
          });
          if (activePending) {
            const err = new Error(`You already have a pending payment order (${activePending.id}) for ${plan.name}. Complete or verify it before creating another.`);
            err.status = 409;
            err.orderStatus = "PENDING";
            err.orderId = activePending.id;
            err.orderPayload = buildClientOrderPayload(activePending.data(), activePending.id);
            throw err;
          }

          if (lockSnap.exists) {
            const lock = lockSnap.data();
            const lockExpiresMs = resolveEffectiveLockExpiryMs(lock, now);
            if (lockExpiresMs > now) {
              if (lock.orderId) {
                const lockedOrderSnap = await tx.get(db.collection("payment_orders").doc(lock.orderId));
                if (!lockedOrderSnap.exists) {
                  const lockAgeMs = now - parseEpochMillis(lock.updatedAt);
                  if (parseEpochMillis(lock.updatedAt) === 0 || lockAgeMs < CREATING_LOCK_MS) {
                    const err = new Error(`A payment session for ${plan.name} is still synchronizing. Please wait a moment and try again.`);
                    err.status = 409;
                    throw err;
                  }
                } else {
                  const lockedOrder = lockedOrderSnap.data();
                  const lockedStatus = String(lockedOrder.status || "").toUpperCase();
                  if (lockedStatus === "PAID") {
                    const err = new Error(getPaymentStatusMessage("PAID"));
                    err.status = 409;
                    err.orderStatus = "PAID";
                    err.orderId = lock.orderId;
                    err.tier = lockedOrder.tier || plan.tier;
                    err.utr = lockedOrder.utr || "";
                    err.expiresAtMs = lockedOrder.grantedExpiresAtMs || null;
                    throw err;
                  }
                  if (lockedStatus === "PROCESSING") {
                    const err = new Error(getPaymentStatusMessage("PROCESSING"));
                    err.status = 409;
                    err.orderStatus = "PROCESSING";
                    err.orderId = lock.orderId;
                    err.orderPayload = buildClientOrderPayload(lockedOrder, lock.orderId);
                    throw err;
                  }
                  if (lockedStatus === "PENDING") {
                    const orderExpMs = extractOrderExpiryMs(lockedOrder, orderExpiryMs);
                    if (orderExpMs > now) {
                      const err = new Error(`You already have a pending payment order (${lock.orderId}) for ${plan.name}. Complete or verify it before creating another.`);
                      err.status = 409;
                      err.orderStatus = "PENDING";
                      err.orderId = lock.orderId;
                      err.orderPayload = buildClientOrderPayload(lockedOrder, lock.orderId);
                      throw err;
                    }
                  }
                }
              } else {
                const err = new Error(`A payment session for ${plan.name} is already being created. Please wait a moment and try again.`);
                err.status = 409;
                throw err;
              }
            }
          }

          tx.set(lockRef, {
            uid: decoded.uid,
            planId: plan.planId,
            nonce: lockNonce,
            orderId: "",
            status: "CREATING",
            expiresAtMs: now + CREATING_LOCK_MS,
            expiresAt: fromMillis(now + CREATING_LOCK_MS),
            updatedAt: serverTimestamp()
          });
        });
      }

      const releaseLock = async () => {
        if (isTrial) {
          await releaseTrialLockIfOwned(decoded.uid, null, lockNonce);
        } else {
          await releasePlanLockIfOwned(decoded.uid, plan.planId, null, lockNonce);
        }
      };

      const userSnap = await db.collection("users").doc(decoded.uid).get();
      const customerName = safeString(
        userSnap.exists ? userSnap.data().username : (decoded.name || "SpeakMate Learner"),
        60
      );
      const customerEmail = safeString(decoded.email || "", 120);

      let fgRes;
      try {
        fgRes = await fetchFamGatewayJson(`${FAMGATEWAY_BASE_URL}/api/create-order`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "X-Api-Key": apiKey
          },
          body: JSON.stringify({
            amount: Number(plan.priceInr),
            customer_name: customerName,
            customer_email: customerEmail || undefined,
            webhook_url: getWebhookUrl()
          })
        });
      } catch (networkErr) {
        await releaseLock();
        throw networkErr;
      }

      const data = fgRes.json?.data;
      if (!fgRes.ok || fgRes.json?.status !== "success" || !data?.order_id) {
        await releaseLock();
        logWarn("FamGateway create-order failed", { status: fgRes.status });
        const err = new Error("Could not create UPI payment session. Please try again.");
        err.status = 502;
        throw err;
      }

      const orderId = safeString(data.order_id, 64);
      const payableCheck = validatePayableIncrement(plan.priceInr, data.payable_amount);
      if (!payableCheck.valid) {
        await releaseLock();
        logWarn("FamGateway returned invalid payable_amount", {
          reason: payableCheck.reason,
          baseInr: Number(plan.priceInr)
        });
        const err = new Error("Payment provider returned an invalid payable amount. Please try again.");
        err.status = 502;
        throw err;
      }

      const expiresAtMs = now + orderExpiryMs;

      const lockResult = await db.runTransaction(async (tx) => {
        const currentLockSnap = await tx.get(lockRef);
        const lockOwned =
          currentLockSnap.exists && currentLockSnap.data().nonce === lockNonce;

        if (!lockOwned) {
          tx.set(db.collection("payment_security_events").doc(), {
            type: "STALE_LOCK_ORDER_DROPPED",
            orderId,
            uid: decoded.uid,
            planId: plan.planId,
            tier: plan.tier,
            createdAt: serverTimestamp()
          });
          return { committed: false };
        }

        tx.set(db.collection("payment_orders").doc(orderId), {
          orderId,
          uid: decoded.uid,
          planId: plan.planId,
          planName: plan.name,
          tier: plan.tier,
          amountInr: Number(plan.priceInr),
          payableAmountInr: payableCheck.payableAmountInr,
          payableOffsetPaise: payableCheck.offsetPaise,
          durationDays: Number(plan.durationDays),
          fairUseDailyAiLimit: Number(plan.fairUseDailyAiLimit || 200),
          status: "PENDING",
          qrUrl: safeString(data.qr_url, 500),
          checkoutUrl: safeString(data.checkout_url, 500),
          upiId: safeString(data.upi_id, 120),
          upiIntent: safeString(data.upi_intent, 600),
          createdAtIst: safeString(data.created_at_ist, 40),
          expiresAtIst: safeString(data.expires_at_ist, 40),
          expiresAtMs,
          expiresAt: fromMillis(expiresAtMs),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        });

        tx.set(lockRef, {
          uid: decoded.uid,
          planId: plan.planId,
          nonce: lockNonce,
          orderId,
          status: "PENDING",
          expiresAtMs,
          expiresAt: fromMillis(expiresAtMs),
          updatedAt: serverTimestamp()
        });
        return { committed: true };
      });

      if (!lockResult.committed) {
        const err = new Error("Your payment session expired while creating the order. Please try again.");
        err.status = 409;
        throw err;
      }

      res.status(200).json({
        ok: true,
        order: {
          orderId,
          planId: plan.planId,
          planName: plan.name,
          tier: plan.tier,
          amountInr: Number(plan.priceInr),
          payableAmountInr: payableCheck.payableAmountInr,
          durationDays: Number(plan.durationDays),
          qrUrl: safeString(data.qr_url, 500),
          checkoutUrl: safeString(data.checkout_url, 500),
          upiId: safeString(data.upi_id, 120),
          upiIntent: safeString(data.upi_intent, 600),
          expiresAtIst: safeString(data.expires_at_ist, 40),
          expiresAtMs
        }
      });
    } catch (err) {
      sendError(res, err);
    }
  }

  async function handleVerifyFamOrder(req, res) {
    if (applyCors(req, res)) return;
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    try {
      const decoded = await requireAuth(req);
      const orderId = safeString(req.body?.orderId, 64);
      if (!orderId) {
        const err = new Error("orderId is required.");
        err.status = 400;
        throw err;
      }

      const orderRef = db.collection("payment_orders").doc(orderId);
      const orderSnap = await orderRef.get();
      if (!orderSnap.exists) {
        const err = new Error("Order not found.");
        err.status = 404;
        throw err;
      }
      const order = orderSnap.data();
      const admin = await isAdminOrStaffDecodedToken(decoded);
      if (order.uid !== decoded.uid && !admin) {
        const err = new Error("You do not have permission to verify this order.");
        err.status = 403;
        throw err;
      }

      const currentStatus = String(order.status || "PENDING").trim().toUpperCase();
      if (currentStatus === "PAID") {
        res.status(200).json({
          ok: true,
          status: "PAID",
          orderId,
          tier: order.tier,
          utr: order.utr || "",
          expiresAtMs: order.grantedExpiresAtMs || null,
          message: getPaymentStatusMessage("PAID")
        });
        return;
      }

      if (currentStatus === "EXPIRED" || currentStatus === "FAILED") {
        if (order.tier === TRIAL_TIER && order.uid) {
          await releaseTrialLockIfOwned(order.uid, orderId);
        } else if (order.uid && order.planId) {
          await releasePlanLockIfOwned(order.uid, order.planId, orderId);
        }
        res.status(200).json({
          ok: true,
          status: currentStatus,
          orderId,
          expiresAtMs: extractOrderExpiryMs(order) || null,
          message: getPaymentStatusMessage(currentStatus)
        });
        return;
      }

      const apiKey = getApiKey();
      if (!apiKey) {
        const err = new Error("FAMGATEWAY_API_KEY is not configured in server environment variables.");
        err.status = 503;
        throw err;
      }

      const result = await reconcileOrderWithGateway({
        orderId,
        orderRef,
        order,
        apiKey,
        now: nowMs(),
        orderExpiryMs: resolveOrderExpiryMs(),
        source: "verify-api"
      });

      if (result.gatewayUnavailable) {
        res.status(200).json({
          ok: true,
          status: currentStatus === "PROCESSING" ? "PROCESSING" : "PENDING",
          orderId,
          expiresAtMs: extractOrderExpiryMs(order) || null,
          message: getPaymentStatusMessage(currentStatus === "PROCESSING" ? "PROCESSING" : "PENDING")
        });
        return;
      }

      if (result.status === "fulfilled" || result.status === "already_processed" || result.status === "PAID") {
        res.status(200).json({
          ok: true,
          status: "PAID",
          orderId,
          tier: result.tier || order.tier,
          utr: result.utr || result.payloadData?.utr || "",
          expiresAtMs: result.expiresAtMs || null,
          message: getPaymentStatusMessage("PAID")
        });
        return;
      }

      if (result.status === "order_expired" || result.status === "order_failed") {
        const st = result.status === "order_expired" ? "EXPIRED" : "FAILED";
        res.status(409).json({
          ok: false,
          status: st,
          orderId,
          error: getPaymentStatusMessage(st)
        });
        return;
      }

      if (
        result.status === "amount_mismatch" ||
        result.status === "duplicate_utr" ||
        result.status === "trial_already_used"
      ) {
        res.status(409).json({
          ok: false,
          status: "FAILED",
          error: result.status === "amount_mismatch"
            ? "Payment amount did not match order amount. Contact support."
            : result.status === "trial_already_used"
              ? "This account has already used its one-time ₹1 Trial. Contact support with your Order ID."
              : "Duplicate transaction detected. Contact support."
        });
        return;
      }

      res.status(200).json({
        ok: true,
        status: result.status,
        orderId,
        expiresAtMs: result.expiresAtMs ?? (extractOrderExpiryMs(order) || null),
        message: getPaymentStatusMessage(result.status)
      });
    } catch (err) {
      sendError(res, err);
    }
  }

  async function handleFamgatewayWebhook(req, res) {
    if (req.method !== "POST") {
      res.status(405).json({ error: "Method not allowed" });
      return;
    }

    try {
      const apiKey = getApiKey();
      if (!apiKey) {
        res.status(503).json({ error: "Webhook secret is not configured" });
        return;
      }
      const signature = req.headers?.["x-famgateway-signature"];
      const valid = await verifyWebhookSignature(req.rawBody, signature, apiKey);
      if (!valid) {
        logWarn("Rejected invalid FamGateway webhook signature");
        res.status(401).json({ error: "Invalid webhook signature" });
        return;
      }

      const payload = req.body || {};
      if (payload.is_test === true) {
        res.status(200).json({
          status: "test_event_ignored",
          is_test: true,
          order_id: safeString(payload.order_id, 64)
        });
        return;
      }

      const eventName = safeString(payload.event, 60).toLowerCase();
      const orderId = safeString(payload.order_id, 64);

      if (eventName === "payment.failed" || eventName === "payment.expired") {
        if (!orderId) {
          res.status(400).json({ error: "Missing order_id" });
          return;
        }
        const nextStatus = eventName === "payment.expired" ? "EXPIRED" : "FAILED";
        const extraFields = nextStatus === "EXPIRED"
          ? { expiredAt: serverTimestamp(), expiryReason: "WEBHOOK_EXPIRED" }
          : {
              failedAt: serverTimestamp(),
              failureReason: safeString(payload.reason || payload.message || "WEBHOOK_FAILED", 80)
            };
        const tr = await applyOrderStatusTransition({
          orderId,
          orderRef: db.collection("payment_orders").doc(orderId),
          nextStatus,
          extraFields
        });
        if (tr.outcome === "order_not_found") {
          res.status(404).json({ status: "order_not_found" });
          return;
        }
        if (tr.outcome === "already_paid") {
          res.status(200).json({ status: "already_processed", order_id: orderId });
          return;
        }
        res.status(200).json({ status: tr.status.toLowerCase(), order_id: orderId });
        return;
      }

      if (eventName !== "payment.success") {
        res.status(200).json({ status: "ignored" });
        return;
      }

      if (!orderId) {
        res.status(400).json({ error: "Missing order_id" });
        return;
      }

      const result = await fulfillVerifiedOrder({
        orderId,
        reportedAmount: payload.amount,
        reportedPayableAmount: payload.payable_amount,
        utr: payload.utr,
        gatewayTxnId: payload.transaction_id,
        senderName: payload.sender_name,
        paymentTime: payload.payment_time,
        source: "webhook"
      });

      if (result.status === "order_not_found") {
        res.status(404).json({ status: "order_not_found" });
        return;
      }
      if (
        result.status === "amount_mismatch" ||
        result.status === "duplicate_utr" ||
        result.status === "trial_already_used" ||
        result.status === "order_expired" ||
        result.status === "order_failed"
      ) {
        res.status(409).json({ status: result.status });
        return;
      }

      res.status(200).json({ status: result.status, order_id: orderId });
    } catch (err) {
      logError("Webhook error", { message: err?.message });
      res.status(500).json({ error: "Webhook processing failed" });
    }
  }

  async function handleCheckMySubscription(req, res) {
    if (applyCors(req, res)) return;
    if (req.method !== "GET" && req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    try {
      const decoded = await requireAuth(req);
      const userRef = db.collection("users").doc(decoded.uid);
      const subRef = db.collection("subscriptions").doc(decoded.uid);
      const userSubRef = db.collection("user_subscriptions").doc(decoded.uid);
      const now = nowMs();

      const result = await db.runTransaction(async (tx) => {
        const [userSnap, subSnap, userSubSnap] = await Promise.all([
          tx.get(userRef),
          tx.get(subRef),
          tx.get(userSubRef)
        ]);
        const user = userSnap.exists ? userSnap.data() : null;
        const sub = subSnap.exists ? subSnap.data() : null;
        const userSub = userSubSnap.exists ? userSubSnap.data() : null;

        const effective = resolveEffectiveSubscription({
          subData: sub,
          userSubData: userSub,
          userData: user,
          isTimestamp,
          nowMs: now
        });

        if (effective.needsDowngrade) {
          if (userSnap.exists && user?.premiumActive === true) {
            tx.update(userRef, {
              premiumActive: false,
              subscriptionTier: INACTIVE_TIER,
              activePlanId: "",
              updatedAt: serverTimestamp()
            });
          }
          if (subSnap.exists && sub?.active === true) {
            tx.update(subRef, {
              active: false,
              status: "EXPIRED",
              updatedAt: serverTimestamp()
            });
          }
          if (
            userSubSnap.exists &&
            String(userSub?.status || "").trim().toLowerCase() === "active"
          ) {
            // Never reset trialUsed when expiring a record.
            tx.update(userSubRef, {
              status: "expired",
              updatedAt: serverTimestamp()
            });
          }
        }

        return {
          premiumActive: effective.active,
          subscriptionTier: effective.active && isPaidOrTrialTier(effective.tier) ? effective.tier : INACTIVE_TIER,
          planId: effective.active ? effective.planId : "",
          expiresAtMs: effective.expiresAtMs
        };
      });

      const trialEligibility = await checkTrialEligibilityForUid(decoded.uid);

      res.status(200).json({
        ok: true,
        ...result,
        trialEligible: trialEligibility.eligible,
        trialUsed: trialEligibility.trialUsed,
        trialIneligibilityReason: trialEligibility.reason || ""
      });
    } catch (err) {
      sendError(res, err);
    }
  }

  async function handleAdminManagePlan(req, res) {
    if (applyCors(req, res)) return;
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    try {
      const decoded = await requirePrimaryAdmin(req);
      const action = safeString(req.body?.action, 20).toLowerCase();
      const plansCol = db.collection("subscription_plans");

      if (action === "seed") {
        const snap = await plansCol.get();
        const existingIds = new Set(snap.docs.map((d) => d.id));
        const batch = db.batch();
        let seededCount = 0;
        for (const plan of buildDefaultPlans()) {
          if (!existingIds.has(plan.planId)) {
            batch.set(plansCol.doc(plan.planId), {
              ...plan,
              updatedBy: decoded.uid,
              createdAt: serverTimestamp(),
              updatedAt: serverTimestamp()
            });
            seededCount += 1;
          }
        }
        if (seededCount > 0) await batch.commit();
        res.status(200).json({ ok: true, seededCount });
        return;
      }

      if (action === "upsert") {
        let validated;
        try {
          validated = validatePlanInput(req.body?.plan);
        } catch (validationErr) {
          const err = new Error(validationErr.message);
          err.status = 400;
          throw err;
        }

        await db.runTransaction(async (tx) => {
          const snap = await tx.get(plansCol);
          const allPlans = snap.docs.map((d) => ({ planId: d.id, ...d.data() }));
          const check = canChangePlanAvailability(allPlans, validated.planId, validated.active, false);
          if (!check.allowed) {
            const err = new Error(check.reason);
            err.status = 409;
            throw err;
          }
          const ref = plansCol.doc(validated.planId);
          const existing = snap.docs.find((d) => d.id === validated.planId);
          tx.set(
            ref,
            {
              ...validated,
              updatedBy: decoded.uid,
              createdAt: existing?.data()?.createdAt || serverTimestamp(),
              updatedAt: serverTimestamp()
            },
            { merge: true }
          );
        });
        res.status(200).json({ ok: true, planId: validated.planId });
        return;
      }

      if (action === "toggle") {
        const planId = safeString(req.body?.planId, 40).toLowerCase();
        const active = Boolean(req.body?.active);
        await db.runTransaction(async (tx) => {
          const snap = await tx.get(plansCol);
          const allPlans = snap.docs.map((d) => ({ planId: d.id, ...d.data() }));
          if (!allPlans.some((p) => p.planId === planId)) {
            const err = new Error("Plan not found.");
            err.status = 404;
            throw err;
          }
          const check = canChangePlanAvailability(allPlans, planId, active, false);
          if (!check.allowed) {
            const err = new Error(check.reason);
            err.status = 409;
            throw err;
          }
          tx.update(plansCol.doc(planId), {
            active,
            published: active,
            updatedBy: decoded.uid,
            updatedAt: serverTimestamp()
          });
        });
        res.status(200).json({ ok: true, planId, active });
        return;
      }

      if (action === "delete") {
        const planId = safeString(req.body?.planId, 40).toLowerCase();
        await db.runTransaction(async (tx) => {
          const snap = await tx.get(plansCol);
          const allPlans = snap.docs.map((d) => ({ planId: d.id, ...d.data() }));
          if (!allPlans.some((p) => p.planId === planId)) {
            const err = new Error("Plan not found.");
            err.status = 404;
            throw err;
          }
          const check = canChangePlanAvailability(allPlans, planId, false, true);
          if (!check.allowed) {
            const err = new Error(check.reason);
            err.status = 409;
            throw err;
          }
          tx.delete(plansCol.doc(planId));
        });
        res.status(200).json({ ok: true, deletedPlanId: planId });
        return;
      }

      const err = new Error("Invalid plan action.");
      err.status = 400;
      throw err;
    } catch (err) {
      sendError(res, err);
    }
  }

  async function handleAdminUpdateUserSubscription(req, res) {
    if (applyCors(req, res)) return;
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    try {
      const decoded = await requirePrimaryAdmin(req);
      const targetUid = safeString(req.body?.targetUid, 128);
      const tier = safeString(req.body?.tier, 32).toUpperCase();
      const durationDays = Math.max(0, Math.min(3660, Math.floor(Number(req.body?.durationDays) || 0)));

      if (!targetUid || !VALID_TIERS.has(tier)) {
        const err = new Error("Valid targetUid and tier (NONE, TRIAL_1DAY, PREMIUM_WEEKLY, PREMIUM_MONTHLY, or PREMIUM_YEARLY) are required.");
        err.status = 400;
        throw err;
      }

      const active = tier !== INACTIVE_TIER;
      const defaultDays =
        tier === TRIAL_TIER ? 1
          : tier === "PREMIUM_WEEKLY" ? 7
            : tier === "PREMIUM_YEARLY" ? 365
              : tier === "PREMIUM_MONTHLY" ? 30 : 0;
      const daysToApply = durationDays > 0 ? durationDays : defaultDays;
      const planId = !active ? "" : (tier === TRIAL_TIER ? "trial_1day" : tier.replace("PREMIUM_", "").toLowerCase());
      const planName = planNameForTier(tier);
      const now = nowMs();
      const newExpiryTs = active
        ? fromMillis(now + daysToApply * 24 * 60 * 60 * 1000)
        : fromMillis(now);

      await db.runTransaction(async (tx) => {
        const userRef = db.collection("users").doc(targetUid);
        const subRef = db.collection("subscriptions").doc(targetUid);
        const userSubRef = db.collection("user_subscriptions").doc(targetUid);
        const [userSnap, subSnap, userSubSnap] = await Promise.all([
          tx.get(userRef),
          tx.get(subRef),
          tx.get(userSubRef)
        ]);
        if (!userSnap.exists) {
          const err = new Error("User profile not found.");
          err.status = 404;
          throw err;
        }
        const existingTrialUsed = Boolean(userSubSnap.exists && userSubSnap.data()?.trialUsed === true);
        const existingStartDate =
          userSubSnap.exists && userSubSnap.data()?.startDate
            ? userSubSnap.data().startDate
            : (subSnap.exists && subSnap.data()?.startedAt ? subSnap.data().startedAt : fromMillis(now));

        tx.update(userRef, {
          premiumActive: active,
          subscriptionTier: tier,
          subscriptionExpiresAt: active ? newExpiryTs : null,
          activePlanId: planId,
          updatedAt: serverTimestamp()
        });
        tx.set(
          subRef,
          {
            userId: targetUid,
            tier,
            planId,
            planName,
            status: active ? "ACTIVE" : "REVOKED",
            active,
            expiresAt: newExpiryTs,
            updatedByAdmin: decoded.uid,
            updatedAt: serverTimestamp()
          },
          { merge: true }
        );
        // Mirror updates into Spark `user_subscriptions/{uid}` and never flip trialUsed from true to false.
        tx.set(
          userSubRef,
          {
            userId: targetUid,
            tier,
            planId,
            planName,
            status: active ? "active" : "revoked",
            startDate: existingStartDate,
            endDate: newExpiryTs,
            trialUsed: existingTrialUsed || (active && tier === TRIAL_TIER),
            updatedByAdmin: decoded.uid,
            updatedAt: serverTimestamp()
          },
          { merge: true }
        );
      });

      res.status(200).json({ ok: true, targetUid, tier, active });
    } catch (err) {
      sendError(res, err);
    }
  }

  async function handleAdminMarkRefund(req, res) {
    if (applyCors(req, res)) return;
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    try {
      const decoded = await requirePrimaryAdmin(req);
      const transactionId = safeString(req.body?.transactionId, 120);
      const refundStatus = safeString(req.body?.refundStatus, 30).toUpperCase();
      const refundNote = safeString(req.body?.refundNote, 300);

      if (!transactionId || !["NONE", "REFUND_REQUESTED", "REFUNDED", "REJECTED"].includes(refundStatus)) {
        const err = new Error("Valid transactionId and refundStatus are required.");
        err.status = 400;
        throw err;
      }

      const ref = db.collection("payment_transactions").doc(transactionId);
      const snap = await ref.get();
      if (!snap.exists) {
        const err = new Error("Transaction not found.");
        err.status = 404;
        throw err;
      }
      await ref.update({
        refundStatus,
        refundNote,
        refundUpdatedBy: decoded.uid,
        updatedAt: serverTimestamp()
      });
      res.status(200).json({ ok: true, transactionId, refundStatus });
    } catch (err) {
      sendError(res, err);
    }
  }

  async function runExpireSubscriptions() {
    const nowTs = nowTimestamp();
    const now = nowMs();
    const apiKey = getApiKey();
    const orderExpiryMs = resolveOrderExpiryMs();

    const [expiredSubs, expiredUserSubs, stalePendingOrders, staleProcessingOrders] = await Promise.all([
      db
        .collection("subscriptions")
        .where("active", "==", true)
        .where("expiresAt", "<=", nowTs)
        .limit(200)
        .get(),
      db
        .collection("user_subscriptions")
        .where("status", "==", "active")
        .where("endDate", "<=", nowTs)
        .limit(200)
        .get(),
      db
        .collection("payment_orders")
        .where("status", "==", "PENDING")
        .where("expiresAt", "<=", nowTs)
        .limit(CRON_ORDER_RECONCILE_LIMIT)
        .get(),
      db
        .collection("payment_orders")
        .where("status", "==", "PROCESSING")
        .where("expiresAt", "<=", nowTs)
        .limit(CRON_ORDER_RECONCILE_LIMIT)
        .get()
    ]);

    const candidateUids = new Set();
    for (const doc of expiredSubs.docs) candidateUids.add(doc.id);
    for (const doc of expiredUserSubs.docs) candidateUids.add(doc.id);

    if (candidateUids.size > 0) {
      const uids = Array.from(candidateUids);
      const subMap = new Map();
      const userSubMap = new Map();

      if (typeof db.batchGet === "function") {
        const subRefs = uids.map((uid) => db.collection("subscriptions").doc(uid));
        const userSubRefs = uids.map((uid) => db.collection("user_subscriptions").doc(uid));
        const allSnaps = await db.batchGet([...subRefs, ...userSubRefs]);
        for (let i = 0; i < uids.length; i += 1) {
          subMap.set(uids[i], allSnaps[i]);
          userSubMap.set(uids[i], allSnaps[uids.length + i]);
        }
      } else {
        await Promise.all(
          uids.map(async (uid) => {
            const [sSnap, usSnap] = await Promise.all([
              db.collection("subscriptions").doc(uid).get(),
              db.collection("user_subscriptions").doc(uid).get()
            ]);
            subMap.set(uid, sSnap);
            userSubMap.set(uid, usSnap);
          })
        );
      }

      const batch = db.batch();
      let hasWrites = false;

      for (const uid of uids) {
        const subSnap = subMap.get(uid);
        const userSubSnap = userSubMap.get(uid);
        const subData = subSnap?.exists ? subSnap.data() : null;
        const userSubData = userSubSnap?.exists ? userSubSnap.data() : null;

        const subExpMs = subData && isTimestamp(subData.expiresAt) ? subData.expiresAt.toMillis() : null;
        const userSubExpMs = userSubData && isTimestamp(userSubData.endDate) ? userSubData.endDate.toMillis() : null;

        const subIsExpired = Boolean(subData?.active === true && subExpMs !== null && subExpMs <= now);
        const userSubIsExpired = Boolean(
          userSubData &&
          String(userSubData.status || "").trim().toLowerCase() === "active" &&
          userSubExpMs !== null &&
          userSubExpMs <= now
        );

        if (subIsExpired) {
          batch.update(subSnap.ref, {
            active: false,
            status: "EXPIRED",
            updatedAt: serverTimestamp()
          });
          hasWrites = true;
        }
        if (userSubIsExpired) {
          // Never reset trialUsed when expiring a record.
          batch.update(userSubSnap.ref, {
            status: "expired",
            updatedAt: serverTimestamp()
          });
          hasWrites = true;
        }

        // Only downgrade users/{uid} if neither collection holds an active future entitlement.
        const effective = resolveEffectiveSubscription({
          subData: subIsExpired ? { ...subData, active: false, status: "EXPIRED" } : subData,
          userSubData: userSubIsExpired ? { ...userSubData, status: "expired" } : userSubData,
          isTimestamp,
          nowMs: now
        });

        if (!effective.active && (subIsExpired || userSubIsExpired)) {
          batch.set(
            db.collection("users").doc(uid),
            {
              premiumActive: false,
              subscriptionTier: INACTIVE_TIER,
              activePlanId: "",
              updatedAt: serverTimestamp()
            },
            { merge: true }
          );
          hasWrites = true;
        }
      }

      if (hasWrites) {
        await batch.commit();
      }
    }

    const staleOrderDocs = [];
    const seenOrderIds = new Set();
    for (const doc of [...stalePendingOrders.docs, ...staleProcessingOrders.docs]) {
      if (seenOrderIds.has(doc.id)) continue;
      seenOrderIds.add(doc.id);
      staleOrderDocs.push(doc);
    }

    let expiredOrders = 0;
    let fulfilledDelayedOrders = 0;
    let processingOrders = 0;
    let failedOrders = 0;
    const trialOrdersToRelease = [];
    const planOrdersToRelease = [];

    // Reconcile every stale PENDING/PROCESSING order with FamGateway before changing its status.
    // Keeps history intact and never expires an order while gateway reports PAID or PROCESSING.
    for (const doc of staleOrderDocs.slice(0, CRON_ORDER_RECONCILE_LIMIT)) {
      const order = doc.data();
      const rec = await reconcileOrderWithGateway({
        orderId: doc.id,
        orderRef: doc.ref,
        order,
        apiKey,
        now,
        orderExpiryMs,
        source: "cron-reconcile"
      });
      if (rec.status === "fulfilled" || rec.status === "already_processed" || rec.status === "PAID") {
        fulfilledDelayedOrders += 1;
      } else if (rec.status === "PROCESSING") {
        processingOrders += 1;
      } else if (rec.status === "FAILED") {
        failedOrders += 1;
        if (order.tier === TRIAL_TIER && order.uid) {
          trialOrdersToRelease.push({ uid: order.uid, orderId: doc.id });
        } else if (order.uid && order.planId) {
          planOrdersToRelease.push({ uid: order.uid, planId: order.planId, orderId: doc.id });
        }
      } else if (rec.status === "EXPIRED") {
        expiredOrders += 1;
        if (order.tier === TRIAL_TIER && order.uid) {
          trialOrdersToRelease.push({ uid: order.uid, orderId: doc.id });
        } else if (order.uid && order.planId) {
          planOrdersToRelease.push({ uid: order.uid, planId: order.planId, orderId: doc.id });
        }
      }
    }

    if (trialOrdersToRelease.length > 0 || planOrdersToRelease.length > 0) {
      await batchReleaseOwnedLocks(trialOrdersToRelease, planOrdersToRelease);
    }

    return {
      expiredSubscriptions: expiredSubs.size,
      expiredUserSubscriptions: expiredUserSubs.size,
      expiredOrders,
      fulfilledDelayedOrders,
      processingOrders,
      failedOrders
    };
  }

  return {
    handleCreateFamOrder,
    handleVerifyFamOrder,
    handleFamgatewayWebhook,
    handleCheckMySubscription,
    handleAdminManagePlan,
    handleAdminUpdateUserSubscription,
    handleAdminMarkRefund,
    runExpireSubscriptions
  };
}
