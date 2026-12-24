import http from "node:http";
import { pathToFileURL } from "node:url";

const DEFAULT_PORT = 8080;
const MAX_BODY_BYTES = 1024 * 1024; // 1 MB
const PROD_FIREBASE_PROJECT_ID = "gen-lang-client-0077075850";
const PROD_FIRESTORE_DATABASE_ID =
  "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a";
const DEFAULT_ALLOWED_ORIGINS = [
  "https://gen-lang-client-0077075850.web.app",
  "https://gen-lang-client-0077075850.firebaseapp.com"
];

export const ROUTE_KEYS = Object.freeze([
  "/createFamOrder",
  "/verifyFamOrder",
  "/famgatewayWebhook",
  "/checkMySubscription",
  "/adminManagePlan",
  "/adminUpdateUserSubscription",
  "/adminMarkRefund",
  "/api/payments/famgateway/create-order",
  "/api/payments/famgateway/status",
  "/api/payments/famgateway/webhook",
  "/api/payments/famgateway/subscription",
  "/ai/usage",
  "/ai/tutor",
  "/ai/voice-call",
  "/ai/animated-tutor",
  "/ai/fluency-xray",
  "/ai/lesson-generator",
  "/ai/teacher",
  "/ai/translate",
  "/ai/tts",
  "/gamification/record-activity",
  "/gamification/sync-leaderboard",
  "/account/delete"
]);

const KNOWN_ROUTES = new Set(ROUTE_KEYS);

export function normalizePath(rawPath = "/") {
  let path = String(rawPath || "/").split("?")[0];
  path = path.replace(/\/{2,}/g, "/");
  if (path.length > 1) {
    path = path.replace(/\/+$/, "");
  }
  return path || "/";
}

export function isStagingContext(env = process.env) {
  return String(env?.APP_ENV || "").trim().toLowerCase() === "staging";
}

export function isPaymentsEnabled(env = process.env) {
  const flag = String(env?.PAYMENTS_ENABLED || "").trim().toLowerCase();
  if (flag === "false" || flag === "0" || flag === "off") return false;
  if (flag === "true" || flag === "1" || flag === "on") return true;
  // On Render / standalone hosting, fail closed unless explicitly enabled.
  if (String(env?.RENDER || "").trim().toLowerCase() === "true") return false;
  return true;
}

function parseServiceAccount(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return null;
  const decoded = trimmed.startsWith("{")
    ? trimmed
    : Buffer.from(trimmed, "base64").toString("utf8");
  const parsed = JSON.parse(decoded);
  if (
    !parsed ||
    typeof parsed !== "object" ||
    !parsed.project_id ||
    !parsed.client_email ||
    !parsed.private_key
  ) {
    throw new Error("Missing required service account fields");
  }
  return parsed;
}

export function validateFirebaseEnv(env = process.env) {
  const missing = [];
  const invalid = [];
  const staging = isStagingContext(env);

  let parsedSa = null;
  const rawSa = String(env?.FIREBASE_SERVICE_ACCOUNT_JSON || "").trim();
  if (!rawSa) {
    missing.push("FIREBASE_SERVICE_ACCOUNT_JSON");
  } else {
    try {
      parsedSa = parseServiceAccount(rawSa);
    } catch {
      invalid.push("FIREBASE_SERVICE_ACCOUNT_JSON");
    }
  }

  if (staging) {
    const dbId = String(env?.FIRESTORE_DATABASE_ID || "").trim();
    if (!dbId) {
      missing.push("FIRESTORE_DATABASE_ID");
    } else if (dbId === PROD_FIRESTORE_DATABASE_ID) {
      invalid.push("FIRESTORE_DATABASE_ID (production database disallowed in staging)");
    }
    if (parsedSa && String(parsedSa.project_id || "").trim() === PROD_FIREBASE_PROJECT_ID) {
      invalid.push("FIREBASE_SERVICE_ACCOUNT_JSON (production project disallowed in staging)");
    }
  }

  return {
    ok: missing.length === 0 && invalid.length === 0,
    missing,
    invalid,
    staging
  };
}

export function validateAiEnv(env = process.env) {
  const base = validateFirebaseEnv(env);
  const missing = [...base.missing];
  const invalid = [...base.invalid];
  if (!String(env?.GEMINI_API_KEY || "").trim()) {
    missing.push("GEMINI_API_KEY");
  }
  return { ok: missing.length === 0 && invalid.length === 0, missing, invalid };
}

export function validatePaymentEnv(env = process.env) {
  const base = validateFirebaseEnv(env);
  const missing = [...base.missing];
  const invalid = [...base.invalid];
  const enabled = isPaymentsEnabled(env);

  if (!enabled) {
    invalid.push("PAYMENTS_ENABLED (disabled)");
  } else if (!String(env?.FAMGATEWAY_API_KEY || "").trim()) {
    missing.push("FAMGATEWAY_API_KEY");
  }

  const publicBase = String(env?.PUBLIC_BACKEND_BASE_URL || "").trim();
  if (publicBase && !publicBase.startsWith("https://") && !publicBase.startsWith("http://localhost")) {
    invalid.push("PUBLIC_BACKEND_BASE_URL");
  }

  const webhookUrl = String(env?.FAMGATEWAY_WEBHOOK_URL || "").trim();
  if (webhookUrl && !webhookUrl.startsWith("https://") && !webhookUrl.startsWith("http://localhost")) {
    invalid.push("FAMGATEWAY_WEBHOOK_URL");
  }

  return {
    ok: missing.length === 0 && invalid.length === 0,
    enabled,
    missing,
    invalid
  };
}

function isLocalhostCorsAllowed(env = process.env) {
  const flag = String(env?.ALLOW_LOCALHOST_CORS || "").trim().toLowerCase();
  if (flag === "false" || flag === "0" || flag === "off") return false;
  return flag === "true" || flag === "1" || flag === "on";
}

function collectAllowedOrigins(env = process.env) {
  const set = new Set(isStagingContext(env) ? [] : DEFAULT_ALLOWED_ORIGINS);
  const publicBase = String(env?.PUBLIC_BACKEND_BASE_URL || "").trim().replace(/\/+$/, "");
  if (publicBase.startsWith("https://")) set.add(publicBase);
  const extra = String(env?.ALLOWED_ORIGINS || "")
    .split(",")
    .map((s) => s.trim().replace(/\/+$/, ""))
    .filter(Boolean);
  for (const origin of extra) set.add(origin);
  return set;
}

function applyCorsHeaders(nodeReq, nodeRes, env) {
  const origin = String(nodeReq.headers?.origin || "").trim();
  const allowed = collectAllowedOrigins(env);
  nodeRes.setHeader("Vary", "Origin");
  nodeRes.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  nodeRes.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
  if (
    origin &&
    (allowed.has(origin) ||
      (isLocalhostCorsAllowed(env) && origin.startsWith("http://localhost:")))
  ) {
    nodeRes.setHeader("Access-Control-Allow-Origin", origin);
  }
}

function applySecurityHeaders(nodeRes) {
  nodeRes.setHeader("X-Content-Type-Options", "nosniff");
  nodeRes.setHeader("Cache-Control", "no-store");
}

function readRawBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    let settled = false;
    req.on("data", (chunk) => {
      if (settled) return;
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        settled = true;
        chunks.length = 0;
        reject(new Error("Payload too large"));
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (settled) return;
      settled = true;
      resolve(Buffer.concat(chunks));
    });
    req.on("error", (err) => {
      if (settled) return;
      settled = true;
      reject(err);
    });
  });
}

function adaptResponse(nodeRes) {
  let statusCode = 200;
  return {
    set(name, value) {
      nodeRes.setHeader(name, value);
      return this;
    },
    status(code) {
      statusCode = code;
      nodeRes.statusCode = code;
      return this;
    },
    json(payload) {
      if (!nodeRes.headersSent) {
        nodeRes.statusCode = statusCode;
        nodeRes.setHeader("Content-Type", "application/json; charset=utf-8");
      }
      nodeRes.end(JSON.stringify(payload));
      return this;
    },
    send(body) {
      if (!nodeRes.headersSent) {
        nodeRes.statusCode = statusCode;
      }
      nodeRes.end(body ?? "");
      return this;
    }
  };
}

function isAiRoute(pathname) {
  return pathname.startsWith("/ai/");
}

function isFirebaseOnlyRoute(pathname) {
  return pathname.startsWith("/gamification/") || pathname.startsWith("/account/");
}

function isPaymentMutationRoute(pathname) {
  return (
    pathname === "/createFamOrder" ||
    pathname === "/verifyFamOrder" ||
    pathname === "/famgatewayWebhook" ||
    pathname.startsWith("/api/payments/famgateway/")
  );
}

/**
 * Builds the standalone Node.js 20 HTTP server with injected handlers for testing
 * and lazy production module loading when run on Render / standalone Node hosts.
 */
export function createStandaloneServer({ getRoutes, env = process.env, logger = console }) {
  return http.createServer(async (nodeReq, nodeRes) => {
    const url = new URL(nodeReq.url || "/", "http://localhost");
    const pathname = normalizePath(url.pathname);
    const method = String(nodeReq.method || "GET").toUpperCase();
    const res = adaptResponse(nodeRes);

    applySecurityHeaders(nodeRes);
    applyCorsHeaders(nodeReq, nodeRes, env);

    if (pathname === "/health" && method === "GET") {
      const firebaseCheck = validateFirebaseEnv(env);
      const aiCheck = validateAiEnv(env);
      const paymentCheck = validatePaymentEnv(env);
      const staging = isStagingContext(env);
      const platform = String(env?.RENDER || "").trim().toLowerCase() === "true" ? "render" : "node";

      if (!firebaseCheck.ok || !aiCheck.ok || !paymentCheck.ok) {
        logger.warn?.("Standalone health check reports incomplete configuration", {
          platform,
          environment: staging ? "staging" : "production",
          firebaseMissing: firebaseCheck.missing,
          firebaseInvalid: firebaseCheck.invalid,
          aiMissing: aiCheck.missing,
          aiInvalid: aiCheck.invalid,
          paymentsEnabled: paymentCheck.enabled,
          paymentsMissing: paymentCheck.missing,
          paymentsInvalid: paymentCheck.invalid
        });
      }

      const health = {
        ok: true,
        platform,
        environment: staging ? "staging" : "production",
        firebaseConfigured: firebaseCheck.ok,
        paymentsEnabled: paymentCheck.enabled,
        paymentsConfigured: paymentCheck.ok,
        aiConfigured: aiCheck.ok,
        configured: paymentCheck.ok
      };
      if (staging) {
        health.stagingIsolated = firebaseCheck.ok;
      }
      res.status(200).json(health);
      return;
    }

    if (!KNOWN_ROUTES.has(pathname)) {
      res.status(404).json({ ok: false, error: "Route not found." });
      return;
    }

    if (method === "OPTIONS") {
      res.status(204).send("");
      return;
    }

    if (isPaymentMutationRoute(pathname) && !isPaymentsEnabled(env)) {
      res.status(503).json({
        ok: false,
        error: "Payments are disabled until authorized production merchant configuration is available."
      });
      return;
    }

    const envCheck = isAiRoute(pathname)
      ? validateAiEnv(env)
      : isFirebaseOnlyRoute(pathname)
        ? validateFirebaseEnv(env)
        : validatePaymentEnv(env);

    if (!envCheck.ok) {
      logger.error?.("Standalone backend environment is misconfigured", {
        path: pathname,
        missing: envCheck.missing,
        invalid: envCheck.invalid
      });
      res.status(503).json({
        ok: false,
        error: isAiRoute(pathname)
          ? "AI service is temporarily unavailable due to server configuration."
          : isFirebaseOnlyRoute(pathname)
            ? "Account service is temporarily unavailable due to server configuration."
            : "Payment service is temporarily unavailable due to server configuration."
      });
      return;
    }

    try {
      const routes = await getRoutes();
      const handler = routes[pathname];
      if (!handler) {
        res.status(404).json({ ok: false, error: "Route not found." });
        return;
      }

      const declaredLength = Number(nodeReq.headers["content-length"]);
      if (Number.isFinite(declaredLength) && declaredLength > MAX_BODY_BYTES) {
        nodeRes.setHeader("Connection", "close");
        res.status(413).json({ ok: false, error: "Request payload too large." });
        nodeReq.resume();
        return;
      }

      const rawBody = await readRawBody(nodeReq);
      let parsedBody = {};
      if (rawBody.length > 0) {
        const contentType = String(nodeReq.headers["content-type"] || "").toLowerCase();
        if (contentType.includes("application/json")) {
          parsedBody = JSON.parse(rawBody.toString("utf8"));
          if (parsedBody === null || typeof parsedBody !== "object" || Array.isArray(parsedBody)) {
            res.status(400).json({ ok: false, error: "JSON body must be an object." });
            return;
          }
        }
      }

      const isStatusGetAlias =
        pathname === "/api/payments/famgateway/status" && method === "GET";
      if (isStatusGetAlias) {
        const orderIdParam = url.searchParams.get("order_id") || url.searchParams.get("orderId") || "";
        parsedBody = { orderId: orderIdParam };
      }

      const adaptedReq = {
        method: isStatusGetAlias ? "POST" : method,
        headers: nodeReq.headers,
        query: Object.fromEntries(url.searchParams.entries()),
        rawBody,
        body: parsedBody
      };
      await handler(adaptedReq, res);
    } catch (err) {
      if (err?.message === "Payload too large") {
        nodeRes.setHeader("Connection", "close");
        res.status(413).json({ ok: false, error: "Request payload too large." });
        nodeReq.resume();
        return;
      }
      if (err instanceof SyntaxError) {
        res.status(400).json({ ok: false, error: "Invalid JSON body." });
        return;
      }
      logger.error?.("HTTP server error", { path: pathname, message: err?.message });
      res.status(500).json({ ok: false, error: "Internal server error." });
    }
  });
}

let cachedHandlersPromise = null;
function loadProductionHandlers() {
  if (!cachedHandlersPromise) {
    cachedHandlersPromise = import("./handlers.js").catch((err) => {
      cachedHandlersPromise = null;
      throw err;
    });
  }
  return cachedHandlersPromise;
}

function buildRoutesFromHandlers(h) {
  return {
    "/createFamOrder": h.handleCreateFamOrder,
    "/verifyFamOrder": h.handleVerifyFamOrder,
    "/famgatewayWebhook": h.handleFamgatewayWebhook,
    "/checkMySubscription": h.handleCheckMySubscription,
    "/adminManagePlan": h.handleAdminManagePlan,
    "/adminUpdateUserSubscription": h.handleAdminUpdateUserSubscription,
    "/adminMarkRefund": h.handleAdminMarkRefund,
    "/api/payments/famgateway/create-order": h.handleCreateFamOrder,
    "/api/payments/famgateway/status": h.handleVerifyFamOrder,
    "/api/payments/famgateway/webhook": h.handleFamgatewayWebhook,
    "/api/payments/famgateway/subscription": h.handleCheckMySubscription,
    "/ai/usage": h.handleGetAiUsage,
    "/ai/tutor": h.handleAiTutor,
    "/ai/voice-call": h.handleAiVoiceCall,
    "/ai/animated-tutor": h.handleAiAnimatedTutor,
    "/ai/fluency-xray": h.handleAiFluencyXRay,
    "/ai/lesson-generator": h.handleAiLessonGenerator,
    "/ai/teacher": h.handleAiTeacher,
    "/ai/translate": h.handleAiTranslate,
    "/ai/tts": h.handleAiTts,
    "/gamification/record-activity": h.handleRecordGamificationActivity,
    "/gamification/sync-leaderboard": h.handleSyncLeaderboard,
    "/account/delete": h.handleDeleteMyAccount
  };
}

const isDirectEntry =
  Boolean(process.argv[1]) && import.meta.url === pathToFileURL(process.argv[1]).href;

if (isDirectEntry) {
  const port = Math.max(1, Number(process.env.PORT) || DEFAULT_PORT);
  const server = createStandaloneServer({
    getRoutes: async () => buildRoutesFromHandlers(await loadProductionHandlers()),
    env: process.env
  });

  const expiryTimer = setInterval(() => {
    if (!validateFirebaseEnv(process.env).ok) return;
    loadProductionHandlers()
      .then((h) => h.runExpireSubscriptions())
      .catch((err) => {
        console.error("Scheduled expiry error", { message: err?.message });
      });
  }, 15 * 60 * 1000);
  expiryTimer.unref?.();

  server.listen(port, "0.0.0.0", () => {
    console.log(`SpeakMate AI backend listening on port ${port}`);
  });
}
