import { createNetlifyHandler } from "../lib/adapter.js";

let handlersPromise = null;

/**
 * Production Netlify serverless entry point wrapping SpeakMate AI's shared
 * Firebase Admin + FamGateway payment handlers (functions/handlers.js).
 *
 * Lazily imports shared handlers only after validating required server-side
 * environment variables (FAMGATEWAY_API_KEY, FIREBASE_SERVICE_ACCOUNT_JSON,
 * PUBLIC_BACKEND_BASE_URL, FAMGATEWAY_WEBHOOK_URL, ALLOWED_ORIGINS), so cold
 * starts with missing config return a clean 503 instead of crashing.
 */
async function loadSharedHandlers() {
  if (!handlersPromise) {
    const netlifyUrl = String(process.env.URL || "").trim().replace(/\/+$/, "");
    if (netlifyUrl.startsWith("https://")) {
      if (!process.env.PUBLIC_BACKEND_BASE_URL) {
        process.env.PUBLIC_BACKEND_BASE_URL = netlifyUrl;
      }
      const origins = String(process.env.ALLOWED_ORIGINS || "")
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);
      if (!origins.includes(netlifyUrl)) {
        origins.push(netlifyUrl);
        process.env.ALLOWED_ORIGINS = origins.join(",");
      }
    }

    handlersPromise = import("../../functions/handlers.js").catch((err) => {
      handlersPromise = null;
      throw err;
    });
  }
  return handlersPromise;
}

export const handler = createNetlifyHandler({
  getService: loadSharedHandlers,
  env: process.env,
  logger: console
});
