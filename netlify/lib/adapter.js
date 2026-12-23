export const MAX_BODY_BYTES = 1024 * 1024; // 1 MB
export const PROD_FIREBASE_PROJECT_ID = "gen-lang-client-0077075850";
export const PROD_FIRESTORE_DATABASE_ID =
  "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a";

const DEFAULT_ALLOWED_ORIGINS = [
  "https://gen-lang-client-0077075850.web.app",
  "https://gen-lang-client-0077075850.firebaseapp.com"
];

export function isStagingContext(env = process.env) {
  const appEnv = String(env?.APP_ENV || "").trim().toLowerCase();
  const ctx = String(env?.CONTEXT || "").trim().toLowerCase();
  return appEnv === "staging" || ctx === "deploy-preview" || ctx === "branch-deploy";
}

export function isPaymentsEnabled(env = process.env) {
  const flag = String(env?.PAYMENTS_ENABLED || "").trim().toLowerCase();
  if (flag === "false" || flag === "0" || flag === "off") {
    return false;
  }
  return true;
}

/**
 * Normalizes a Netlify function request path to match SpeakMate AI backend routes.
 */
export function normalizePath(rawPath = "/") {
  let path = String(rawPath || "/").split("?")[0];
  path = path.replace(/^\/\.netlify\/functions\/api(?=\/|$)/, "");
  path = path.replace(/\/{2,}/g, "/");
  if (path.length > 1) {
    path = path.replace(/\/+$/, "");
  }
  return path || "/";
}

/**
 * Normalizes HTTP header keys to lowercase so lookups like
 * req.headers["x-famgateway-signature"] work consistently on Netlify.
 */
export function normalizeHeaders(rawHeaders = {}, multiValueHeaders = null) {
  const out = {};
  if (rawHeaders && typeof rawHeaders === "object") {
    for (const [key, value] of Object.entries(rawHeaders)) {
      if (value !== undefined && value !== null) {
        out[String(key).toLowerCase()] = String(value);
      }
    }
  }
  if (multiValueHeaders && typeof multiValueHeaders === "object") {
    for (const [key, values] of Object.entries(multiValueHeaders)) {
      const lower = String(key).toLowerCase();
      if (!(lower in out) && Array.isArray(values) && values.length > 0) {
        out[lower] = values.join(", ");
      }
    }
  }
  return out;
}

/**
 * Reconstructs the exact raw request body bytes, respecting Netlify's
 * base64 encoding flag so HMAC-SHA256 webhook verification matches verbatim.
 */
export function readRawBody(event) {
  const raw = event?.body;
  if (raw === undefined || raw === null || raw === "") {
    return Buffer.alloc(0);
  }
  if (Buffer.isBuffer(raw)) {
    return raw;
  }
  return Buffer.from(String(raw), event?.isBase64Encoded ? "base64" : "utf8");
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

function validateFirebaseEnv(env = process.env) {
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

  return {
    ok: missing.length === 0 && invalid.length === 0,
    missing,
    invalid
  };
}

/**
 * Validates required server-side environment variables without ever
 * returning or logging secret values.
 */
export function validateNetlifyEnv(env = process.env) {
  const base = validateFirebaseEnv(env);
  const missing = [...base.missing];
  const invalid = [...base.invalid];

  if (!isPaymentsEnabled(env)) {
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
    missing,
    invalid
  };
}

function isAiRoute(pathname) {
  return String(pathname || "").startsWith("/ai/");
}

function isFirebaseOnlyRoute(pathname) {
  const p = String(pathname || "");
  return p.startsWith("/gamification/") || p.startsWith("/account/");
}

function isLocalhostCorsAllowed(env = process.env) {
  const flag = String(env?.ALLOW_LOCALHOST_CORS || "").trim().toLowerCase();
  if (flag === "false" || flag === "0" || flag === "off") {
    return false;
  }
  if (flag === "true" || flag === "1" || flag === "on") {
    return true;
  }
  const ctx = String(env?.CONTEXT || "").trim().toLowerCase();
  if (ctx === "dev" || ctx === "deploy-preview" || ctx === "branch-deploy") {
    return true;
  }
  return false;
}

function collectAllowedOrigins(env = process.env) {
  const set = new Set(isStagingContext(env) ? [] : DEFAULT_ALLOWED_ORIGINS);
  const siteUrl = String(env?.URL || "").trim().replace(/\/+$/, "");
  if (siteUrl.startsWith("https://")) set.add(siteUrl);
  const publicBase = String(env?.PUBLIC_BACKEND_BASE_URL || "").trim().replace(/\/+$/, "");
  if (publicBase.startsWith("https://")) set.add(publicBase);
  const extra = String(env?.ALLOWED_ORIGINS || "")
    .split(",")
    .map((s) => s.trim().replace(/\/+$/, ""))
    .filter(Boolean);
  for (const origin of extra) set.add(origin);
  return set;
}

function buildQuery(event) {
  if (event?.queryStringParameters && typeof event.queryStringParameters === "object") {
    const q = {};
    for (const [k, v] of Object.entries(event.queryStringParameters)) {
      if (v !== undefined && v !== null) q[k] = String(v);
    }
    return q;
  }
  const rawUrl = String(event?.rawUrl || "");
  const qIndex = rawUrl.indexOf("?");
  if (qIndex === -1) return {};
  return Object.fromEntries(new URLSearchParams(rawUrl.slice(qIndex + 1)).entries());
}

function createResponseCollector() {
  const headers = {
    "x-content-type-options": "nosniff",
    "cache-control": "no-store"
  };
  let statusCode = 200;
  let body = "";
  let sent = false;

  const res = {
    set(name, value) {
      headers[String(name).toLowerCase()] = String(value);
      return this;
    },
    status(code) {
      statusCode = Number(code) || 200;
      return this;
    },
    json(payload) {
      if (!sent) {
        headers["content-type"] = "application/json; charset=utf-8";
        body = JSON.stringify(payload);
        sent = true;
      }
      return this;
    },
    send(raw) {
      if (!sent) {
        body = raw === undefined || raw === null ? "" : String(raw);
        sent = true;
      }
      return this;
    }
  };

  return {
    res,
    toNetlifyResponse() {
      return { statusCode, headers, body };
    }
  };
}

function jsonResponse(statusCode, payload, extraHeaders = {}) {
  return {
    statusCode,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "x-content-type-options": "nosniff",
      "cache-control": "no-store",
      ...extraHeaders
    },
    body: JSON.stringify(payload)
  };
}

function corsHeadersFor(origin, env) {
  const allowed = collectAllowedOrigins(env);
  const headers = {
    vary: "Origin",
    "access-control-allow-methods": "GET, POST, OPTIONS",
    "access-control-allow-headers": "Content-Type, Authorization"
  };
  if (origin && (allowed.has(origin) || (isLocalhostCorsAllowed(env) && origin.startsWith("http://localhost:")))) {
    headers["access-control-allow-origin"] = origin;
  }
  return headers;
}

function resolveRouteHandler(pathname, service) {
  const routes = {
    "/createFamOrder": service.handleCreateFamOrder,
    "/verifyFamOrder": service.handleVerifyFamOrder,
    "/famgatewayWebhook": service.handleFamgatewayWebhook,
    "/checkMySubscription": service.handleCheckMySubscription,
    "/adminManagePlan": service.handleAdminManagePlan,
    "/adminUpdateUserSubscription": service.handleAdminUpdateUserSubscription,
    "/adminMarkRefund": service.handleAdminMarkRefund,
    // REST-style aliases pointing to the exact same verified handlers
    "/api/payments/famgateway/create-order": service.handleCreateFamOrder,
    "/api/payments/famgateway/status": service.handleVerifyFamOrder,
    "/api/payments/famgateway/webhook": service.handleFamgatewayWebhook,
    "/api/payments/famgateway/subscription": service.handleCheckMySubscription,
    // Authenticated Gemini AI proxy routes
    "/ai/usage": service.handleGetAiUsage,
    "/ai/tutor": service.handleAiTutor,
    "/ai/voice-call": service.handleAiVoiceCall,
    "/ai/animated-tutor": service.handleAiAnimatedTutor,
    "/ai/fluency-xray": service.handleAiFluencyXRay,
    "/ai/lesson-generator": service.handleAiLessonGenerator,
    "/ai/teacher": service.handleAiTeacher,
    "/ai/translate": service.handleAiTranslate,
    "/ai/tts": service.handleAiTts,
    // Server-authoritative gamification & privacy account deletion routes
    "/gamification/record-activity": service.handleRecordGamificationActivity,
    "/gamification/sync-leaderboard": service.handleSyncLeaderboard,
    "/account/delete": service.handleDeleteMyAccount
  };
  return routes[pathname] || null;
}

const KNOWN_ROUTES = new Set([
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

/**
 * Creates a Netlify Lambda-style handler wrapping SpeakMate AI's shared payment service.
 * Dependencies are injected so unit tests run cleanly without live Firebase credentials.
 */
export function createNetlifyHandler({ getService, env = process.env, logger = console }) {
  return async function netlifyHandler(event = {}) {
    const method = String(event.httpMethod || event.method || "GET").toUpperCase();
    const pathname = normalizePath(event.path || event.rawUrl || "/");
    const headers = normalizeHeaders(event.headers, event.multiValueHeaders);
    const origin = headers.origin || "";
    const query = buildQuery(event);

    if (pathname === "/health" && method === "GET") {
      const paymentCheck = validateNetlifyEnv(env);
      const aiCheck = validateAiEnv(env);
      const staging = isStagingContext(env);
      if (!paymentCheck.ok || !aiCheck.ok) {
        logger.warn?.("Netlify health check reports incomplete configuration", {
          environment: staging ? "staging" : "production",
          paymentsMissing: paymentCheck.missing,
          paymentsInvalid: paymentCheck.invalid,
          aiMissing: aiCheck.missing,
          aiInvalid: aiCheck.invalid
        });
      }
      const healthBody = {
        ok: true,
        platform: "netlify",
        environment: staging ? "staging" : "production",
        configured: paymentCheck.ok,
        paymentsConfigured: paymentCheck.ok,
        aiConfigured: aiCheck.ok
      };
      if (staging) {
        healthBody.stagingIsolated = validateFirebaseEnv(env).ok;
      }
      if (!isPaymentsEnabled(env)) {
        healthBody.paymentsEnabled = false;
      }
      return jsonResponse(200, healthBody, corsHeadersFor(origin, env));
    }

    if (!KNOWN_ROUTES.has(pathname)) {
      return jsonResponse(
        404,
        { ok: false, error: "Route not found." },
        corsHeadersFor(origin, env)
      );
    }

    if (method === "OPTIONS") {
      return {
        statusCode: 204,
        headers: {
          "x-content-type-options": "nosniff",
          "cache-control": "no-store",
          ...corsHeadersFor(origin, env)
        },
        body: ""
      };
    }

    const aiRequest = isAiRoute(pathname);
    const firebaseOnlyRequest = isFirebaseOnlyRoute(pathname);
    const paymentMutationRoute =
      pathname === "/createFamOrder" ||
      pathname === "/verifyFamOrder" ||
      pathname === "/famgatewayWebhook" ||
      pathname.startsWith("/api/payments/famgateway/");

    if (paymentMutationRoute && !isPaymentsEnabled(env)) {
      return jsonResponse(
        503,
        {
          ok: false,
          error: "Payments are disabled in this environment until sandbox credentials are configured."
        },
        corsHeadersFor(origin, env)
      );
    }

    const envCheck = aiRequest
      ? validateAiEnv(env)
      : firebaseOnlyRequest
        ? validateFirebaseEnv(env)
        : validateNetlifyEnv(env);
    if (!envCheck.ok) {
      logger.error?.(
        aiRequest
          ? "Netlify AI proxy environment is misconfigured"
          : firebaseOnlyRequest
            ? "Netlify Firebase environment is misconfigured"
            : "Netlify backend environment is misconfigured",
        {
          missing: envCheck.missing,
          invalid: envCheck.invalid
        }
      );
      return jsonResponse(
        503,
        {
          ok: false,
          error: aiRequest
            ? "AI service is temporarily unavailable due to server configuration."
            : firebaseOnlyRequest
              ? "Account service is temporarily unavailable due to server configuration."
              : "Payment service is temporarily unavailable due to server configuration."
        },
        corsHeadersFor(origin, env)
      );
    }

    try {
      const rawBody = readRawBody(event);
      if (rawBody.length > MAX_BODY_BYTES) {
        return jsonResponse(
          413,
          { ok: false, error: "Request payload too large." },
          corsHeadersFor(origin, env)
        );
      }

      let parsedBody = {};
      if (rawBody.length > 0) {
        const contentType = String(headers["content-type"] || "").toLowerCase();
        if (contentType.includes("application/json") || contentType === "") {
          parsedBody = JSON.parse(rawBody.toString("utf8"));
          if (parsedBody === null || typeof parsedBody !== "object") {
            return jsonResponse(
              400,
              { ok: false, error: "JSON body must be an object." },
              corsHeadersFor(origin, env)
            );
          }
        }
      }

      const isStatusGetAlias =
        pathname === "/api/payments/famgateway/status" && method === "GET";
      if (isStatusGetAlias) {
        const orderIdParam = query.order_id || query.orderId || "";
        parsedBody = { orderId: orderIdParam };
      }

      const service = await getService();
      const handler = resolveRouteHandler(pathname, service);
      const collector = createResponseCollector();

      await handler(
        {
          method: isStatusGetAlias ? "POST" : method,
          headers,
          query,
          rawBody,
          body: parsedBody
        },
        collector.res
      );

      return collector.toNetlifyResponse();
    } catch (err) {
      if (err instanceof SyntaxError) {
        return jsonResponse(
          400,
          { ok: false, error: "Invalid JSON body." },
          corsHeadersFor(origin, env)
        );
      }
      logger.error?.("Netlify handler error", {
        path: pathname,
        method,
        message: err?.message
      });
      return jsonResponse(
        500,
        { ok: false, error: "Internal server error." },
        corsHeadersFor(origin, env)
      );
    }
  };
}
