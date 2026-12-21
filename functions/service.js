import {
  buildDefaultPlans,
  canChangePlanAvailability,
  computeStackedExpiry,
  isSubscriptionCurrentlyActive,
  normalizeFamGatewayStatus,
  safeString,
  validatePayableIncrement,
  validatePlanInput,
  validateReportedPaymentAmount,
  verifyWebhookSignature
} from "./core.js";

const FAMGATEWAY_BASE_URL = "https://famgateway.in";

/**
 * Pure, dependency-injected payment service shared by both Firebase Cloud Functions
 * (functions/index.js) and the standalone Node.js server (functions/server.js).
 * All secrets are read strictly via getApiKey() from process.env on the server.
 */
export function createPaymentService({
  db,
  auth,
  serverTimestamp,
  fromMillis,
  nowTimestamp,
  isTimestamp,
  fetchFn = globalThis.fetch,
  getApiKey = () => String(process.env.FAMGATEWAY_API_KEY || "").trim() || null,
  getWebhookUrl,
  getAllowedOrigins,
  primaryAdminEmail = "ishanmukherjee60@gmail.com",
  nowMs = () => Date.now(),
  logWarn = console.warn,
  logError = console.error
}) {
  function applyCors(req, res) {
    const origin = req.headers?.origin;
    const allowed = getAllowedOrigins();
    if (origin && (allowed.has(origin) || origin.startsWith("http://localhost:"))) {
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
      return await auth.verifyIdToken(token);
    } catch {
      const err = new Error("Invalid or expired authentication token.");
      err.status = 401;
      throw err;
    }
  }

  async function isAdminDecodedToken(decoded) {
    if (!decoded) return false;
    if (
      decoded.email_verified === true &&
      String(decoded.email || "").toLowerCase() === primaryAdminEmail.toLowerCase()
    ) {
      return true;
    }
    const staffSnap = await db.collection("admins").doc(decoded.uid).get();
    return staffSnap.exists;
  }

  async function requireAdmin(req) {
    const decoded = await requireAuth(req);
    const ok = await isAdminDecodedToken(decoded);
    if (!ok) {
      const err = new Error("Administrator permission required.");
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
    res.status(status).json({
      ok: false,
      error: status >= 500 ? "Server error. Please try again." : (err?.message || "Request failed.")
    });
  }

  async function ensureDefaultPlansExist() {
    const plansCol = db.collection("subscription_plans");
    const snap = await plansCol.limit(1).get();
    if (!snap.empty) return;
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
          expiresAtMs: order.grantedExpiresAtMs || null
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

      const userRef = db.collection("users").doc(order.uid);
      const subRef = db.collection("subscriptions").doc(order.uid);
      const [userSnap, subSnap] = await Promise.all([tx.get(userRef), tx.get(subRef)]);

      const now = nowMs();
      const existingExpiryMs =
        subSnap.exists && isTimestamp(subSnap.data().expiresAt)
          ? subSnap.data().expiresAt.toMillis()
          : (userSnap.exists && isTimestamp(userSnap.data().subscriptionExpiresAt)
            ? userSnap.data().subscriptionExpiresAt.toMillis()
            : 0);

      const newExpiryMs = computeStackedExpiry(existingExpiryMs, order.durationDays, now);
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

      tx.set(
        subRef,
        {
          userId: order.uid,
          planId: order.planId,
          planName: order.planName,
          tier: order.tier,
          status: "ACTIVE",
          active: true,
          startedAt: subSnap.exists && subSnap.data().startedAt ? subSnap.data().startedAt : fromMillis(now),
          expiresAt: newExpiryTs,
          lastOrderId: orderId,
          lastAmountInr: order.amountInr,
          lastPaidAmountInr: amountCheck.paidAmountInr,
          lastUtr: cleanUtr,
          fairUseDailyAiLimit: order.fairUseDailyAiLimit || 200,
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

      const plansSnap = await db.collection("subscription_plans").get();
      const activePlans = plansSnap.docs
        .map((d) => ({ planId: d.id, ...d.data() }))
        .filter((p) => p.active === true);

      if (activePlans.length === 0) {
        const err = new Error("No subscription plans are currently available. Please try again later.");
        err.status = 503;
        throw err;
      }

      const plan = activePlans.find((p) => p.planId === planId);
      if (!plan) {
        const err = new Error("This subscription plan is no longer active. Please pick another available plan.");
        err.status = 409;
        throw err;
      }

      const userSnap = await db.collection("users").doc(decoded.uid).get();
      const customerName = safeString(
        userSnap.exists ? userSnap.data().username : (decoded.name || "SpeakMate Learner"),
        60
      );
      const customerEmail = safeString(decoded.email || "", 120);

      const fgRes = await fetchFamGatewayJson(`${FAMGATEWAY_BASE_URL}/api/create-order`, {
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

      const data = fgRes.json?.data;
      if (!fgRes.ok || fgRes.json?.status !== "success" || !data?.order_id) {
        logWarn("FamGateway create-order failed", { status: fgRes.status });
        const err = new Error("Could not create UPI payment session. Please try again.");
        err.status = 502;
        throw err;
      }

      const orderId = safeString(data.order_id, 64);
      const payableCheck = validatePayableIncrement(plan.priceInr, data.payable_amount);
      if (!payableCheck.valid) {
        logWarn("FamGateway returned invalid payable_amount", {
          reason: payableCheck.reason,
          baseInr: Number(plan.priceInr)
        });
        const err = new Error("Payment provider returned an invalid payable amount. Please try again.");
        err.status = 502;
        throw err;
      }

      const expiresAtMs = nowMs() + 10 * 60 * 1000;

      await db.collection("payment_orders").doc(orderId).set({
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
        expiresAt: fromMillis(expiresAtMs),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });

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
      const admin = await isAdminDecodedToken(decoded);
      if (order.uid !== decoded.uid && !admin) {
        const err = new Error("You do not have permission to verify this order.");
        err.status = 403;
        throw err;
      }

      if (order.status === "PAID") {
        res.status(200).json({
          ok: true,
          status: "PAID",
          orderId,
          tier: order.tier,
          utr: order.utr || "",
          expiresAtMs: order.grantedExpiresAtMs || null
        });
        return;
      }

      const apiKey = getApiKey();
      if (!apiKey) {
        const err = new Error("FAMGATEWAY_API_KEY is not configured in server environment variables.");
        err.status = 503;
        throw err;
      }

      const verifyUrl =
        `${FAMGATEWAY_BASE_URL}/api/verify-order.php?order_id=${encodeURIComponent(orderId)}`;
      const fgRes = await fetchFamGatewayJson(verifyUrl, {
        method: "GET",
        headers: { "X-Api-Key": apiKey }
      });

      if (!fgRes.ok || !fgRes.json) {
        res.status(200).json({
          ok: true,
          status: order.status || "PENDING",
          orderId,
          message: "Payment verification is still pending. Please try again in a moment."
        });
        return;
      }

      const normalized = normalizeFamGatewayStatus(fgRes.json);
      const payloadData = fgRes.json.data || fgRes.json;

      if (normalized === "PAID") {
        const result = await fulfillVerifiedOrder({
          orderId,
          reportedAmount: payloadData.amount,
          reportedPayableAmount: payloadData.payable_amount,
          utr: payloadData.utr,
          gatewayTxnId: payloadData.transaction_id,
          senderName: payloadData.sender_name,
          paymentTime: payloadData.payment_time,
          source: "verify-api"
        });

        if (result.status === "fulfilled" || result.status === "already_processed") {
          res.status(200).json({
            ok: true,
            status: "PAID",
            orderId,
            tier: result.tier,
            utr: result.utr || payloadData.utr || "",
            expiresAtMs: result.expiresAtMs
          });
          return;
        }
        res.status(409).json({
          ok: false,
          status: "FAILED",
          error: result.status === "amount_mismatch"
            ? "Payment amount did not match order amount. Contact support."
            : "Duplicate transaction detected. Contact support."
        });
        return;
      }

      if (normalized === "EXPIRED" || normalized === "FAILED") {
        await orderRef.update({
          status: normalized,
          updatedAt: serverTimestamp()
        });
      }

      res.status(200).json({
        ok: true,
        status: normalized,
        orderId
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
      if (!verifyWebhookSignature(req.rawBody, signature, apiKey)) {
        logWarn("Rejected invalid FamGateway webhook signature");
        res.status(401).json({ error: "Invalid webhook signature" });
        return;
      }

      const payload = req.body || {};
      const eventName = safeString(payload.event, 60).toLowerCase();
      if (eventName !== "payment.success") {
        res.status(200).json({ status: "ignored" });
        return;
      }

      const orderId = safeString(payload.order_id, 64);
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
      if (result.status === "amount_mismatch" || result.status === "duplicate_utr") {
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
    try {
      const decoded = await requireAuth(req);
      const userRef = db.collection("users").doc(decoded.uid);
      const subRef = db.collection("subscriptions").doc(decoded.uid);
      const now = nowMs();

      const result = await db.runTransaction(async (tx) => {
        const [userSnap, subSnap] = await Promise.all([tx.get(userRef), tx.get(subRef)]);
        const sub = subSnap.exists ? subSnap.data() : null;
        const user = userSnap.exists ? userSnap.data() : null;

        const expiresAtMs =
          sub?.expiresAt && isTimestamp(sub.expiresAt)
            ? sub.expiresAt.toMillis()
            : (user?.subscriptionExpiresAt && isTimestamp(user.subscriptionExpiresAt)
              ? user.subscriptionExpiresAt.toMillis()
              : null);

        const active = isSubscriptionCurrentlyActive(
          Boolean(sub?.active ?? user?.premiumActive),
          expiresAtMs,
          now
        );

        if (!active && (user?.premiumActive === true || sub?.active === true)) {
          if (userSnap.exists) {
            tx.update(userRef, {
              premiumActive: false,
              subscriptionTier: "FREE",
              activePlanId: "",
              updatedAt: serverTimestamp()
            });
          }
          if (subSnap.exists) {
            tx.update(subRef, {
              active: false,
              status: "EXPIRED",
              updatedAt: serverTimestamp()
            });
          }
        }

        return {
          premiumActive: active,
          subscriptionTier: active ? (sub?.tier || user?.subscriptionTier || "FREE") : "FREE",
          planId: active ? (sub?.planId || user?.activePlanId || "") : "",
          expiresAtMs
        };
      });

      res.status(200).json({ ok: true, ...result });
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
      const decoded = await requireAdmin(req);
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
      const decoded = await requireAdmin(req);
      const targetUid = safeString(req.body?.targetUid, 128);
      const tier = safeString(req.body?.tier, 32).toUpperCase();
      const durationDays = Math.max(0, Math.min(3660, Math.floor(Number(req.body?.durationDays) || 0)));

      if (!targetUid || !["FREE", "PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY"].includes(tier)) {
        const err = new Error("Valid targetUid and tier are required.");
        err.status = 400;
        throw err;
      }

      const active = tier !== "FREE";
      const defaultDays =
        tier === "PREMIUM_WEEKLY" ? 7 : tier === "PREMIUM_YEARLY" ? 365 : tier === "PREMIUM_MONTHLY" ? 30 : 0;
      const daysToApply = durationDays > 0 ? durationDays : defaultDays;
      const now = nowMs();
      const newExpiryTs = active
        ? fromMillis(now + daysToApply * 24 * 60 * 60 * 1000)
        : fromMillis(now);

      await db.runTransaction(async (tx) => {
        const userRef = db.collection("users").doc(targetUid);
        const subRef = db.collection("subscriptions").doc(targetUid);
        const userSnap = await tx.get(userRef);
        if (!userSnap.exists) {
          const err = new Error("User profile not found.");
          err.status = 404;
          throw err;
        }
        tx.update(userRef, {
          premiumActive: active,
          subscriptionTier: tier,
          subscriptionExpiresAt: active ? newExpiryTs : null,
          activePlanId: active ? tier.replace("PREMIUM_", "").toLowerCase() : "",
          updatedAt: serverTimestamp()
        });
        tx.set(
          subRef,
          {
            userId: targetUid,
            tier,
            planId: active ? tier.replace("PREMIUM_", "").toLowerCase() : "",
            planName: active ? tier.replace("_", " ") : "Free",
            status: active ? "ACTIVE" : "REVOKED",
            active,
            expiresAt: newExpiryTs,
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
      const decoded = await requireAdmin(req);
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

    const expiredSubs = await db
      .collection("subscriptions")
      .where("active", "==", true)
      .where("expiresAt", "<=", nowTs)
      .limit(200)
      .get();

    if (!expiredSubs.empty) {
      const batch = db.batch();
      for (const doc of expiredSubs.docs) {
        batch.update(doc.ref, {
          active: false,
          status: "EXPIRED",
          updatedAt: serverTimestamp()
        });
        batch.set(
          db.collection("users").doc(doc.id),
          {
            premiumActive: false,
            subscriptionTier: "FREE",
            activePlanId: "",
            updatedAt: serverTimestamp()
          },
          { merge: true }
        );
      }
      await batch.commit();
    }

    const staleOrders = await db
      .collection("payment_orders")
      .where("status", "==", "PENDING")
      .where("expiresAt", "<=", nowTs)
      .limit(200)
      .get();

    if (!staleOrders.empty) {
      const batch = db.batch();
      for (const doc of staleOrders.docs) {
        batch.update(doc.ref, {
          status: "EXPIRED",
          updatedAt: serverTimestamp()
        });
      }
      await batch.commit();
    }

    return {
      expiredSubscriptions: expiredSubs.size,
      expiredOrders: staleOrders.size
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
