import { createNetlifyHandler } from "./adapter.js";

let handlersPromise = null;

/**
 * Lazily imports shared Firebase Admin handlers only after env validation passes,
 * preventing cold-start crashes if Netlify environment variables are not yet set.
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
