import { base64ToBytes, bytesToUtf8 } from "./crypto.js";

export const PROD_FIREBASE_PROJECT_ID = "gen-lang-client-0077075850";
export const PROD_FIRESTORE_DATABASE_ID =
  "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a";
export const DEFAULT_PRIMARY_ADMIN_EMAIL = "ishanmukherjee60@gmail.com";
export const DEFAULT_TRIAL_CUTOFF_ISO = "2026-12-22T06:00:00Z";
export const DEFAULT_ALLOWED_ORIGINS = Object.freeze([
  "https://gen-lang-client-0077075850.web.app",
  "https://gen-lang-client-0077075850.firebaseapp.com"
]);

export const DEFAULT_FAST_MODEL = "gemini-3.5-flash-lite";
export const DEFAULT_DEEP_MODEL = "gemini-4-hydrogen";
export const DEFAULT_TTS_MODEL = "gemini-3.8-flash-tts";
export const DEFAULT_TTS_FALLBACK_MODEL = "gemini-3.8-flash-lite-tts";

export function isStagingContext(env = {}) {
  return String(env?.APP_ENV || "").trim().toLowerCase() === "staging";
}

/**
 * On Cloudflare Workers, payments FAIL CLOSED unless explicitly enabled.
 */
export function isPaymentsEnabled(env = {}) {
  const flag = String(env?.PAYMENTS_ENABLED || "").trim().toLowerCase();
  if (flag === "true" || flag === "1" || flag === "on") return true;
  return false;
}

export function isLocalhostCorsAllowed(env = {}) {
  const flag = String(env?.ALLOW_LOCALHOST_CORS || "").trim().toLowerCase();
  if (flag === "false" || flag === "0" || flag === "off") return false;
  return flag === "true" || flag === "1" || flag === "on";
}

export function parseServiceAccount(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return null;
  const decoded = trimmed.startsWith("{")
    ? trimmed
    : bytesToUtf8(base64ToBytes(trimmed));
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

export function resolveDatabaseId(env = {}) {
  const configured = String(env?.FIRESTORE_DATABASE_ID || "").trim();
  if (isStagingContext(env)) {
    if (!configured || configured === PROD_FIRESTORE_DATABASE_ID) {
      throw new Error("Staging requires a dedicated non-production FIRESTORE_DATABASE_ID.");
    }
    return configured;
  }
  return configured || PROD_FIRESTORE_DATABASE_ID;
}

export function validateFirebaseEnv(env = {}) {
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

export function validateAiEnv(env = {}) {
  const base = validateFirebaseEnv(env);
  const missing = [...base.missing];
  const invalid = [...base.invalid];
  if (!String(env?.GEMINI_API_KEY || "").trim()) {
    missing.push("GEMINI_API_KEY");
  }
  return { ok: missing.length === 0 && invalid.length === 0, missing, invalid };
}

export function validatePaymentEnv(env = {}) {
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

export function collectAllowedOrigins(env = {}) {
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

export function getFamGatewayApiKey(env = {}) {
  if (!isPaymentsEnabled(env)) return null;
  const key = String(env?.FAMGATEWAY_API_KEY || "").trim();
  return key || null;
}

export function getGeminiApiKey(env = {}) {
  const key = String(env?.GEMINI_API_KEY || "").trim();
  return key || null;
}

export function getWebhookUrl(env = {}) {
  const explicit = String(env?.FAMGATEWAY_WEBHOOK_URL || "").trim();
  if (explicit) return explicit;
  const base = String(env?.PUBLIC_BACKEND_BASE_URL || "").trim().replace(/\/+$/, "");
  if (base) return `${base}/api/payments/famgateway/webhook`;
  return "";
}

export function getTrialCutoffMs(env = {}) {
  const raw = String(env?.TRIAL_ELIGIBILITY_CUTOFF_ISO || "").trim();
  if (!raw) return Date.parse(DEFAULT_TRIAL_CUTOFF_ISO);
  const ms = Date.parse(raw);
  return Number.isFinite(ms) ? ms : Number.NaN;
}

export const DEFAULT_ORDER_EXPIRY_MINUTES = 15;

export function getOrderExpiryMs(env = {}) {
  const raw = String(env?.ORDER_EXPIRY_MINUTES || "").trim();
  if (!raw) return DEFAULT_ORDER_EXPIRY_MINUTES * 60 * 1000;
  const mins = Number(raw);
  if (!Number.isFinite(mins) || mins < 1 || mins > 1440) {
    return DEFAULT_ORDER_EXPIRY_MINUTES * 60 * 1000;
  }
  return Math.floor(mins * 60 * 1000);
}

export function getAdminDailyAiLimit(env = {}) {
  const raw = String(env?.ADMIN_DAILY_AI_LIMIT || "").trim();
  if (!raw) return null;
  const n = Math.floor(Number(raw));
  return Number.isFinite(n) && n > 0 ? n : null;
}

export function getModels(env = {}) {
  return {
    fast: String(env?.GEMINI_FAST_MODEL || "").trim() || DEFAULT_FAST_MODEL,
    deep: String(env?.GEMINI_DEEP_MODEL || "").trim() || DEFAULT_DEEP_MODEL,
    tts: String(env?.GEMINI_TTS_MODEL || "").trim() || DEFAULT_TTS_MODEL,
    ttsFallback: String(env?.GEMINI_TTS_FALLBACK_MODEL || "").trim() || DEFAULT_TTS_FALLBACK_MODEL
  };
}

export function getPrimaryAdminEmail(env = {}) {
  return String(env?.PRIMARY_ADMIN_EMAIL || "").trim() || DEFAULT_PRIMARY_ADMIN_EMAIL;
}
