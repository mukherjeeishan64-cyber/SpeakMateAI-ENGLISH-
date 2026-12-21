import { initializeApp, cert, getApps } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, FieldValue, Timestamp } from "firebase-admin/firestore";
import { createPaymentService } from "./service.js";

export const REGION = "asia-south1";
export const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a";
export const PRIMARY_ADMIN_EMAIL =
  process.env.PRIMARY_ADMIN_EMAIL || "ishanmukherjee60@gmail.com";

function parseServiceAccountFromEnv() {
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!raw || !raw.trim()) return null;
  const trimmed = raw.trim();
  if (trimmed.startsWith("{")) {
    return JSON.parse(trimmed);
  }
  return JSON.parse(Buffer.from(trimmed, "base64").toString("utf8"));
}

function initFirebaseAdmin() {
  if (getApps().length > 0) return getApps()[0];
  const serviceAccount = parseServiceAccountFromEnv();
  if (serviceAccount) {
    return initializeApp({ credential: cert(serviceAccount) });
  }
  return initializeApp();
}

const app = initFirebaseAdmin();
const db = getFirestore(app, DATABASE_ID);
const auth = getAuth(app);

function getAllowedOrigins() {
  const defaults = [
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
  const key = String(process.env.FAMGATEWAY_API_KEY || "").trim();
  return key || null;
}

function getWebhookUrl() {
  const explicit = String(process.env.FAMGATEWAY_WEBHOOK_URL || "").trim();
  if (explicit) return explicit;
  const base = String(process.env.PUBLIC_BACKEND_BASE_URL || "").trim().replace(/\/+$/, "");
  if (base) return `${base}/famgatewayWebhook`;
  const project = process.env.GCLOUD_PROJECT || "gen-lang-client-0077075850";
  return `https://${REGION}-${project}.cloudfunctions.net/famgatewayWebhook`;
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
