import { initializeApp, cert, getApps } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, FieldValue, Timestamp } from "firebase-admin/firestore";
import { createPaymentService } from "./service.js";
import { createAiProxyService } from "./aiService.js";
import { createGamificationService } from "./gamificationService.js";

const PROD_FIREBASE_PROJECT_ID = "gen-lang-client-0077075850";
const PROD_FIRESTORE_DATABASE_ID =
  "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a";

function isStagingEnvironment() {
  const appEnv = String(process.env.APP_ENV || "").trim().toLowerCase();
  const ctx = String(process.env.CONTEXT || "").trim().toLowerCase();
  return appEnv === "staging" || ctx === "deploy-preview" || ctx === "branch-deploy";
}

export const REGION = "asia-south1";
export const DATABASE_ID = (() => {
  const configured = String(process.env.FIRESTORE_DATABASE_ID || "").trim();
  if (isStagingEnvironment()) {
    if (!configured || configured === PROD_FIRESTORE_DATABASE_ID) {
      throw new Error("Staging requires a dedicated non-production FIRESTORE_DATABASE_ID.");
    }
    return configured;
  }
  return configured || PROD_FIRESTORE_DATABASE_ID;
})();
export const PRIMARY_ADMIN_EMAIL =
  process.env.PRIMARY_ADMIN_EMAIL || "ishanmukherjee60@gmail.com";

function parseServiceAccountFromEnv() {
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!raw || !raw.trim()) return null;
  const trimmed = raw.trim();
  const parsed = trimmed.startsWith("{")
    ? JSON.parse(trimmed)
    : JSON.parse(Buffer.from(trimmed, "base64").toString("utf8"));
  if (
    isStagingEnvironment() &&
    String(parsed?.project_id || "").trim() === PROD_FIREBASE_PROJECT_ID
  ) {
    throw new Error("Staging cannot initialize with the production Firebase project.");
  }
  return parsed;
}

function initFirebaseAdmin() {
  if (getApps().length > 0) return getApps()[0];
  const serviceAccount = parseServiceAccountFromEnv();
  if (serviceAccount) {
    return initializeApp({ credential: cert(serviceAccount) });
  }
  if (isStagingEnvironment()) {
    throw new Error("Staging requires an explicit staging FIREBASE_SERVICE_ACCOUNT_JSON.");
  }
  return initializeApp();
}

const app = initFirebaseAdmin();
const db = getFirestore(app, DATABASE_ID);
const auth = getAuth(app);

function getAllowedOrigins() {
  const defaults = isStagingEnvironment()
    ? []
    : [
        "https://gen-lang-client-0077075850.web.app",
        "https://gen-lang-client-0077075850.firebaseapp.com"
      ];
  const extra = String(process.env.ALLOWED_ORIGINS || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
  return new Set([...defaults, ...extra]);
}

export function getFamGatewayApiKey() {
  const enabledFlag = String(process.env.PAYMENTS_ENABLED || "").trim().toLowerCase();
  if (enabledFlag === "false" || enabledFlag === "0" || enabledFlag === "off") {
    return null;
  }
  const key = String(process.env.FAMGATEWAY_API_KEY || "").trim();
  return key || null;
}

function getWebhookUrl() {
  const explicit = String(process.env.FAMGATEWAY_WEBHOOK_URL || "").trim();
  if (explicit) return explicit;
  const base = String(process.env.PUBLIC_BACKEND_BASE_URL || "").trim().replace(/\/+$/, "");
  if (base) return `${base}/famgatewayWebhook`;
  if (isStagingEnvironment()) {
    return "";
  }
  const project = process.env.GCLOUD_PROJECT || PROD_FIREBASE_PROJECT_ID;
  return `https://${REGION}-${project}.cloudfunctions.net/famgatewayWebhook`;
}

const DEFAULT_TRIAL_CUTOFF_ISO = "2026-12-22T06:00:00Z";

function getTrialCutoffMs() {
  const raw = String(process.env.TRIAL_ELIGIBILITY_CUTOFF_ISO || "").trim();
  if (!raw) return Date.parse(DEFAULT_TRIAL_CUTOFF_ISO);
  const ms = Date.parse(raw);
  return Number.isFinite(ms) ? ms : Number.NaN;
}

const DEFAULT_ORDER_EXPIRY_MINUTES = 15;

export function getOrderExpiryMs() {
  const raw = Number(process.env.ORDER_EXPIRY_MINUTES || DEFAULT_ORDER_EXPIRY_MINUTES);
  const minutes = Number.isFinite(raw) ? Math.min(1440, Math.max(1, Math.floor(raw))) : DEFAULT_ORDER_EXPIRY_MINUTES;
  return minutes * 60 * 1000;
}

const service = createPaymentService({
  db,
  auth,
  serverTimestamp: () => FieldValue.serverTimestamp(),
  fromMillis: (ms) => Timestamp.fromMillis(ms),
  nowTimestamp: () => Timestamp.now(),
  isTimestamp: (v) => v instanceof Timestamp,
  getApiKey: getFamGatewayApiKey,
  getWebhookUrl,
  getAllowedOrigins,
  primaryAdminEmail: PRIMARY_ADMIN_EMAIL,
  getTrialCutoffMs,
  getOrderExpiryMs
});

export function getGeminiApiKey() {
  const key = String(process.env.GEMINI_API_KEY || "").trim();
  return key || null;
}

function getAdminDailyAiLimit() {
  const raw = String(process.env.ADMIN_DAILY_AI_LIMIT || "").trim();
  if (!raw) return null;
  const n = Math.floor(Number(raw));
  return Number.isFinite(n) && n > 0 ? n : null;
}

const aiService = createAiProxyService({
  db,
  auth,
  serverTimestamp: () => FieldValue.serverTimestamp(),
  isTimestamp: (v) => v instanceof Timestamp,
  getGeminiApiKey,
  getAdminDailyAiLimit,
  getAllowedOrigins,
  primaryAdminEmail: PRIMARY_ADMIN_EMAIL
});

export const {
  handleCreateFamOrder,
  handleVerifyFamOrder,
  handleFamgatewayWebhook,
  handleCheckMySubscription,
  handleAdminManagePlan,
  handleAdminUpdateUserSubscription,
  handleAdminMarkRefund,
  runExpireSubscriptions
} = service;

export const {
  handleGetAiUsage,
  handleAiTutor,
  handleAiVoiceCall,
  handleAiAnimatedTutor,
  handleAiFluencyXRay,
  handleAiLessonGenerator,
  handleAiTeacher,
  handleAiTranslate,
  handleAiTts
} = aiService;

const gamificationService = createGamificationService({
  db,
  auth,
  serverTimestamp: () => FieldValue.serverTimestamp(),
  isTimestamp: (v) => v instanceof Timestamp,
  getAllowedOrigins,
  primaryAdminEmail: PRIMARY_ADMIN_EMAIL
});

export const {
  handleRecordGamificationActivity,
  handleSyncLeaderboard,
  handleDeleteMyAccount
} = gamificationService;
