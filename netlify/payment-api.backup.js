import { createNetlifyHandler } from "./functions/adapter.js";

let handlersPromise = null;

/**
 * Backup of the full production Netlify handler (Firebase Admin + FamGateway HMAC verification).
 * Stored outside netlify/functions/ so Netlify does not bundle it while diagnosing 404s.
 *
 * To restore production payments after verifying webhook delivery:
 * 1. Move/copy this logic back into netlify/functions/api.js (updating imports to ./adapter.js and ../../functions/handlers.js).
 * 2. Ensure `firebase-admin` is installed in Netlify's build (e.g. `cd netlify/functions && npm install` in netlify.toml).
 */
async function loadSharedHandlers() {
  if (!handlersPromise) {
    // Automatically derive PUBLIC_BACKEND_BASE_URL from Netlify's injected HTTPS URL when unset.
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

    handlersPromise = import("../functions/handlers.js").catch((err) => {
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
