import { onRequest } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import {
  REGION,
  handleCreateFamOrder,
  handleVerifyFamOrder,
  handleFamgatewayWebhook,
  handleCheckMySubscription,
  handleAdminManagePlan,
  handleAdminUpdateUserSubscription,
  handleAdminMarkRefund,
  runExpireSubscriptions,
  handleGetAiUsage,
  handleAiTutor,
  handleAiVoiceCall,
  handleAiAnimatedTutor,
  handleAiFluencyXRay,
  handleAiLessonGenerator,
  handleAiTeacher,
  handleAiTranslate,
  handleAiTts,
  handleRecordGamificationActivity,
  handleSyncLeaderboard,
  handleDeleteMyAccount
} from "./handlers.js";

/**
 * Firebase Cloud Functions (2nd Gen) entry point.
 * Uses process.env.FAMGATEWAY_API_KEY and process.env.GEMINI_API_KEY
 * (loaded from server-side .env / runtime env) instead of Firebase Secret Manager.
 * Note: Deploying Firebase Cloud Functions still requires the Blaze plan.
 * For non-Blaze Node.js hosting, run Netlify Functions or `node server.js` instead.
 */

export const createFamOrder = onRequest({ region: REGION, maxInstances: 20 }, handleCreateFamOrder);
export const verifyFamOrder = onRequest({ region: REGION, maxInstances: 20 }, handleVerifyFamOrder);
export const famgatewayWebhook = onRequest({ region: REGION, maxInstances: 20 }, handleFamgatewayWebhook);
export const checkMySubscription = onRequest({ region: REGION, maxInstances: 20 }, handleCheckMySubscription);
export const adminManagePlan = onRequest({ region: REGION, maxInstances: 10 }, handleAdminManagePlan);
export const adminUpdateUserSubscription = onRequest({ region: REGION, maxInstances: 10 }, handleAdminUpdateUserSubscription);
export const adminMarkRefund = onRequest({ region: REGION, maxInstances: 10 }, handleAdminMarkRefund);
export const aiUsage = onRequest({ region: REGION, maxInstances: 20 }, handleGetAiUsage);
export const aiTutor = onRequest({ region: REGION, maxInstances: 20 }, handleAiTutor);
export const aiVoiceCall = onRequest({ region: REGION, maxInstances: 20 }, handleAiVoiceCall);
export const aiAnimatedTutor = onRequest({ region: REGION, maxInstances: 20 }, handleAiAnimatedTutor);
export const aiFluencyXRay = onRequest({ region: REGION, maxInstances: 20 }, handleAiFluencyXRay);
export const aiLessonGenerator = onRequest({ region: REGION, maxInstances: 20 }, handleAiLessonGenerator);
export const aiTeacher = onRequest({ region: REGION, maxInstances: 20 }, handleAiTeacher);
export const aiTranslate = onRequest({ region: REGION, maxInstances: 20 }, handleAiTranslate);
export const aiTts = onRequest({ region: REGION, maxInstances: 20 }, handleAiTts);
export const recordGamificationActivity = onRequest({ region: REGION, maxInstances: 20 }, handleRecordGamificationActivity);
export const syncLeaderboard = onRequest({ region: REGION, maxInstances: 20 }, handleSyncLeaderboard);
export const deleteMyAccount = onRequest({ region: REGION, maxInstances: 10 }, handleDeleteMyAccount);
export const expireSubscriptions = onSchedule({ region: REGION, schedule: "every 15 minutes" }, async () => {
  await runExpireSubscriptions();
});
