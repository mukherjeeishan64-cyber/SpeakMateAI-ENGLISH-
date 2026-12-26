import {
  collectAllowedOrigins,
  isLocalhostCorsAllowed,
  isPaymentsEnabled,
  isStagingContext,
  validateAiEnv,
  validateFirebaseEnv,
  validatePaymentEnv
} from "./env.js";
import { buildRoutesFromHandlers, createWorkerHandlers } from "./handlers.js";

export const MAX_BODY_BYTES = 1024 * 1024; // 1 MB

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
  "/account/delete",
  "/app-update.json",
  "/api/app-update"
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

function isAiRoute(pathname) {
  return pathname.startsWith("/ai/");
}

function isFirebaseOnlyRoute(pathname) {
  return (
    pathname.startsWith("/gamification/") ||
    pathname.startsWith("/account/") ||
    pathname === "/app-update.json" ||
    pathname === "/api/app-update"
  );
}

function isPaymentMutationRoute(pathname) {
  return (
    pathname === "/createFamOrder" ||
    pathname === "/verifyFamOrder" ||
    pathname === "/famgatewayWebhook" ||
    pathname.startsWith("/api/payments/famgateway/")
  );
}

function buildBaseHeaders(request, env) {
  const headers = new Headers();
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("Cache-Control", "no-store");
  headers.set("Vary", "Origin");
  headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  headers.set("Access-Control-Allow-Headers", "Content-Type, Authorization");

  const origin = String(request.headers.get("origin") || "").trim();
  const allowed = collectAllowedOrigins(env);
  if (
    origin &&
    (allowed.has(origin) ||
      (isLocalhostCorsAllowed(env) && origin.startsWith("http://localhost:")))
  ) {
    headers.set("Access-Control-Allow-Origin", origin);
  }
  return headers;
}

function createResponseAdapter(headers) {
  let statusCode = 200;
  let body = null;
  return {
    set(name, value) {
      headers.set(name, String(value));
      return this;
    },
    status(code) {
      statusCode = code;
      return this;
    },
    json(payload) {
      headers.set("Content-Type", "application/json; charset=utf-8");
      body = JSON.stringify(payload);
      return this;
    },
    send(raw) {
      body = raw ?? "";
      return this;
    },
    toResponse() {
      return new Response(statusCode === 204 ? null : body, {
        status: statusCode,
        headers
      });
    }
  };
}

function headersToLowerObject(requestHeaders) {
  const out = {};
  for (const [k, v] of requestHeaders.entries()) {
    out[k.toLowerCase()] = v;
  }
  return out;
}

async function readRawBodyBytes(request, maxBytes = MAX_BODY_BYTES) {
  const contentLengthHeader = request.headers.get("content-length");
  if (contentLengthHeader !== null && contentLengthHeader !== "") {
    const declaredLength = Number(contentLengthHeader);
    if (Number.isFinite(declaredLength) && declaredLength > maxBytes) {
      const err = new Error("Payload too large");
      err.status = 413;
      throw err;
    }
  }

  if (!request.body) {
    return new Uint8Array(0);
  }

  const reader = request.body.getReader();
  const chunks = [];
  let total = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    if (!value) continue;
    total += value.byteLength;
    if (total > maxBytes) {
      try {
        await reader.cancel();
      } catch {
        // Ignore cancel failures
      }
      const err = new Error("Payload too large");
      err.status = 413;
      throw err;
    }
    chunks.push(value);
  }

  const combined = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    combined.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return combined;
}

const utf8Decoder = new TextDecoder("utf-8");

/**
 * Creates a testable Cloudflare Worker `{ fetch, scheduled }` app with
 * optional injected handler factory for automated tests.
 */
export function createWorkerApp({
  getHandlers = (env) => createWorkerHandlers(env),
  logger = console
} = {}) {
  return {
    async fetch(request, env = {}) {
      const url = new URL(request.url);
      const pathname = normalizePath(url.pathname);
      const method = String(request.method || "GET").toUpperCase();
      const headers = buildBaseHeaders(request, env);
      const res = createResponseAdapter(headers);

      if (pathname === "/health" && method === "GET") {
        const firebaseCheck = validateFirebaseEnv(env);
        const aiCheck = validateAiEnv(env);
        const paymentCheck = validatePaymentEnv(env);
        const staging = isStagingContext(env);

        if (!firebaseCheck.ok || !aiCheck.ok || !paymentCheck.ok) {
          logger.warn?.("Worker health check reports incomplete configuration", {
            platform: "cloudflare-workers",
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
          platform: "cloudflare-workers",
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
        return res.status(200).json(health).toResponse();
      }

      if (!KNOWN_ROUTES.has(pathname)) {
        return res.status(404).json({ ok: false, error: "Route not found." }).toResponse();
      }

      if (method === "OPTIONS") {
        return res.status(204).send("").toResponse();
      }

      if (isPaymentMutationRoute(pathname) && !isPaymentsEnabled(env)) {
        return res
          .status(503)
          .json({
            ok: false,
            error: "Payments are disabled until authorized production merchant configuration is available."
          })
          .toResponse();
      }

      const envCheck = isAiRoute(pathname)
        ? validateAiEnv(env)
        : isFirebaseOnlyRoute(pathname)
          ? validateFirebaseEnv(env)
          : validatePaymentEnv(env);

      if (!envCheck.ok) {
        logger.error?.("Worker environment is misconfigured", {
          path: pathname,
          missing: envCheck.missing,
          invalid: envCheck.invalid
        });
        return res
          .status(503)
          .json({
            ok: false,
            error: isAiRoute(pathname)
              ? "AI service is temporarily unavailable due to server configuration."
              : isFirebaseOnlyRoute(pathname)
                ? "Account service is temporarily unavailable due to server configuration."
                : "Payment service is temporarily unavailable due to server configuration."
          })
          .toResponse();
      }

      try {
        const handlers = await getHandlers(env);
        const routes = buildRoutesFromHandlers(handlers);
        const handler = routes[pathname];
        if (!handler) {
          return res.status(404).json({ ok: false, error: "Route not found." }).toResponse();
        }

        const rawBody = await readRawBodyBytes(request, MAX_BODY_BYTES);
        let parsedBody = {};
        if (rawBody.byteLength > 0) {
          const contentType = String(request.headers.get("content-type") || "").toLowerCase();
          if (contentType.includes("application/json")) {
            parsedBody = JSON.parse(utf8Decoder.decode(rawBody));
            if (parsedBody === null || typeof parsedBody !== "object" || Array.isArray(parsedBody)) {
              return res.status(400).json({ ok: false, error: "JSON body must be an object." }).toResponse();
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
          headers: headersToLowerObject(request.headers),
          query: Object.fromEntries(url.searchParams.entries()),
          rawBody,
          body: parsedBody
        };
        await handler(adaptedReq, res);
        return res.toResponse();
      } catch (err) {
        if (err?.status === 413 || err?.message === "Payload too large") {
          return res.status(413).json({ ok: false, error: "Request payload too large." }).toResponse();
        }
        if (err instanceof SyntaxError) {
          return res.status(400).json({ ok: false, error: "Invalid JSON body." }).toResponse();
        }
        logger.error?.("Worker error", { path: pathname, message: err?.message });
        return res.status(500).json({ ok: false, error: "Internal server error." }).toResponse();
      }
    },

    async scheduled(_event, env = {}, ctx = null) {
      const work = (async () => {
        if (!validateFirebaseEnv(env).ok) {
          logger.warn?.("Skipping scheduled subscription expiry because Firebase config is incomplete");
          return { skipped: true };
        }
        const handlers = await getHandlers(env);
        const result = await handlers.runExpireSubscriptions();
        logger.log?.("Scheduled subscription expiry completed", result);
        return result;
      })().catch((err) => {
        logger.error?.("Scheduled expiry error", { message: err?.message });
        throw err;
      });

      if (ctx && typeof ctx.waitUntil === "function") {
        ctx.waitUntil(work);
      }
      return work;
    }
  };
}

export default createWorkerApp();
