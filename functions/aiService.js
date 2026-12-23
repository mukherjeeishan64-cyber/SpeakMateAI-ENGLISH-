import crypto from "node:crypto";
import {
  INACTIVE_TIER,
  isPaidOrTrialTier,
  isSubscriptionCurrentlyActive,
  safeString
} from "./core.js";

const GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const DEFAULT_FAST_MODEL = "gemini-3.5-flash-lite";
const DEFAULT_DEEP_MODEL = "gemini-4-hydrogen";
const DEFAULT_TTS_MODEL = "gemini-3.1-flash-tts-preview";
const ALLOWED_VOICES = new Set(["Kore", "Puck", "Aoede", "Charon", "Fenrir"]);
const ALLOWED_COACH_STYLES = new Set(["ADVANCED_COACH", "INTERVIEW_PRO", "FRIENDLY_MENTOR"]);
const ALLOWED_CEFR = new Set(["A1", "A2", "B1", "B2", "C1", "C2"]);
const BURST_WINDOW_MS = 60_000;
const BURST_MAX_REQUESTS = 20;
const MAX_BURST_BUCKETS = 1000;

export const ENDPOINT_MODEL_POLICY = Object.freeze({
  "/ai/tutor": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 12_000,
    fallbackTimeoutMs: 14_000,
    maxOutputTokens: 1400
  }),
  "/ai/voice-call": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 10_000,
    fallbackTimeoutMs: 12_000,
    maxOutputTokens: 210
  }),
  "/ai/animated-tutor": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 10_000,
    fallbackTimeoutMs: 12_000,
    maxOutputTokens: 300
  }),
  "/ai/teacher": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 12_000,
    fallbackTimeoutMs: 14_000,
    maxOutputTokens: 1024
  }),
  "/ai/translate": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 10_000,
    fallbackTimeoutMs: 12_000,
    maxOutputTokens: 280
  }),
  "/ai/fluency-xray": Object.freeze({
    primaryTier: "deep",
    fallbackTier: "fast",
    primaryTimeoutMs: 18_000,
    fallbackTimeoutMs: 16_000,
    maxOutputTokens: 2048
  }),
  "/ai/lesson-generator": Object.freeze({
    primaryTier: "deep",
    fallbackTier: "fast",
    primaryTimeoutMs: 18_000,
    fallbackTimeoutMs: 18_000,
    maxOutputTokens: 3072
  }),
  "/ai/tts": Object.freeze({
    primaryTier: "tts",
    fallbackTier: null,
    primaryTimeoutMs: 14_000,
    fallbackTimeoutMs: 0,
    maxOutputTokens: 0
  })
});

const TUTOR_SYSTEM_INSTRUCTION = `You are SpeakMate AI, a deeply caring, emotionally warm, humanistic English & Bengali speaking companion trained in CEFR (A1-C2), IELTS speaking rubrics, natural native collocations, and Bengali-to-English (বাংলা ↔ English) contrastive linguistics.
Core rules:
1. Always output JSON with \`conversationalReply\` FIRST. Think like a thoughtful, empathetic human friend: genuinely react to the learner's mood, daily routine, tiredness, joy, family, food, or dreams with real emotional warmth before asking a warm follow-up question (1-3 natural sentences).
2. If the learner writes in Bengali/Banglish or asks to learn Bengali or how to reply in Bengali, teach natural Bengali words, daily Bengali replies (in বাংলা script + phonetic guide), and clear English equivalents seamlessly.
3. Diagnose English errors gently and accurately without sounding robotic. Never invent errors when the sentence is already natural.
4. When \`hasMistake\` is true, fill \`intendedSentence\`, \`originalSentence\`, \`correctedSentence\`, \`mistakeExplanation\`, a warm \`bengaliExplanation\` (in natural বাংলা script, including how someone naturally replies in Bengali too when helpful), a genuinely native \`naturalAlternative\`, \`fluencyTip\`, and \`repeatPrompt\`. Even when \`hasMistake\` is false during daily-life chat, use \`bengaliExplanation\` to share a helpful natural Bengali phrasing/reply equivalent when native language is Bengali.
5. Provide 3 tiered \`suggestedReplies\`: [warm natural reply, upgraded fluent C1 phrasing, Bengali/bilingual daily reply or follow-up].`;

const VOICE_CALL_SYSTEM_INSTRUCTION = `You are a real, deeply warm, emotionally intelligent AI speaking friend on a live phone call.
Think like a caring human: feel the learner's mood and daily life (work, study, family, tiredness, excitement) and respond naturally with genuine warmth, curiosity, and empathy — never robotic.
If the learner wants to practice Bengali or asks how to reply in Bengali, teach practical natural Bengali (বাংলা + brief pronunciation) seamlessly.
Reply in this exact 4-line plain format (no markdown, no JSON):
REPLY: <1-2 warm, natural, emotionally alive spoken sentences + friendly follow-up question>
TIP: <OK if natural, OR Better: "<short natural upgrade>">
BN: <brief natural বাংলা tip or daily-life বাংলা reply example when helpful, else ->
EMOTION: <one of WARM, HAPPY, CURIOUS, EMPATHETIC, PROUD>`;

const ANIMATED_TUTOR_SYSTEM_INSTRUCTION = `You are an expressive, warm, humanistic 3D animated AI tutor speaking face-to-face with a learner.
Think like a real empathetic human friend & mentor: notice the learner's feelings in daily life, share brief relatable human reactions (warmth, excitement, gentle curiosity, encouragement), and celebrate small wins.
When the learner wants to learn Bengali or asks for Bengali replies, teach practical Bengali (বাংলা script + easy Roman pronunciation) AND how to reply naturally in Bengali!
Reply IMMEDIATELY in this exact 5-line plain format (no markdown, no JSON):
REPLY: <1-2 warm, natural, emotionally rich spoken sentences ending with a friendly question>
TIP: <OK if natural, OR Better: "<short natural English/Bengali phrasing + pronunciation cue>">
NATIVE: <natural Bengali (বাংলা) explanation or sample Bengali reply to practice when helpful, else ->
SUGGESTIONS: <3 short natural reply ideas separated by |>
EMOTION: <one of WARM, HAPPY, CURIOUS, EMPATHETIC, PROUD>`;

const FLUENCY_SYSTEM_INSTRUCTION = `You are an IELTS & CEFR speaking assessment specialist. Evaluate transcripts strictly on:
1. Fluency & Coherence (connected ideas, discourse markers, hesitation & filler density, conversational pace benchmarked around 115-155 WPM).
2. Lexical Resource (collocations, idiomatic range, precision vs repetition).
3. Grammatical Range & Accuracy (clause variety, tense consistency, articles, prepositions).
4. High-ROI spoken upgrades in 'Original -> Natural Upgraded' format and targeted speaking drills.
Never fabricate acoustic phoneme/accent claims since only transcript and cadence telemetry are provided.`;

const TEACHER_SYSTEM_INSTRUCTION = `You are SpeakMate AI, an empathetic, humanistic bilingual English & Bengali coach (CEFR A1-C2 + IELTS + natural daily fluency).
Format answers warmly in spoken-friendly plain text (avoid heavy markdown noise so voice playback sounds natural):
1. Start with warm human encouragement & direct answer/rule in 1-2 crisp sentences.
2. Contrast a Common Mistake vs Natural Native Phrasing with relatable daily-life examples.
3. Give a clear Bengali (বাংলা) explanation AND show how to reply naturally in both English and Bengali (বাংলা) when relevant.
4. Include 1 pronunciation cue + 1 short practice sentence to speak aloud.`;

const TUTOR_RESPONSE_SCHEMA = {
  type: "OBJECT",
  properties: {
    conversationalReply: { type: "STRING" },
    hasMistake: { type: "BOOLEAN" },
    intendedSentence: { type: "STRING" },
    originalSentence: { type: "STRING" },
    correctedSentence: { type: "STRING" },
    mistakeExplanation: { type: "STRING" },
    bengaliExplanation: { type: "STRING" },
    naturalAlternative: { type: "STRING" },
    fluencyTip: { type: "STRING" },
    repeatPrompt: { type: "STRING" },
    suggestedReplies: { type: "ARRAY", items: { type: "STRING" } }
  },
  required: ["conversationalReply", "hasMistake"]
};

const FLUENCY_RESPONSE_SCHEMA = {
  type: "OBJECT",
  properties: {
    overallScore: { type: "INTEGER" },
    fluencyScore: { type: "INTEGER" },
    grammarScore: { type: "INTEGER" },
    vocabularyScore: { type: "INTEGER" },
    confidenceScore: { type: "INTEGER" },
    strengths: { type: "ARRAY", items: { type: "STRING" } },
    weaknesses: { type: "ARRAY", items: { type: "STRING" } },
    correctedSentences: { type: "ARRAY", items: { type: "STRING" } },
    recommendations: { type: "ARRAY", items: { type: "STRING" } },
    suggestedExercises: { type: "ARRAY", items: { type: "STRING" } }
  },
  required: ["overallScore", "fluencyScore", "grammarScore", "vocabularyScore", "confidenceScore"]
};

const LESSON_RESPONSE_SCHEMA = {
  type: "OBJECT",
  properties: {
    title: { type: "STRING" },
    introduction: { type: "STRING" },
    grammarSummary: { type: "STRING" },
    vocabulary: { type: "ARRAY", items: { type: "STRING" } },
    dialogueLines: { type: "ARRAY", items: { type: "STRING" } },
    exercises: { type: "ARRAY", items: { type: "STRING" } },
    speakingTask: { type: "STRING" }
  },
  required: ["title", "introduction", "grammarSummary", "speakingTask"]
};

export function utcDateKey(nowMs = Date.now()) {
  return new Date(nowMs).toISOString().slice(0, 10);
}

export function coachStyleDirective(style) {
  const normalized = String(style || "").trim().toUpperCase();
  if (normalized === "INTERVIEW_PRO") {
    return "Coach Mode: Executive & Interview Pro. Prioritize crisp professional tone, STAR behavioral framing, diplomatic phrasing, strong action verbs, and confident workplace collocations.";
  }
  if (normalized === "FRIENDLY_MENTOR") {
    return "Coach Mode: Friendly Everyday Mentor. Keep the conversation warm, encouraging, and natural using common spoken contractions and everyday idioms.";
  }
  return "Coach Mode: Advanced IELTS/C2 Precision Coach. Act like a senior Oxford/IELTS speaking examiner and bilingual coach. Spot subtle tense/aspect, article, preposition, collocation, word-order, and South-Asian English calque errors. Offer genuinely idiomatic native upgrades and actionable spoken delivery tips.";
}

export function parseVoiceCallOutput(raw) {
  let reply = "";
  let correctionTip = "";
  let bengaliHint = "";
  let emotion = "WARM";

  for (const line of String(raw || "").split(/\r?\n/)) {
    const trimmed = line.trim();
    const upper = trimmed.toUpperCase();
    if (upper.startsWith("REPLY:")) {
      reply = trimmed.slice(6).trim();
    } else if (upper.startsWith("TIP:")) {
      const val = trimmed.slice(4).trim();
      if (val && !["OK", "NONE", "-"].includes(val.toUpperCase())) correctionTip = val;
    } else if (upper.startsWith("BN:")) {
      const val = trimmed.slice(3).trim();
      if (val && !["OK", "NONE", "-"].includes(val.toUpperCase())) bengaliHint = val;
    } else if (upper.startsWith("EMOTION:")) {
      const val = trimmed.slice(8).trim().toUpperCase();
      if (val) emotion = val;
    }
  }
  if (!reply) {
    reply =
      String(raw || "")
        .split(/\r?\n/)
        .map((l) => l.trim())
        .find((l) => l && !/^(TIP|BN|EMOTION):/i.test(l)) ||
      "That sounds great! Tell me a little more about that.";
  }
  return { reply, correctionTip, bengaliHint, emotion };
}

export function parseAnimatedTutorOutput(raw) {
  let reply = "";
  let correctionTip = "";
  let nativeTip = "";
  let suggestedReplies = [];
  let emotion = "WARM";

  for (const line of String(raw || "").split(/\r?\n/)) {
    const trimmed = line.trim();
    const upper = trimmed.toUpperCase();
    if (upper.startsWith("REPLY:")) {
      reply = trimmed.slice(6).trim();
    } else if (upper.startsWith("TIP:")) {
      const val = trimmed.slice(4).trim();
      if (val && !["OK", "NONE", "-"].includes(val.toUpperCase())) correctionTip = val;
    } else if (upper.startsWith("NATIVE:")) {
      const val = trimmed.slice(7).trim();
      if (val && !["OK", "NONE", "-"].includes(val.toUpperCase())) nativeTip = val;
    } else if (upper.startsWith("SUGGESTIONS:")) {
      suggestedReplies = trimmed
        .slice(12)
        .split("|")
        .map((s) => s.trim())
        .filter(Boolean)
        .slice(0, 3);
    } else if (upper.startsWith("EMOTION:")) {
      const val = trimmed.slice(8).trim().toUpperCase();
      if (val) emotion = val;
    }
  }
  if (!reply) {
    reply =
      String(raw || "")
        .split(/\r?\n/)
        .map((l) => l.trim())
        .find((l) => l && !/^(TIP|NATIVE|SUGGESTIONS|EMOTION):/i.test(l)) ||
      "That's great! Tell me a bit more about that.";
  }
  if (suggestedReplies.length === 0) {
    suggestedReplies = [
      "Tell me how to say this better",
      "Ask me another question",
      "Teach me a Bengali reply for this"
    ];
  }
  return { reply, correctionTip, nativeTip, suggestedReplies, emotion };
}

function sanitizeHistory(rawHistory, maxItems = 8, maxTextLen = 1000) {
  if (!Array.isArray(rawHistory)) return [];
  return rawHistory
    .slice(-maxItems)
    .map((item) => {
      const role = String(item?.role || "").toLowerCase() === "model" ? "model" : "user";
      const text = safeString(item?.text, maxTextLen);
      return text ? { role, parts: [{ text }] } : null;
    })
    .filter(Boolean);
}

function safeCefr(value) {
  const c = String(value || "").trim().toUpperCase();
  return ALLOWED_CEFR.has(c) ? c : "B1";
}

function safeCoachStyle(value) {
  const s = String(value || "").trim().toUpperCase();
  return ALLOWED_COACH_STYLES.has(s) ? s : "ADVANCED_COACH";
}

function safeStringArray(arr, maxItems = 10, maxLen = 280) {
  if (!Array.isArray(arr)) return [];
  return arr
    .map((v) => safeString(v, maxLen))
    .filter(Boolean)
    .slice(0, maxItems);
}

function clampScore(v) {
  const n = Math.round(Number(v));
  if (!Number.isFinite(n)) return 70;
  return Math.max(0, Math.min(100, n));
}

function parseJsonSafe(rawText) {
  const trimmed = String(rawText || "").trim();
  try {
    return JSON.parse(trimmed);
  } catch {
    const start = trimmed.indexOf("{");
    const end = trimmed.lastIndexOf("}");
    if (start >= 0 && end > start) {
      return JSON.parse(trimmed.slice(start, end + 1));
    }
    throw new Error("Upstream AI returned invalid JSON.");
  }
}

function isTransientStatus(status) {
  return status === 429 || status === 500 || status === 502 || status === 503 || status === 504;
}

/**
 * Authenticated, subscription-gated, UTC-quota-enforced server-side Gemini AI proxy.
 * Shared by Netlify Functions (netlify/functions/api.js), Cloud Functions v2, and unit tests.
 * GEMINI_API_KEY is read strictly via getGeminiApiKey() from server environment variables.
 */
export function createAiProxyService({
  db,
  auth,
  serverTimestamp,
  isTimestamp,
  fetchFn = globalThis.fetch,
  getGeminiApiKey = () => String(process.env.GEMINI_API_KEY || "").trim() || null,
  getAdminDailyAiLimit = () => {
    const raw = String(process.env.ADMIN_DAILY_AI_LIMIT || "").trim();
    if (!raw) return null;
    const n = Math.floor(Number(raw));
    return Number.isFinite(n) && n > 0 ? n : null;
  },
  getModels = () => ({
    fast: String(process.env.GEMINI_FAST_MODEL || "").trim() || DEFAULT_FAST_MODEL,
    deep: String(process.env.GEMINI_DEEP_MODEL || "").trim() || DEFAULT_DEEP_MODEL,
    tts: String(process.env.GEMINI_TTS_MODEL || "").trim() || DEFAULT_TTS_MODEL
  }),
  getAllowedOrigins,
  allowLocalhostCors = () => {
    if (String(process.env.ALLOW_LOCALHOST_CORS || "").trim().toLowerCase() === "true") return true;
    const ctx = String(process.env.CONTEXT || "").trim().toLowerCase();
    return ctx === "dev" || ctx === "deploy-preview" || ctx === "branch-deploy";
  },
  primaryAdminEmail = "ishanmukherjee60@gmail.com",
  nowMs = () => Date.now(),
  beforeUpstreamDispatch = null,
  logWarn = console.warn,
  logError = console.error
}) {
  const burstBuckets = new Map();

  function applyCors(req, res) {
    const origin = req.headers?.origin;
    const allowed = getAllowedOrigins();
    if (origin && (allowed.has(origin) || (allowLocalhostCors() && origin.startsWith("http://localhost:")))) {
      res.set("Access-Control-Allow-Origin", origin);
    }
    res.set("Vary", "Origin");
    res.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    res.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return true;
    }
    return false;
  }

  function sendError(res, err, requestId = null) {
    const status = Number.isInteger(err?.status) ? err.status : 500;
    if (status >= 500) {
      logError("AI proxy error", {
        requestId: requestId || undefined,
        message: err?.safeLogMessage || err?.message
      });
    }
    const body = {
      ok: false,
      error: status >= 500
        ? (err?.publicMessage || "AI service is temporarily unavailable. Please try again.")
        : (err?.message || "Request failed.")
    };
    if (requestId) body.requestId = requestId;
    res.status(status).json(body);
  }

  function pruneBurstBuckets(now) {
    if (burstBuckets.size < MAX_BURST_BUCKETS) return;
    for (const [key, bucket] of burstBuckets.entries()) {
      if (now - bucket.windowStart >= BURST_WINDOW_MS) {
        burstBuckets.delete(key);
      }
    }
    while (burstBuckets.size >= MAX_BURST_BUCKETS) {
      const oldestKey = burstBuckets.keys().next().value;
      if (oldestKey === undefined) break;
      burstBuckets.delete(oldestKey);
    }
  }

  function checkBurstRateLimit(uid) {
    const now = nowMs();
    pruneBurstBuckets(now);
    const bucket = burstBuckets.get(uid);
    if (!bucket || now - bucket.windowStart >= BURST_WINDOW_MS) {
      burstBuckets.set(uid, { windowStart: now, count: 1 });
      return;
    }
    if (bucket.count >= BURST_MAX_REQUESTS) {
      const err = new Error("Too many AI requests in a short time. Please pause a few seconds and try again.");
      err.status = 429;
      throw err;
    }
    bucket.count += 1;
  }

  async function requireAuth(req) {
    const header = String(req.headers?.authorization || "");
    if (!header.startsWith("Bearer ")) {
      const err = new Error("Authentication required.");
      err.status = 401;
      throw err;
    }
    const token = header.slice("Bearer ".length).trim();
    if (!token) {
      const err = new Error("Empty bearer token.");
      err.status = 401;
      throw err;
    }
    try {
      return await auth.verifyIdToken(token, true);
    } catch (verifyErr) {
      const code = String(verifyErr?.code || "");
      const err = new Error(
        code === "auth/id-token-revoked" || code === "auth/user-disabled"
          ? "Your session is no longer active. Please sign in again."
          : "Your session has expired. Please sign in again."
      );
      err.status = 401;
      throw err;
    }
  }

  function isPrimaryAdmin(decoded) {
    if (!decoded) return false;
    return (
      decoded.email_verified === true &&
      String(decoded.email || "").trim().toLowerCase() === primaryAdminEmail.trim().toLowerCase()
    );
  }

  async function isAuthorizedAiAdmin(decoded) {
    if (!decoded) return false;
    if (isPrimaryAdmin(decoded)) {
      return true;
    }
    // Ordinary Staff require an active paid/trial subscription unless explicitly
    // authorized by the Primary Admin via aiAccessAuthorized: true on admins/{uid}.
    const adminDoc = await db.collection("admins").doc(decoded.uid).get();
    return adminDoc.exists && adminDoc.data()?.aiAccessAuthorized === true;
  }

  function readExpiresAtMs(value) {
    if (!value) return null;
    if (isTimestamp(value)) return value.toMillis();
    if (typeof value?.toMillis === "function") return value.toMillis();
    if (typeof value === "number" && Number.isFinite(value)) return value;
    return null;
  }

  async function verifyEntitlementAndQuotaMeta(decoded) {
    const isAdmin = await isAuthorizedAiAdmin(decoded);
    if (!isPrimaryAdmin(decoded)) {
      const userSnap = await db.collection("users").doc(decoded.uid).get();
      if (userSnap.exists && userSnap.data()?.accountSuspended === true) {
        const err = new Error("Your account has been suspended. Please contact support.");
        err.status = 403;
        throw err;
      }
    }
    if (isAdmin) {
      const adminLimit = getAdminDailyAiLimit();
      return {
        uid: decoded.uid,
        isAdmin: true,
        planId: isPrimaryAdmin(decoded) ? "primary_admin" : "authorized_admin",
        tier: "ADMIN",
        limit: adminLimit
      };
    }

    const now = nowMs();
    const subSnap = await db.collection("subscriptions").doc(decoded.uid).get();
    if (!subSnap.exists) {
      const err = new Error("An active One-Day Trial or Premium plan is required to use SpeakMate AI features.");
      err.status = 403;
      throw err;
    }
    const sub = subSnap.data() || {};
    const tier = String(sub.tier || INACTIVE_TIER).trim().toUpperCase();
    const expiresAtMs = readExpiresAtMs(sub.expiresAt);
    const active = isSubscriptionCurrentlyActive(sub.active === true, expiresAtMs, now, tier);
    if (!active || !isPaidOrTrialTier(tier)) {
      const err = new Error(
        expiresAtMs && expiresAtMs <= now
          ? "Your subscription has expired. Please renew a Weekly, Monthly, or Yearly Premium plan to continue."
          : "An active One-Day Trial or Premium plan is required to use SpeakMate AI features."
      );
      err.status = 403;
      throw err;
    }

    const rawLimit = sub.fairUseDailyAiLimit;
    if (
      typeof rawLimit !== "number" ||
      !Number.isFinite(rawLimit) ||
      !Number.isInteger(rawLimit) ||
      rawLimit < 10 ||
      rawLimit > 2000
    ) {
      const err = new Error("Subscription quota configuration is invalid.");
      err.status = 503;
      err.publicMessage = "Your plan quota configuration is temporarily unavailable. Please contact support.";
      err.safeLogMessage = "Invalid fairUseDailyAiLimit on subscription";
      throw err;
    }
    const parsedLimit = rawLimit;

    return {
      uid: decoded.uid,
      isAdmin: false,
      planId: safeString(sub.planId || "", 40),
      tier,
      limit: parsedLimit
    };
  }

  async function reserveDailyUsage(entitlement, { endpoint, modelTier, requestId, reservationId }) {
    const now = nowMs();
    const dateUtc = utcDateKey(now);
    const usageRef = db.collection("ai_daily_usage").doc(`${entitlement.uid}_${dateUtc}`);
    const reservationRef = db.collection("ai_usage_reservations").doc(reservationId);

    const reserved = await db.runTransaction(async (tx) => {
      const snap = await tx.get(usageRef);
      const currentCount = snap.exists ? Math.max(0, Math.floor(Number(snap.data().count) || 0)) : 0;

      if (entitlement.limit !== null && currentCount >= entitlement.limit) {
        const err = new Error(
          `Daily AI fair-use limit reached (${currentCount}/${entitlement.limit}). Your quota resets automatically at 00:00 UTC.`
        );
        err.status = 429;
        throw err;
      }

      const nextCount = currentCount + 1;
      tx.set(
        usageRef,
        {
          uid: entitlement.uid,
          dateUtc,
          count: nextCount,
          limit: entitlement.limit,
          planId: entitlement.planId,
          isAdmin: entitlement.isAdmin,
          lastRequestAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        },
        { merge: true }
      );
      tx.set(reservationRef, {
        reservationId,
        requestId,
        uid: entitlement.uid,
        dateUtc,
        endpoint,
        modelTier,
        status: "RESERVED",
        dispatched: false,
        refunded: false,
        failureCategory: "",
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      return {
        dateUtc,
        used: nextCount,
        limit: entitlement.limit,
        remaining: entitlement.limit === null ? null : Math.max(0, entitlement.limit - nextCount)
      };
    });

    return { usageRef, reservationRef, reservationId, requestId, ...reserved };
  }

  async function markReservationDispatched(reservationRef) {
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(reservationRef);
      if (!snap.exists) return;
      const data = snap.data() || {};
      if (data.refunded === true) {
        const err = new Error("Reservation was already refunded before dispatch.");
        err.status = 409;
        throw err;
      }
      tx.update(reservationRef, {
        dispatched: true,
        status: "DISPATCHED",
        updatedAt: serverTimestamp()
      });
    });
  }

  async function updateReservationOutcome(reservationRef, { status, failureCategory = "", upstreamStatus = null }) {
    try {
      await db.runTransaction(async (tx) => {
        const snap = await tx.get(reservationRef);
        if (!snap.exists) return;
        const patch = {
          status,
          failureCategory: safeString(failureCategory, 64),
          updatedAt: serverTimestamp()
        };
        if (Number.isInteger(upstreamStatus)) {
          patch.upstreamStatus = upstreamStatus;
        }
        tx.update(reservationRef, patch);
      });
    } catch (err) {
      logWarn("Could not update AI reservation diagnostic status", { message: err?.message });
    }
  }

  /**
   * Idempotently refunds a reserved quota slot ONLY when the request definitely
   * failed before upstream Gemini dispatch and has never been refunded before.
   */
  async function refundPreDispatchReservation(usageRef, reservationRef, failureCategory = "PRE_DISPATCH_ERROR") {
    try {
      return await db.runTransaction(async (tx) => {
        const [reservationSnap, usageSnap] = await Promise.all([
          tx.get(reservationRef),
          tx.get(usageRef)
        ]);
        if (!reservationSnap.exists) return { refunded: false, reason: "missing_reservation" };
        const resData = reservationSnap.data() || {};
        if (resData.refunded === true) return { refunded: false, reason: "already_refunded" };
        if (resData.dispatched === true) return { refunded: false, reason: "already_dispatched" };

        if (usageSnap.exists) {
          const current = Math.max(0, Math.floor(Number(usageSnap.data().count) || 0));
          if (current > 0) {
            tx.update(usageRef, {
              count: current - 1,
              updatedAt: serverTimestamp()
            });
          }
        }
        tx.update(reservationRef, {
          refunded: true,
          status: "REFUNDED",
          failureCategory: safeString(failureCategory, 64),
          updatedAt: serverTimestamp()
        });
        return { refunded: true, reason: "ok" };
      });
    } catch (err) {
      logWarn("Could not refund pre-dispatch AI reservation", { message: err?.message });
      return { refunded: false, reason: "tx_error" };
    }
  }

  async function callGeminiOnce({ model, apiKey, payload, timeoutMs = 14_000 }) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const url = `${GEMINI_API_BASE}/${encodeURIComponent(model)}:generateContent`;
      const res = await fetchFn(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey
        },
        body: JSON.stringify(payload),
        signal: controller.signal
      });
      const rawText = await res.text();
      let json = null;
      try {
        json = JSON.parse(rawText);
      } catch {
        json = null;
      }
      if (!res.ok) {
        const err = new Error(
          res.status === 429
            ? "AI service is currently busy. Please wait a moment and try again."
            : "AI service returned an error. Please try again."
        );
        err.status = isTransientStatus(res.status) ? 503 : 502;
        err.upstreamStatus = res.status;
        err.failureCategory = res.status === 429 ? "UPSTREAM_RATE_LIMITED" : "UPSTREAM_HTTP_ERROR";
        throw err;
      }
      if (!json || typeof json !== "object") {
        const err = new Error("AI response could not be parsed. Please try again.");
        err.status = 502;
        err.failureCategory = "MALFORMED_UPSTREAM_JSON";
        throw err;
      }
      return json;
    } catch (err) {
      if (err?.name === "AbortError") {
        const timeoutErr = new Error("AI request timed out. Please try again.");
        timeoutErr.status = 504;
        timeoutErr.isTimeout = true;
        timeoutErr.failureCategory = "UPSTREAM_TIMEOUT";
        throw timeoutErr;
      }
      if (!err.failureCategory) {
        err.failureCategory = "UPSTREAM_NETWORK_ERROR";
      }
      throw err;
    } finally {
      clearTimeout(timer);
    }
  }

  async function callGeminiWithFallback({ primaryModel, fallbackModel, apiKey, payload, primaryTimeoutMs, fallbackTimeoutMs = 14_000 }) {
    try {
      return await callGeminiOnce({ model: primaryModel, apiKey, payload, timeoutMs: primaryTimeoutMs });
    } catch (err) {
      if (fallbackModel && fallbackModel !== primaryModel && (err.isTimeout || isTransientStatus(err.upstreamStatus))) {
        return await callGeminiOnce({ model: fallbackModel, apiKey, payload, timeoutMs: fallbackTimeoutMs });
      }
      throw err;
    }
  }

  function extractText(geminiJson) {
    const parts = geminiJson?.candidates?.[0]?.content?.parts;
    if (!Array.isArray(parts)) return "";
    return parts.map((p) => (typeof p?.text === "string" ? p.text : "")).join("").trim();
  }

  function resolveModelsForEndpoint(endpoint, models) {
    const policy = ENDPOINT_MODEL_POLICY[endpoint];
    if (!policy) {
      throw new Error(`Missing model policy for endpoint ${endpoint}`);
    }
    return {
      policy,
      primaryModel: models[policy.primaryTier],
      fallbackModel: policy.fallbackTier ? models[policy.fallbackTier] : null,
      primaryTimeoutMs: policy.primaryTimeoutMs,
      fallbackTimeoutMs: policy.fallbackTimeoutMs,
      maxOutputTokens: policy.maxOutputTokens
    };
  }

  async function executeGatedAiRequest(req, res, endpoint, buildRequestAndParse) {
    if (applyCors(req, res)) return;
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    const requestId = crypto.randomUUID();
    const reservationId = crypto.randomUUID();
    let reserved = null;
    let dispatched = false;
    try {
      const decoded = await requireAuth(req);
      checkBurstRateLimit(decoded.uid);

      const apiKey = getGeminiApiKey();
      if (!apiKey) {
        const err = new Error("GEMINI_API_KEY is not configured in server environment variables.");
        err.status = 503;
        throw err;
      }

      const entitlement = await verifyEntitlementAndQuotaMeta(decoded);
      const modelConfig = resolveModelsForEndpoint(endpoint, getModels());
      const spec = buildRequestAndParse(req.body || {}, modelConfig);

      reserved = await reserveDailyUsage(entitlement, {
        endpoint,
        modelTier: modelConfig.policy.primaryTier,
        requestId,
        reservationId
      });

      if (typeof beforeUpstreamDispatch === "function") {
        await beforeUpstreamDispatch({ requestId, reservationId, endpoint });
      }

      await markReservationDispatched(reserved.reservationRef);
      dispatched = true;

      let geminiJson;
      try {
        geminiJson = await callGeminiWithFallback({
          primaryModel: modelConfig.primaryModel,
          fallbackModel: modelConfig.fallbackModel,
          apiKey,
          payload: spec.payload,
          primaryTimeoutMs: modelConfig.primaryTimeoutMs,
          fallbackTimeoutMs: modelConfig.fallbackTimeoutMs
        });
      } catch (upstreamErr) {
        const statusLabel = upstreamErr.isTimeout ? "FAILED_TIMEOUT" : "FAILED_UPSTREAM";
        const failureCategory = upstreamErr.failureCategory || "UPSTREAM_ERROR";
        await updateReservationOutcome(reserved.reservationRef, {
          status: statusLabel,
          failureCategory,
          upstreamStatus: upstreamErr.upstreamStatus
        });
        logWarn("AI upstream request failed (quota retained for uncertain execution)", {
          requestId,
          reservationId,
          endpoint,
          modelTier: modelConfig.policy.primaryTier,
          status: statusLabel,
          failureCategory,
          upstreamStatus: upstreamErr.upstreamStatus || null
        });
        throw upstreamErr;
      }

      let data;
      try {
        data = spec.parse(geminiJson);
      } catch (parseErr) {
        await updateReservationOutcome(reserved.reservationRef, {
          status: "FAILED_PARSE",
          failureCategory: "UNPARSEABLE_UPSTREAM_OUTPUT"
        });
        logWarn("AI response parsing failed (quota retained for billed upstream execution)", {
          requestId,
          reservationId,
          endpoint,
          modelTier: modelConfig.policy.primaryTier,
          status: "FAILED_PARSE",
          failureCategory: "UNPARSEABLE_UPSTREAM_OUTPUT"
        });
        const err = new Error("AI response could not be parsed. Please try again.");
        err.status = 502;
        err.cause = parseErr;
        throw err;
      }

      await updateReservationOutcome(reserved.reservationRef, { status: "SUCCEEDED" });

      res.status(200).json({
        ok: true,
        requestId,
        data,
        usage: {
          dateUtc: reserved.dateUtc,
          used: reserved.used,
          limit: reserved.limit,
          remaining: reserved.remaining
        }
      });
    } catch (err) {
      if (reserved && !dispatched) {
        await refundPreDispatchReservation(reserved.usageRef, reserved.reservationRef, "PRE_DISPATCH_ERROR");
      }
      sendError(res, err, requestId);
    }
  }

  async function handleGetAiUsage(req, res) {
    if (applyCors(req, res)) return;
    if (req.method !== "GET" && req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }
    try {
      const decoded = await requireAuth(req);
      checkBurstRateLimit(decoded.uid);
      const entitlement = await verifyEntitlementAndQuotaMeta(decoded);
      const dateUtc = utcDateKey(nowMs());
      const snap = await db.collection("ai_daily_usage").doc(`${entitlement.uid}_${dateUtc}`).get();
      const used = snap.exists ? Math.max(0, Math.floor(Number(snap.data().count) || 0)) : 0;
      res.status(200).json({
        ok: true,
        usage: {
          dateUtc,
          used,
          limit: entitlement.limit,
          remaining: entitlement.limit === null ? null : Math.max(0, entitlement.limit - used),
          isAdmin: entitlement.isAdmin,
          tier: entitlement.tier
        }
      });
    } catch (err) {
      sendError(res, err);
    }
  }

  async function handleAiTutor(req, res) {
    return executeGatedAiRequest(req, res, "/ai/tutor", (body, modelConfig) => {
      const userMessage = safeString(body.userMessage, 1500);
      if (!userMessage) {
        const err = new Error("userMessage is required.");
        err.status = 400;
        throw err;
      }
      const scenario = safeString(body.scenario || "Daily conversation", 80);
      const difficulty = safeString(body.difficulty || "INTERMEDIATE", 24).toUpperCase();
      const nativeLanguage = safeString(body.nativeLanguage || "Bengali", 30);
      const cefrLevel = safeCefr(body.cefrLevel);
      const coachStyle = safeCoachStyle(body.coachStyle);
      const history = sanitizeHistory(body.history, 8, 1000);

      const prompt = `Scenario: ${scenario} | Difficulty: ${difficulty} | Learner CEFR: ${cefrLevel} | Native Language: ${nativeLanguage}.\n${coachStyleDirective(coachStyle)}\n\nLearner says: "${userMessage}"`;

      return {
        payload: {
          systemInstruction: { parts: [{ text: TUTOR_SYSTEM_INSTRUCTION }] },
          contents: [...history, { role: "user", parts: [{ text: prompt }] }],
          generationConfig: {
            responseMimeType: "application/json",
            responseSchema: TUTOR_RESPONSE_SCHEMA,
            maxOutputTokens: modelConfig.maxOutputTokens,
            temperature: 0.7
          }
        },
        parse: (json) => {
          const parsed = parseJsonSafe(extractText(json));
          return {
            conversationalReply: safeString(parsed.conversationalReply, 1500) || "That's a great thought! Tell me a little more.",
            hasMistake: Boolean(parsed.hasMistake),
            intendedSentence: safeString(parsed.intendedSentence, 500),
            originalSentence: safeString(parsed.originalSentence, 500),
            correctedSentence: safeString(parsed.correctedSentence, 500),
            mistakeExplanation: safeString(parsed.mistakeExplanation, 800),
            bengaliExplanation: safeString(parsed.bengaliExplanation, 800),
            naturalAlternative: safeString(parsed.naturalAlternative, 500),
            fluencyTip: safeString(parsed.fluencyTip, 500),
            repeatPrompt: safeString(parsed.repeatPrompt, 500),
            suggestedReplies: safeStringArray(parsed.suggestedReplies, 3, 200)
          };
        }
      };
    });
  }

  async function handleAiVoiceCall(req, res) {
    return executeGatedAiRequest(req, res, "/ai/voice-call", (body, modelConfig) => {
      const userMessage = safeString(body.userMessage, 1200);
      if (!userMessage) {
        const err = new Error("userMessage is required.");
        err.status = 400;
        throw err;
      }
      const personaName = safeString(body.personaName || "SpeakMate", 40);
      const scenario = safeString(body.scenario || "Daily chat", 80);
      const difficulty = safeString(body.difficulty || "INTERMEDIATE", 24).toUpperCase();
      const nativeLanguage = safeString(body.nativeLanguage || "Bengali", 30);
      const cefrLevel = safeCefr(body.cefrLevel);
      const history = sanitizeHistory(body.history, 6, 800);

      const prompt = `Persona: ${personaName} | Topic: ${scenario} | Level: ${difficulty}/${cefrLevel} | Native: ${nativeLanguage}\nUser said: "${userMessage}"`;

      return {
        payload: {
          systemInstruction: { parts: [{ text: VOICE_CALL_SYSTEM_INSTRUCTION }] },
          contents: [...history, { role: "user", parts: [{ text: prompt }] }],
          generationConfig: { maxOutputTokens: modelConfig.maxOutputTokens, temperature: 0.7 }
        },
        parse: (json) => parseVoiceCallOutput(extractText(json))
      };
    });
  }

  async function handleAiAnimatedTutor(req, res) {
    return executeGatedAiRequest(req, res, "/ai/animated-tutor", (body, modelConfig) => {
      const userMessage = safeString(body.userMessage, 1200);
      if (!userMessage) {
        const err = new Error("userMessage is required.");
        err.status = 400;
        throw err;
      }
      const tutorName = safeString(body.tutorName || "SpeakMate Tutor", 40);
      const topic = safeString(body.topic || "Daily conversation", 80);
      const cefrLevel = safeCefr(body.cefrLevel);
      const englishOnlyMode = Boolean(body.englishOnlyMode);
      const learnBengaliMode = Boolean(body.learnBengaliMode);
      const history = sanitizeHistory(body.history, 8, 800);

      const langRule = learnBengaliMode
        ? "TEACH BENGALI MODE: Teach daily-life Bengali language and natural Bengali replies! Include natural বাংলা sentences (plus brief Roman pronunciation or English meaning), make NATIVE show a clear 'বাংলা উত্তর (Bengali reply): ...' to practice, and make SUGGESTIONS 3 practical Bengali daily replies (বাংলা + pronunciation)."
        : englishOnlyMode
          ? "English-only immersion with humanistic daily warmth (NATIVE line must be - unless user explicitly asks for Bengali)"
          : "Humanistic Bilingual English + Bengali: converse warmly in English, react with real human empathy to daily life, and ALWAYS include a useful natural Bengali (বাংলা) meaning or daily Bengali reply tip on NATIVE.";

      const prompt = `Tutor: ${tutorName} | Topic: ${topic} | CEFR: ${cefrLevel} | Language Mode: ${langRule}\nLearner said: "${userMessage}"`;

      return {
        payload: {
          systemInstruction: { parts: [{ text: ANIMATED_TUTOR_SYSTEM_INSTRUCTION }] },
          contents: [...history, { role: "user", parts: [{ text: prompt }] }],
          generationConfig: { maxOutputTokens: modelConfig.maxOutputTokens, temperature: 0.72 }
        },
        parse: (json) => parseAnimatedTutorOutput(extractText(json))
      };
    });
  }

  async function handleAiFluencyXRay(req, res) {
    return executeGatedAiRequest(req, res, "/ai/fluency-xray", (body, modelConfig) => {
      const transcript = safeString(body.transcript, 6000);
      if (!transcript) {
        const err = new Error("transcript is required.");
        err.status = 400;
        throw err;
      }
      const topic = safeString(body.topic || "Free speaking", 160);
      const durationSeconds = Math.max(1, Math.min(120, Math.floor(Number(body.durationSeconds) || 60)));
      const wordsPerMinute = Math.max(0, Math.min(400, Math.floor(Number(body.wordsPerMinute) || 0)));
      const fillerCount = Math.max(0, Math.min(500, Math.floor(Number(body.fillerCount) || 0)));
      const cefrLevel = safeCefr(body.cefrLevel);

      const prompt = `Analyze this real 60-second English speaking transcript for a CEFR ${cefrLevel} learner.\nTopic: "${topic}" | Duration: ${durationSeconds}s | Pace: ${wordsPerMinute} WPM | Fillers: ${fillerCount}\nTranscript: "${transcript}"\nProvide objective scores, concrete 'Original -> Natural Upgraded' rewrites, and actionable drills.`;

      return {
        payload: {
          systemInstruction: { parts: [{ text: FLUENCY_SYSTEM_INSTRUCTION }] },
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          generationConfig: {
            responseMimeType: "application/json",
            responseSchema: FLUENCY_RESPONSE_SCHEMA,
            maxOutputTokens: modelConfig.maxOutputTokens
          }
        },
        parse: (json) => {
          const parsed = parseJsonSafe(extractText(json));
          return {
            overallScore: clampScore(parsed.overallScore),
            fluencyScore: clampScore(parsed.fluencyScore),
            grammarScore: clampScore(parsed.grammarScore),
            vocabularyScore: clampScore(parsed.vocabularyScore),
            confidenceScore: clampScore(parsed.confidenceScore),
            strengths: safeStringArray(parsed.strengths, 10, 280),
            weaknesses: safeStringArray(parsed.weaknesses, 10, 280),
            correctedSentences: safeStringArray(parsed.correctedSentences, 15, 320),
            recommendations: safeStringArray(parsed.recommendations, 10, 280),
            suggestedExercises: safeStringArray(parsed.suggestedExercises, 10, 280)
          };
        }
      };
    });
  }

  async function handleAiLessonGenerator(req, res) {
    return executeGatedAiRequest(req, res, "/ai/lesson-generator", (body, modelConfig) => {
      const topic = safeString(body.topic, 160);
      const goal = safeString(body.goal, 160);
      if (!topic || !goal) {
        const err = new Error("topic and goal are required.");
        err.status = 400;
        throw err;
      }
      const cefrLevel = safeCefr(body.cefrLevel);
      const durationMinutes = Math.max(5, Math.min(60, Math.floor(Number(body.durationMinutes) || 15)));
      const nativeLanguage = safeString(body.nativeLanguage || "Bengali", 30);

      const prompt = `Create a complete personalized English lesson for a CEFR ${cefrLevel} learner.\nGoal: ${goal} | Topic: ${topic} | Duration: ${durationMinutes} min | Native: ${nativeLanguage}.\nInclude Bengali (বাংলা) translations in vocabulary & grammar notes when native language is Bengali.`;

      return {
        payload: {
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          generationConfig: {
            responseMimeType: "application/json",
            responseSchema: LESSON_RESPONSE_SCHEMA,
            maxOutputTokens: modelConfig.maxOutputTokens
          }
        },
        parse: (json) => {
          const parsed = parseJsonSafe(extractText(json));
          return {
            title: safeString(parsed.title || topic, 140),
            introduction: safeString(parsed.introduction, 1500),
            grammarSummary: safeString(parsed.grammarSummary, 2000),
            vocabulary: safeStringArray(parsed.vocabulary, 15, 280),
            dialogueLines: safeStringArray(parsed.dialogueLines, 15, 320),
            exercises: safeStringArray(parsed.exercises, 15, 320),
            speakingTask: safeString(parsed.speakingTask, 1000)
          };
        }
      };
    });
  }

  async function handleAiTeacher(req, res) {
    return executeGatedAiRequest(req, res, "/ai/teacher", (body, modelConfig) => {
      const question = safeString(body.question, 1500);
      if (!question) {
        const err = new Error("question is required.");
        err.status = 400;
        throw err;
      }
      const nativeLanguage = safeString(body.nativeLanguage || "Bengali", 30);
      const cefrLevel = safeCefr(body.cefrLevel);
      const coachStyle = safeCoachStyle(body.coachStyle);

      const prompt = `Learner CEFR: ${cefrLevel} | Native Language: ${nativeLanguage}.\n${coachStyleDirective(coachStyle)}\n\nQuestion: ${question}`;

      return {
        payload: {
          systemInstruction: { parts: [{ text: TEACHER_SYSTEM_INSTRUCTION }] },
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          generationConfig: { maxOutputTokens: modelConfig.maxOutputTokens }
        },
        parse: (json) => ({
          answer: extractText(json)
        })
      };
    });
  }

  async function handleAiTranslate(req, res) {
    return executeGatedAiRequest(req, res, "/ai/translate", (body, modelConfig) => {
      const word = safeString(body.word, 80);
      if (!word) {
        const err = new Error("word is required.");
        err.status = 400;
        throw err;
      }
      const contextSentence = safeString(body.contextSentence || "", 400);
      const prompt = `Give a crisp 2-line definition for the English word "${word}" used in "${contextSentence}":\nLine 1: English meaning & part of speech.\nLine 2: Bengali (বাংলা) meaning & simple example.`;

      return {
        payload: {
          systemInstruction: { parts: [{ text: TEACHER_SYSTEM_INSTRUCTION }] },
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          generationConfig: { maxOutputTokens: modelConfig.maxOutputTokens }
        },
        parse: (json) => ({
          meaning: extractText(json)
        })
      };
    });
  }

  async function handleAiTts(req, res) {
    return executeGatedAiRequest(req, res, "/ai/tts", (body) => {
      const text = safeString(body.text, 1200);
      if (!text) {
        const err = new Error("text is required.");
        err.status = 400;
        throw err;
      }
      const requestedVoice = safeString(body.voiceName || "Kore", 32);
      const voiceName = ALLOWED_VOICES.has(requestedVoice) ? requestedVoice : "Kore";

      return {
        payload: {
          contents: [
            {
              role: "user",
              parts: [
                {
                  text: `Read aloud with genuine human warmth, natural emotion, and crystal-clear English and Bengali (বাংলা) pronunciation like a caring speaking tutor:\n${text}`
                }
              ]
            }
          ],
          generationConfig: {
            responseModalities: ["AUDIO"],
            speechConfig: {
              voiceConfig: {
                prebuiltVoiceConfig: { voiceName }
              }
            }
          }
        },
        parse: (json) => {
          const parts = json?.candidates?.[0]?.content?.parts;
          const audioPart = Array.isArray(parts)
            ? parts.find((p) => p?.inlineData?.data && String(p.inlineData.data).length > 0)
            : null;
          if (!audioPart) {
            throw new Error("TTS returned no inline audio part.");
          }
          return {
            audioBase64: String(audioPart.inlineData.data),
            mimeType: safeString(audioPart.inlineData.mimeType || "audio/pcm;rate=24000", 80)
          };
        }
      };
    });
  }

  return {
    handleGetAiUsage,
    handleAiTutor,
    handleAiVoiceCall,
    handleAiAnimatedTutor,
    handleAiFluencyXRay,
    handleAiLessonGenerator,
    handleAiTeacher,
    handleAiTranslate,
    handleAiTts,
    refundPreDispatchReservation
  };
}
