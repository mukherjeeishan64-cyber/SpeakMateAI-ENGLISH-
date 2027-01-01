import {
  collectAllowedOrigins,
  getAdminDailyAiLimit,
  getFamGatewayApiKey,
  getGeminiApiKey,
  getModels,
  getOrderExpiryMs,
  getPrimaryAdminEmail,
  getTrialCutoffMs,
  getWebhookUrl,
  isLocalhostCorsAllowed,
  parseServiceAccount,
  resolveDatabaseId
} from "./env.js";
import { createGoogleAccessTokenProvider } from "./googleAuth.js";
import { createFirebaseAuthVerifier } from "./firebaseAuth.js";
import {
  FirestoreTimestamp,
  createFirestoreRestClient,
  isFirestoreTimestamp,
  serverTimestamp
} from "./firestoreRest.js";
import { createPaymentService } from "./lib/service.js";
import { createAiProxyService } from "./lib/aiService.js";
import { createGamificationService } from "./lib/gamificationService.js";
import { createUpdateService } from "./lib/updateService.js";

/**
 * Wires all Cloudflare Worker services for a given Worker `env` binding.
 * Zero Node.js built-ins or global mutable secrets are used.
 */
export function createWorkerHandlers(env = {}, overrides = {}) {
  const serviceAccount = parseServiceAccount(env?.FIREBASE_SERVICE_ACCOUNT_JSON);
  if (!serviceAccount) {
    throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON is missing.");
  }

  const databaseId = resolveDatabaseId(env);
  const fetchFn = overrides.fetchFn || globalThis.fetch;
  const nowMs = overrides.nowMs || (() => Date.now());
  const primaryAdminEmail = getPrimaryAdminEmail(env);

  const getAccessToken =
    overrides.getAccessToken ||
    createGoogleAccessTokenProvider({
      serviceAccount,
      fetchFn,
      nowMs
    });

  const auth =
    overrides.auth ||
    createFirebaseAuthVerifier({
      projectId: serviceAccount.project_id,
      getAccessToken,
      fetchFn,
      nowMs
    });

  const db =
    overrides.db ||
    createFirestoreRestClient({
      projectId: serviceAccount.project_id,
      databaseId,
      getAccessToken,
      fetchFn
    });

  const getAllowedOrigins = () => collectAllowedOrigins(env);
  const allowLocalhostCors = () => isLocalhostCorsAllowed(env);

  const paymentService = createPaymentService({
    db,
    auth,
    serverTimestamp,
    fromMillis: (ms) => FirestoreTimestamp.fromMillis(ms),
    nowTimestamp: () => FirestoreTimestamp.now(nowMs()),
    isTimestamp: isFirestoreTimestamp,
    fetchFn,
    getApiKey: () => getFamGatewayApiKey(env),
    getWebhookUrl: () => getWebhookUrl(env),
    getAllowedOrigins,
    allowLocalhostCors,
    primaryAdminEmail,
    getTrialCutoffMs: () => getTrialCutoffMs(env),
    getOrderExpiryMs: () => getOrderExpiryMs(env),
    nowMs
  });

  const aiService = createAiProxyService({
    db,
    auth,
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    fetchFn,
    getGeminiApiKey: () => getGeminiApiKey(env),
    getAdminDailyAiLimit: () => getAdminDailyAiLimit(env),
    getModels: () => getModels(env),
    getAllowedOrigins,
    allowLocalhostCors,
    primaryAdminEmail,
    nowMs
  });

  const gamificationService = createGamificationService({
    db,
    auth,
    serverTimestamp,
    isTimestamp: isFirestoreTimestamp,
    getAllowedOrigins,
    allowLocalhostCors,
    primaryAdminEmail,
    nowMs
  });

  const updateService = createUpdateService({ db });

  return {
    ...paymentService,
    ...aiService,
    ...gamificationService,
    ...updateService
  };
}

export function buildRoutesFromHandlers(h) {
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
    "/account/delete": h.handleDeleteMyAccount,
    "/app-update.json": h.handleGetAppUpdateConfig,
    "/api/app-update": h.handleGetAppUpdateConfig
  };
}
