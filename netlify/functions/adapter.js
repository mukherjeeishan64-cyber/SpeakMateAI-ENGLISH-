export const MAX_BODY_BYTES = 1024 * 1024; // 1 MB

const DEFAULT_ALLOWED_ORIGINS = [
  "https://gen-lang-client-0077075850.web.app",
  "https://gen-lang-client-0077075850.firebaseapp.com"
];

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

/**
 * Validates required server-side environment variables without ever
 * returning or logging secret values.
 */
export function validateNetlifyEnv(env = process.env) {
  const missing = [];
  const invalid = [];

  if (!String(env?.FAMGATEWAY_API_KEY || "").trim()) {
    missing.push("FAMGATEWAY_API_KEY");
  }

  const rawSa = String(env?.FIREBASE_SERVICE_ACCOUNT_JSON || "").trim();
  if (!rawSa) {
    missing.push("FIREBASE_SERVICE_ACCOUNT_JSON");
  } else {
    try {
      parseServiceAccount(rawSa);
    } catch {
      invalid.push("FIREBASE_SERVICE_ACCOUNT_JSON");
    }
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

function collectAllowedOrigins(env = process.env) {
  const set = new Set(DEFAULT_ALLOWED_ORIGINS);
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
  if (origin && (allowed.has(origin) || origin.startsWith("http://localhost:"))) {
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
    "/api/payments/famgateway/subscription": service.handleCheckMySubscription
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
  "/api/payments/famgateway/subscription"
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
      const envCheck = validateNetlifyEnv(env);
      if (!envCheck.ok) {
        logger.warn?.("Netlify health check reports incomplete configuration", {
          missing: envCheck.missing,
          invalid: envCheck.invalid
        });
      }
      return jsonResponse(
        200,
        {
          ok: true,
          platform: "netlify",
          configured: envCheck.ok
        },
        corsHeadersFor(origin, env)
      );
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

    const envCheck = validateNetlifyEnv(env);
    if (!envCheck.ok) {
      logger.error?.("Netlify backend environment is misconfigured", {
        missing: envCheck.missing,
        invalid: envCheck.invalid
      });
      return jsonResponse(
        503,
        {
          ok: false,
          error: "Payment service is temporarily unavailable due to server configuration."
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
