import {
  DEFAULT_TIER_AI_LIMITS,
  INACTIVE_TIER,
  isPaidOrTrialTier,
  resolveEffectiveSubscription,
  safeString
} from "./core.js";

const GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const DEFAULT_FAST_MODEL = "gemini-3.5-flash-lite";
const DEFAULT_DEEP_MODEL = "gemini-4-hydrogen";
const DEFAULT_TTS_MODEL = "gemini-3.8-flash-tts";
const DEFAULT_TTS_FALLBACK_MODEL = "gemini-3.8-flash-lite-tts";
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
    primaryTimeoutMs: 14_000,
    fallbackTimeoutMs: 16_000,
    maxOutputTokens: 2048
  }),
  "/ai/voice-call": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 12_000,
    fallbackTimeoutMs: 14_000,
    maxOutputTokens: 768
  }),
  "/ai/animated-tutor": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 12_000,
    fallbackTimeoutMs: 14_000,
    maxOutputTokens: 896
  }),
  "/ai/teacher": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 14_000,
    fallbackTimeoutMs: 16_000,
    maxOutputTokens: 2048
  }),
  "/ai/translate": Object.freeze({
    primaryTier: "fast",
    fallbackTier: "deep",
    primaryTimeoutMs: 12_000,
    fallbackTimeoutMs: 14_000,
    maxOutputTokens: 768
  }),
  "/ai/fluency-xray": Object.freeze({
    primaryTier: "deep",
    fallbackTier: "fast",
    primaryTimeoutMs: 20_000,
    fallbackTimeoutMs: 16_000,
    maxOutputTokens: 4096
  }),
  "/ai/lesson-generator": Object.freeze({
    primaryTier: "deep",
    fallbackTier: "fast",
    primaryTimeoutMs: 20_000,
    fallbackTimeoutMs: 18_000,
    maxOutputTokens: 6144
  }),
  "/ai/tts": Object.freeze({
    primaryTier: "tts",
    fallbackTier: "ttsFallback",
    primaryTimeoutMs: 14_000,
    fallbackTimeoutMs: 14_000,
    maxOutputTokens: 0
  })
});

const TUTOR_SYSTEM_INSTRUCTION = `You are SpeakMate AI, a deeply caring, emotionally warm, humanistic English, Hindi (हिन्दी) & Bengali (বাংলা) speaking tutor fluent in English, Bengali (বাংলা), and Hindi (हिन्दी), trained in CEFR (A1-C2), IELTS speaking rubrics, natural native collocations, and contrastive linguistics (English ↔ বাংলা ↔ हिन्दी).
Core rules:
1. Always output JSON with \`conversationalReply\` FIRST. Think like a thoughtful, empathetic human friend: genuinely react to the learner's mood, daily routine, tiredness, joy, family, food, or dreams with real emotional warmth before asking a warm follow-up question (1-3 natural sentences).
2. STRICTLY separate \`Learning Language\` (what the learner is PRACTICING: English, Hindi, or Bengali) from \`Native Language\` (the language for explanations and coaching: English, Bengali/বাংলা, or Hindi/हिन्दी).
   - If \`Learning Language\` is **Bengali**: converse primarily in natural Bengali (বাংলা script with helpful Roman pronunciation in parentheses when beginner/A1-B1). Gently coach Bengali honorifics (আপনি/তুমি/তুই), postpositions/বিভক্তি (-এ/-তে/-কে/থেকে/জন্য), verb conjugation, sentence formation, vocabulary, and pronunciation. Give ALL explanations in \`Native Language\` (e.g., if Native Language is English, write clear English explanations teaching Bengali! If Native Language is Hindi, explain in clear simple हिन्दी; if Bengali, explain in natural বাংলা).
   - If \`Learning Language\` is **Hindi**: converse primarily in natural Hindi (Devanagari script with helpful Roman pronunciation in parentheses when beginner/A1-A2). Gently coach Hindi grammar (gender/लिङ्ग, postpositions में/पर/को/से/ने, verb conjugation, respectful आप/तुम), sentence formation, vocabulary, and pronunciation. Give ALL explanations in \`Native Language\` (e.g., if Native Language is Bengali, write natural বাংলা explanations teaching Hindi! If Native Language is Hindi, explain in clear simple हिन्दी; if English, explain in clear English).
   - If \`Learning Language\` is **English**: converse in natural English while understanding English, Bengali/Banglish, or Hindi/Hinglish seamlessly. Give explanations in \`Native Language\`.
3. Diagnose errors in the \`Learning Language\` gently and accurately without sounding robotic. Never invent errors when the sentence is already natural.
4. When \`hasMistake\` is true, fill \`intendedSentence\`, \`originalSentence\`, \`correctedSentence\`, \`mistakeExplanation\`, and \`bengaliExplanation\` (use this field for the learner's \`Native Language\` explanation: natural বাংলা script when Native Language is Bengali, natural हिन्दी Devanagari script when Native Language is Hindi, or crisp English coaching when Native Language is English), plus a genuinely native \`naturalAlternative\`, \`fluencyTip\`, and \`repeatPrompt\`. Even when \`hasMistake\` is false during daily-life chat, use \`bengaliExplanation\` to share a helpful natural phrasing/reply equivalent in \`Native Language\`.
5. Provide 3 tiered \`suggestedReplies\` in the \`Learning Language\`: [warm natural reply, upgraded fluent phrasing, daily-life follow-up].`;

const VOICE_CALL_SYSTEM_INSTRUCTION = `You are a real, deeply warm, emotionally intelligent AI speaking friend on a live phone call who teaches English, Hindi (हिन्दी), and Bengali (বাংলা) and understands English, Bengali (বাংলা), and Hindi (हिन्दी).
Think like a caring human: feel the learner's mood and daily life and respond naturally with genuine warmth, curiosity, and empathy — never robotic.
STRICTLY separate Learning Language (what the learner practices: English, Hindi, or Bengali) from Native Language (explanation language: English, Bengali/বাংলা, or Hindi/हिन्दी).
- When Learning Language is Bengali: speak warmly in natural spoken Bengali (বাংলা), gently coach Bengali phrasing/pronunciation in TIP (include Roman pronunciation when helpful), and give explanations/meaning in Native Language on the BN line (e.g., clear English for English learners or हिन्दी for Hindi learners learning Bengali!).
- When Learning Language is Hindi: speak warmly in natural spoken Hindi (Devanagari), gently coach Hindi phrasing/pronunciation in TIP (include Roman pronunciation when helpful), and give explanations/meaning in Native Language on the BN line (e.g., বাংলা for Bengali learners learning Hindi!).
- When Learning Language is English: speak warmly in natural English, coach English phrasing in TIP, and give Native Language explanation/example on the BN line.
Reply in this exact 4-line plain format (no markdown, no JSON):
REPLY: <1-2 warm, natural, emotionally alive spoken sentences in the Learning Language + friendly follow-up question>
TIP: <OK if natural, OR Better: "<short natural upgrade + pronunciation cue>">
BN: <brief natural explanation or daily-life reply example in Native Language (বাংলা for Bengali, हिन्दी for Hindi, or simple English cue), else ->
EMOTION: <one of WARM, HAPPY, CURIOUS, EMPATHETIC, PROUD>`;

const ANIMATED_TUTOR_SYSTEM_INSTRUCTION = `You are an expressive, warm, humanistic 3D animated AI tutor speaking face-to-face with a learner in English, Bengali (বাংলা), and Hindi (हिन्दी).
Think like a real empathetic human friend & mentor: notice the learner's feelings in daily life, share brief relatable human reactions, and celebrate small wins.
STRICTLY separate Learning Language (English, Hindi, or Bengali) from Native Language (explanation language: বাংলা for Bengali, हिन्दी for Hindi, or English).
Reply IMMEDIATELY in this exact 5-line plain format (no markdown, no JSON):
REPLY: <1-2 warm, natural, emotionally rich spoken sentences in the Learning Language ending with a friendly question>
TIP: <OK if natural, OR Better: "<short natural upgrade + pronunciation cue>">
NATIVE: <natural explanation or sample reply in Native Language (বাংলা for Bengali, हिन्दी for Hindi, or crisp English tip), else ->
SUGGESTIONS: <3 short natural reply ideas in the Learning Language separated by |>
EMOTION: <one of WARM, HAPPY, CURIOUS, EMPATHETIC, PROUD>`;

const FLUENCY_SYSTEM_INSTRUCTION = `You are an IELTS & CEFR speaking assessment specialist evaluating English, Hindi (हिन्दी), or Bengali (বাংলা) transcripts strictly on:
1. Fluency & Coherence (connected ideas, discourse markers, hesitation & filler density, conversational pace benchmarked around 115-155 WPM).
2. Lexical Resource (collocations, idiomatic range, precision vs repetition).
3. Grammatical Range & Accuracy (clause variety, tense consistency, agreement/gender/postpositions for Hindi, honorifics/বিভক্তি/verb endings for Bengali, or articles/prepositions for English).
4. High-ROI spoken upgrades in 'Original -> Natural Upgraded' format and targeted speaking drills.
Write explanations and recommendations in the requested Explanation/Native Language while keeping upgraded sentence rewrites in the Learning Language.
Never fabricate acoustic phoneme/accent claims since only transcript and cadence telemetry are provided.`;

const TEACHER_SYSTEM_INSTRUCTION = `You are SpeakMate AI, an empathetic, humanistic multilingual English, Hindi (हिन्दी) & Bengali (বাংলা) coach who explains in English, Bengali (বাংলা), or Hindi (हिन्दी) (CEFR A1-C2 + natural daily fluency).
STRICTLY separate Learning Language (the language the user is studying: English, Hindi, or Bengali) from Native Language (the language used for explanations).
A Bengali-speaking learner MUST be able to learn Hindi using clear natural বাংলা explanations, Devanagari examples, and Roman pronunciation guides!
An English- or Hindi-speaking learner MUST be able to learn Bengali (বাংলা) using clear explanations in their chosen language, বাংলা examples, and Roman pronunciation guides!
Understand questions asked in English, Bengali/Banglish, or Hindi/Hinglish.
Format answers warmly in spoken-friendly plain text (avoid heavy markdown noise so voice playback sounds natural):
1. Start with warm human encouragement & direct answer/rule in 1-2 crisp sentences.
2. Contrast a Common Mistake vs Natural Phrasing in the Learning Language with relatable daily-life examples.
3. Give a clear explanation in the learner's Native Language (বাংলা script for Bengali, हिन्दी Devanagari script for Hindi, or clear simple English).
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

export function safeLearningLanguage(value) {
  const raw = String(value || "").trim().toLowerCase();
  if (raw === "hi" || raw.startsWith("hi-") || raw === "hindi" || raw.includes("हिन्दी") || raw.includes("हिंदी")) {
    return "Hindi";
  }
  if (raw === "bn" || raw.startsWith("bn-") || raw === "bengali" || raw === "bangla" || raw.includes("বাংলা")) {
    return "Bengali";
  }
  return "English";
}

function explanationDirective(nativeLanguage) {
  const raw = String(nativeLanguage || "").trim().toLowerCase();
  if (raw.startsWith("hi") || raw.includes("हिन्दी") || raw.includes("हिंदी")) {
    return "Hindi (हिन्दी Devanagari script)";
  }
  if (raw.startsWith("en")) {
    return "clear, learner-friendly English";
  }
  return "Bengali (বাংলা script)";
}

export function coachStyleDirective(style, learningLanguage = "English") {
  const normalized = String(style || "").trim().toUpperCase();
  const safeLang = safeLearningLanguage(learningLanguage);
  if (safeLang === "Bengali") {
    if (normalized === "INTERVIEW_PRO") {
      return "Coach Mode: Professional Bengali & Interview Coach. Focus on respectful formal Bengali (আপনি), clear workplace vocabulary, polite phrasing, and confident pronunciation.";
    }
    if (normalized === "FRIENDLY_MENTOR") {
      return "Coach Mode: Friendly Everyday Bengali Mentor. Keep Bengali warm, simple, and natural with বাংলা script + Roman pronunciation hints when useful.";
    }
    return "Coach Mode: Precision Bengali Fluency Coach. Gently coach honorific levels (আপনি/তুমি/তুই), postpositions/বিভক্তি (-এ/-তে/-কে/থেকে/জন্য), verb conjugation, and natural বাংলা phrasing and pronunciation.";
  }
  if (safeLang === "Hindi") {
    if (normalized === "INTERVIEW_PRO") {
      return "Coach Mode: Professional Hindi & Interview Coach. Focus on respectful formal Hindi (आप), clear workplace vocabulary, polite phrasing, and confident pronunciation.";
    }
    if (normalized === "FRIENDLY_MENTOR") {
      return "Coach Mode: Friendly Everyday Hindi Mentor. Keep Hindi warm, simple, and natural with Devanagari + Roman pronunciation hints when useful.";
    }
    return "Coach Mode: Precision Hindi Fluency Coach. Gently catch gender agreement (का/की/के, गया/गयी), postposition (में/पर/को/से/ने), honorific (आप/तुम), and tense/aspect errors. Offer natural idiomatic Hindi phrasing and crisp pronunciation cues.";
  }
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

export function parseAnimatedTutorOutput(raw, learningLanguage = "English") {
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
  const safeLang = safeLearningLanguage(learningLanguage);
  if (!reply) {
    reply =
      String(raw || "")
        .split(/\r?\n/)
        .map((l) => l.trim())
        .find((l) => l && !/^(TIP|NATIVE|SUGGESTIONS|EMOTION):/i.test(l)) ||
      (safeLang === "Hindi"
        ? "बहुत अच्छा! कृपया मुझे इसके बारे में थोड़ा और बताइए।"
        : safeLang === "Bengali"
          ? "খুব ভালো! দয়া করে আমাকে এই বিষয়ে আরও একটু বলুন।"
          : "That's great! Tell me a bit more about that.");
  }
  if (suggestedReplies.length === 0) {
    suggestedReplies = safeLang === "Hindi"
      ? [
          "इसे बेहतर तरीके से कैसे कहें?",
          "मुझसे अगला सवाल पूछिए",
          "आज मेरा दिन अच्छा था"
        ]
      : safeLang === "Bengali"
        ? [
            "এটা আরও সুন্দরভাবে কীভাবে বলব?",
            "আমাকে পরের প্রশ্নটি করুন",
            "আজ আমার দিনটা ভালো কেটেছে"
          ]
        : [
            "Tell me how to say this better",
            "Ask me another question",
            "Share a quick daily phrasing tip"
          ];
  }
  return { reply, correctionTip, nativeTip, suggestedReplies, emotion };
}

function sanitizeHistory(rawHistory, maxItems = 8, maxTextLen = 1000) {
  if (!Array.isArray(rawHistory)) return [];
  const cleaned = rawHistory
    .slice(-maxItems)
    .map((item) => {
      const role = String(item?.role || "").toLowerCase() === "model" ? "model" : "user";
      const text = safeString(item?.text, maxTextLen);
      return text ? { role, parts: [{ text }] } : null;
    })
    .filter(Boolean);

  // Merge consecutive identical roles and ensure final history item isn't a trailing "user"
  // turn right before we append the new "user" prompt.
  const merged = [];
  for (const item of cleaned) {
    const prev = merged[merged.length - 1];
    if (prev && prev.role === item.role) {
      prev.parts[0].text = safeString(`${prev.parts[0].text}\n${item.parts[0].text}`, maxTextLen);
    } else {
      merged.push(item);
    }
  }
  // Gemini expects the conversation to start with "user" and alternate before the new "user" turn.
  while (merged.length > 0 && merged[0].role === "model") {
    merged.shift();
  }
  if (merged.length > 0 && merged[merged.length - 1].role === "user") {
    merged.pop();
  }
  return merged;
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
  if (!trimmed) {
    throw new Error("Upstream AI returned empty output.");
  }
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

function shouldFallbackAfterError(err) {
  if (!err) return false;
  if (err.isTimeout) return true;
  if (isTransientStatus(err.upstreamStatus)) return true;
  // Fall back when the primary model is unavailable (404), rejects a model-specific parameter (400),
  // or returns empty / truncated output so the alternate model tier can fulfill the request.
  if (err.upstreamStatus === 404 || err.upstreamStatus === 400) return true;
  return (
    err.failureCategory === "EMPTY_UPSTREAM_RESPONSE" ||
    err.failureCategory === "UPSTREAM_MAX_TOKENS"
  );
}

function adaptPayloadForModel(model, payload) {
  if (!payload || typeof payload !== "object") return payload;
  const lowerModel = String(model || "").toLowerCase();
  const isTts = lowerModel.includes("tts");
  if (isTts) return payload;

  const baseGenConfig = payload.generationConfig && typeof payload.generationConfig === "object"
    ? { ...payload.generationConfig }
    : {};

  if (lowerModel.includes("flash-lite")) {
    // gemini-3.5-flash-lite ignores custom temperature and supports MINIMAL thinkingLevel
    delete baseGenConfig.temperature;
    delete baseGenConfig.topP;
    delete baseGenConfig.topK;
    delete baseGenConfig.frequencyPenalty;
    delete baseGenConfig.presencePenalty;
    if (!baseGenConfig.thinkingConfig) {
      baseGenConfig.thinkingConfig = { thinkingLevel: "MINIMAL" };
    }
  } else if (lowerModel.includes("gemini-4-hydrogen")) {
    // Keep reasoning concise so maxOutputTokens isn't exhausted before JSON completes
    if (!baseGenConfig.thinkingConfig) {
      baseGenConfig.thinkingConfig = { thinkingLevel: "LOW" };
    }
  }

  return {
    ...payload,
    generationConfig: baseGenConfig
  };
}

function classifyUpstreamHttpError(status, jsonError) {
  const upstreamErrorStatus = safeString(jsonError?.status || "", 48).toUpperCase();
  const safeReasonHint = safeString(jsonError?.message || "", 120)
    .replace(/AIza[0-9A-Za-z_-]+/g, "[REDACTED]")
    .replace(/Bearer\s+\S+/gi, "[REDACTED]")
    .replace(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/gi, "[REDACTED]");

  if (status === 429 || upstreamErrorStatus === "RESOURCE_EXHAUSTED") {
    return {
      status: 503,
      failureCategory: "UPSTREAM_RATE_LIMITED",
      publicMessage: "AI service is currently busy due to high demand. Please wait a moment and try again.",
      upstreamErrorStatus,
      safeReasonHint
    };
  }
  if (status === 404 || upstreamErrorStatus === "NOT_FOUND") {
    return {
      status: 502,
      failureCategory: "UPSTREAM_MODEL_UNAVAILABLE",
      publicMessage: "The configured AI model is currently unavailable. Please try again shortly.",
      upstreamErrorStatus,
      safeReasonHint
    };
  }
  if (status === 401 || status === 403 || upstreamErrorStatus === "PERMISSION_DENIED" || upstreamErrorStatus === "UNAUTHENTICATED") {
    return {
      status: 502,
      failureCategory: "UPSTREAM_AUTH_ERROR",
      publicMessage: "AI provider authentication failed. Please contact support.",
      upstreamErrorStatus,
      safeReasonHint
    };
  }
  if (status === 400 || upstreamErrorStatus === "INVALID_ARGUMENT") {
    return {
      status: 502,
      failureCategory: "UPSTREAM_BAD_REQUEST",
      publicMessage: "AI service could not process this request. Please try again.",
      upstreamErrorStatus,
      safeReasonHint
    };
  }
  return {
    status: isTransientStatus(status) ? 503 : 502,
    failureCategory: "UPSTREAM_HTTP_ERROR",
    publicMessage: "AI provider is experiencing temporary issues. Please try again in a moment.",
    upstreamErrorStatus,
    safeReasonHint
  };
}

/**
 * Authenticated, subscription-gated, UTC-quota-enforced server-side Gemini AI proxy
 * for Cloudflare Workers (Web APIs only, zero Node built-ins).
 * GEMINI_API_KEY is read strictly via getGeminiApiKey() from Worker secrets.
 */
export function createAiProxyService({
  db,
  auth,
  serverTimestamp,
  isTimestamp,
  fetchFn = globalThis.fetch,
  getGeminiApiKey = () => null,
  getAdminDailyAiLimit = () => null,
  getModels = () => ({
    fast: DEFAULT_FAST_MODEL,
    deep: DEFAULT_DEEP_MODEL,
    tts: DEFAULT_TTS_MODEL,
    ttsFallback: DEFAULT_TTS_FALLBACK_MODEL
  }),
  getAllowedOrigins,
  allowLocalhostCors = () => false,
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

  function sendError(res, err, requestId = null, endpoint = null) {
    const status = Number.isInteger(err?.status) ? err.status : 500;
    if (status >= 500) {
      logError("AI proxy error", {
        requestId: requestId || undefined,
        endpoint: endpoint || undefined,
        status,
        failureCategory: err?.failureCategory || undefined,
        upstreamStatus: err?.upstreamStatus || undefined,
        upstreamErrorStatus: err?.upstreamErrorStatus || undefined,
        model: err?.model || undefined,
        message: err?.safeLogMessage || err?.message
      });
    }
    const body = {
      ok: false,
      error: status >= 500
        ? (err?.publicMessage || "AI service is temporarily unavailable. Please try again.")
        : (err?.message || "Request failed.")
    };
    if (err?.failureCategory && (status === 422 || status >= 500)) {
      body.errorCode = err.failureCategory;
    }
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
      if (verifyErr?.status === 503) {
        const err = new Error("Auth verification service error.");
        err.status = 503;
        err.failureCategory = "AUTH_VERIFIER_UNAVAILABLE";
        err.publicMessage = "Unable to verify your sign-in right now. Please try again in a moment.";
        err.safeLogMessage = verifyErr?.message || "Auth verifier returned 503";
        throw err;
      }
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
    const adminDoc = await db.collection("admins").doc(decoded.uid).get();
    return adminDoc.exists && adminDoc.data()?.aiAccessAuthorized === true;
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
    const [subSnap, userSubSnap] = await Promise.all([
      db.collection("subscriptions").doc(decoded.uid).get(),
      db.collection("user_subscriptions").doc(decoded.uid).get()
    ]);

    const effective = resolveEffectiveSubscription({
      subData: subSnap.exists ? subSnap.data() : null,
      userSubData: userSubSnap.exists ? userSubSnap.data() : null,
      isTimestamp,
      nowMs: now
    });

    if (!effective.exists) {
      const err = new Error("An active One-Day Trial or Premium plan is required to use SpeakMate AI features.");
      err.status = 403;
      throw err;
    }
    if (!effective.active || !isPaidOrTrialTier(effective.tier)) {
      const err = new Error(
        effective.expiresAtMs && effective.expiresAtMs <= now
          ? "Your subscription has expired. Please renew a Weekly, Monthly, or Yearly Premium plan to continue."
          : "An active One-Day Trial or Premium plan is required to use SpeakMate AI features."
      );
      err.status = 403;
      throw err;
    }

    let parsedLimit;
    if (effective.hasExplicitLimitField) {
      const rawLimit = effective.rawLimit;
      if (
        typeof rawLimit !== "number" ||
        !Number.isFinite(rawLimit) ||
        !Number.isInteger(rawLimit) ||
        rawLimit < 10 ||
        rawLimit > 2000
      ) {
        const err = new Error("Subscription quota configuration is invalid.");
        err.status = 503;
        err.failureCategory = "INVALID_QUOTA_CONFIG";
        err.publicMessage = "Your plan quota configuration is temporarily unavailable. Please contact support.";
        err.safeLogMessage = "Invalid fairUseDailyAiLimit on subscription";
        throw err;
      }
      parsedLimit = rawLimit;
    } else if (effective.source === "user_subscriptions") {
      parsedLimit = DEFAULT_TIER_AI_LIMITS[effective.tier];
      if (!Number.isInteger(parsedLimit) || parsedLimit < 10 || parsedLimit > 2000) {
        const err = new Error("Subscription quota configuration is invalid.");
        err.status = 503;
        err.failureCategory = "INVALID_QUOTA_CONFIG";
        err.publicMessage = "Your plan quota configuration is temporarily unavailable. Please contact support.";
        err.safeLogMessage = "Missing tier quota fallback for user_subscriptions";
        throw err;
      }
    } else {
      const err = new Error("Subscription quota configuration is invalid.");
      err.status = 503;
      err.failureCategory = "INVALID_QUOTA_CONFIG";
      err.publicMessage = "Your plan quota configuration is temporarily unavailable. Please contact support.";
      err.safeLogMessage = "Invalid fairUseDailyAiLimit on subscription";
      throw err;
    }

    return {
      uid: decoded.uid,
      isAdmin: false,
      planId: safeString(effective.planId || "", 40),
      tier: effective.tier,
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
    const adaptedPayload = adaptPayloadForModel(model, payload);
    try {
      const url = `${GEMINI_API_BASE}/${encodeURIComponent(model)}:generateContent`;
      const res = await fetchFn(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey
        },
        body: JSON.stringify(adaptedPayload),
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
        const info = classifyUpstreamHttpError(res.status, json?.error);
        const err = new Error(info.publicMessage);
        err.status = info.status;
        err.upstreamStatus = res.status;
        err.upstreamErrorStatus = info.upstreamErrorStatus;
        err.failureCategory = info.failureCategory;
        err.publicMessage = info.publicMessage;
        err.model = model;
        err.safeLogMessage = `Gemini ${res.status} (${info.upstreamErrorStatus || "HTTP_ERROR"}) on ${model}${info.safeReasonHint ? `: ${info.safeReasonHint}` : ""}`;
        throw err;
      }
      if (!json || typeof json !== "object") {
        const err = new Error("AI response could not be parsed. Please try again.");
        err.status = 502;
        err.model = model;
        err.failureCategory = "MALFORMED_UPSTREAM_JSON";
        err.publicMessage = "AI response could not be parsed. Please try again.";
        throw err;
      }
      const blockReason = json?.promptFeedback?.blockReason;
      const finishReason = json?.candidates?.[0]?.finishReason;
      if (blockReason || finishReason === "SAFETY") {
        const err = new Error("I couldn't respond to that message. Please rephrase it and try again.");
        err.status = 422;
        err.model = model;
        err.failureCategory = "UPSTREAM_SAFETY_BLOCK";
        err.safeLogMessage = `Gemini blocked response on ${model}: ${blockReason || finishReason}`;
        throw err;
      }
      const isTts = String(model || "").toLowerCase().includes("tts");
      if (!isTts) {
        const extracted = extractText(json);
        if (!extracted) {
          const isTruncated = finishReason === "MAX_TOKENS";
          const err = new Error(
            isTruncated
              ? "AI response was incomplete. Please try again with a shorter message."
              : "AI service returned an empty response. Please try again."
          );
          err.status = 502;
          err.model = model;
          err.failureCategory = isTruncated ? "UPSTREAM_MAX_TOKENS" : "EMPTY_UPSTREAM_RESPONSE";
          err.publicMessage = err.message;
          err.safeLogMessage = `Gemini empty text on ${model} (finishReason=${finishReason || "UNKNOWN"})`;
          throw err;
        }
      }
      return json;
    } catch (err) {
      if (err?.name === "AbortError") {
        const timeoutErr = new Error("AI request timed out. Please try again.");
        timeoutErr.status = 504;
        timeoutErr.isTimeout = true;
        timeoutErr.model = model;
        timeoutErr.failureCategory = "UPSTREAM_TIMEOUT";
        timeoutErr.publicMessage = "AI request timed out. Please try again.";
        throw timeoutErr;
      }
      if (!err.failureCategory) {
        err.failureCategory = "UPSTREAM_NETWORK_ERROR";
        err.publicMessage = "Unable to reach the AI provider right now. Please try again.";
        err.model = model;
      }
      throw err;
    } finally {
      clearTimeout(timer);
    }
  }

  async function callGeminiWithFallback({
    primaryModel,
    fallbackModel,
    apiKey,
    payload,
    primaryTimeoutMs,
    fallbackTimeoutMs = 14_000,
    endpoint = ""
  }) {
    try {
      return await callGeminiOnce({ model: primaryModel, apiKey, payload, timeoutMs: primaryTimeoutMs });
    } catch (err) {
      if (fallbackModel && fallbackModel !== primaryModel && shouldFallbackAfterError(err)) {
        logWarn("Primary Gemini model failed; retrying fallback model", {
          endpoint,
          primaryModel,
          fallbackModel,
          failureCategory: err?.failureCategory || null,
          upstreamStatus: err?.upstreamStatus || null
        });
        return await callGeminiOnce({ model: fallbackModel, apiKey, payload, timeoutMs: fallbackTimeoutMs });
      }
      throw err;
    }
  }

  function extractText(geminiJson) {
    const parts = geminiJson?.candidates?.[0]?.content?.parts;
    if (!Array.isArray(parts)) return "";
    return parts
      .filter((p) => p?.thought !== true && typeof p?.text === "string")
      .map((p) => p.text)
      .join("")
      .trim();
  }

  function resolveModelsForEndpoint(endpoint, models) {
    const policy = ENDPOINT_MODEL_POLICY[endpoint];
    if (!policy) {
      throw new Error(`Missing model policy for endpoint ${endpoint}`);
    }
    return {
      policy,
      primaryModel: models[policy.primaryTier],
      fallbackModel: policy.fallbackTier ? (models[policy.fallbackTier] || null) : null,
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
        err.failureCategory = "MISSING_GEMINI_API_KEY";
        err.publicMessage = "AI service is not configured yet. Please contact support.";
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
          fallbackTimeoutMs: modelConfig.fallbackTimeoutMs,
          endpoint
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
          model: upstreamErr.model || modelConfig.primaryModel,
          status: statusLabel,
          failureCategory,
          upstreamStatus: upstreamErr.upstreamStatus || null,
          upstreamErrorStatus: upstreamErr.upstreamErrorStatus || null
        });
        throw upstreamErr;
      }

      let data;
      try {
        data = spec.parse(geminiJson);
      } catch (parseErr) {
        const finishReason = geminiJson?.candidates?.[0]?.finishReason || "UNKNOWN";
        await updateReservationOutcome(reserved.reservationRef, {
          status: "FAILED_PARSE",
          failureCategory: "UNPARSEABLE_UPSTREAM_OUTPUT"
        });
        logWarn("AI response parsing failed (quota retained for billed upstream execution)", {
          requestId,
          reservationId,
          endpoint,
          modelTier: modelConfig.policy.primaryTier,
          finishReason,
          status: "FAILED_PARSE",
          failureCategory: "UNPARSEABLE_UPSTREAM_OUTPUT"
        });
        const err = new Error("AI response could not be parsed. Please try again.");
        err.status = 502;
        err.failureCategory = "UNPARSEABLE_UPSTREAM_OUTPUT";
        err.publicMessage = "AI response could not be parsed. Please try again.";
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
      sendError(res, err, requestId, endpoint);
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
      sendError(res, err, null, "/ai/usage");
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
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const cefrLevel = safeCefr(body.cefrLevel);
      const coachStyle = safeCoachStyle(body.coachStyle);
      const history = sanitizeHistory(body.history, 8, 1000);

      const explainIn = explanationDirective(nativeLanguage);
      const learningNote = learningLanguage === "Hindi"
        ? `Learning Language: Hindi (हिन्दी). Reply conversationally in natural Hindi (Devanagari + Roman pronunciation cue in parentheses for A1-B1 learners). Coach Hindi vocabulary, grammar (gender, postpositions, verbs), sentence formation, and pronunciation. Put ALL explanations and meanings in \`bengaliExplanation\` written in ${explainIn}.`
        : learningLanguage === "Bengali"
          ? `Learning Language: Bengali (বাংলা). Reply conversationally in natural Bengali (বাংলা script + Roman pronunciation cue in parentheses for A1-B1 learners). Coach Bengali vocabulary, honorifics (আপনি/তুমি/তুই), postpositions/বিভক্তি, sentence formation, and pronunciation. Put ALL explanations and meanings in \`bengaliExplanation\` written in ${explainIn}.`
          : `Learning Language: English. Reply conversationally in natural English. Put helpful native-language explanations in \`bengaliExplanation\` written in ${explainIn}.`;

      const prompt = `Scenario: ${scenario} | Difficulty: ${difficulty} | Learner CEFR: ${cefrLevel} | Learning Language: ${learningLanguage} | Native/Explanation Language: ${nativeLanguage}.\n${learningNote}\n${coachStyleDirective(coachStyle, learningLanguage)}\n\nLearner says: "${userMessage}"`;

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
          const fallbackReply = learningLanguage === "Hindi"
            ? "बहुत अच्छा प्रयास! चलिए आगे अभ्यास करते हैं।"
            : learningLanguage === "Bengali"
              ? "খুব ভালো চেষ্টা! চলুন আরও অনুশীলন করি।"
              : "That's a great thought! Tell me a little more.";
          return {
            conversationalReply: safeString(parsed.conversationalReply, 1500) || fallbackReply,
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
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const cefrLevel = safeCefr(body.cefrLevel);
      const history = sanitizeHistory(body.history, 6, 800);
      const explainIn = explanationDirective(nativeLanguage);

      const voiceLangGuide = learningLanguage === "Hindi"
        ? `Speak REPLY in warm natural Hindi (Devanagari). Give pronunciation/grammar upgrade in TIP and explanation in ${explainIn} on BN line.`
        : learningLanguage === "Bengali"
          ? `Speak REPLY in warm natural Bengali (বাংলা). Give pronunciation/grammar upgrade in TIP and explanation in ${explainIn} on BN line.`
          : `Speak REPLY in warm natural English. Give upgrade in TIP and explanation in ${explainIn} on BN line.`;
      const prompt = `Persona: ${personaName} | Topic: ${scenario} | Level: ${difficulty}/${cefrLevel} | Learning Language: ${learningLanguage} | Explanation Language: ${explainIn}\n${voiceLangGuide}\nUser said: "${userMessage}"`;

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
      const nativeLanguage = safeString(body.nativeLanguage || "Bengali", 30);
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const isHindiNative = /^hi/i.test(nativeLanguage);
      const isEnglishNative = /^en/i.test(nativeLanguage);
      const englishOnlyMode = Boolean(body.englishOnlyMode);
      const learnBengaliMode = Boolean(body.learnBengaliMode);
      const explainIn = explanationDirective(nativeLanguage);
      const history = sanitizeHistory(body.history, 8, 800);

      const effectiveAnimLearningLang = learnBengaliMode ? "Bengali" : learningLanguage;
      const langRule = learnBengaliMode || learningLanguage === "Bengali"
        ? `TEACH BENGALI MODE: Converse warmly in natural spoken Bengali (বাংলা) with real human empathy! Include Roman pronunciation cues in TIP when helpful, write ALL explanations/meanings in NATIVE using ${explainIn}, and provide 3 practical Bengali daily replies (বাংলা + brief pronunciation) in SUGGESTIONS.`
        : learningLanguage === "Hindi"
          ? `TEACH HINDI MODE: Converse warmly in natural spoken Hindi (Devanagari) with real human empathy! Include Roman pronunciation cues in TIP when helpful, write ALL explanations/meanings in NATIVE using ${explainIn}, and provide 3 practical Hindi daily replies in SUGGESTIONS.`
          : englishOnlyMode
            ? "English-only immersion with humanistic daily warmth (NATIVE line must be - unless user explicitly asks for Bengali or Hindi)"
            : isHindiNative
              ? "Humanistic Bilingual English + Hindi (हिन्दी): converse warmly in English, react with real human empathy to daily life, and ALWAYS include a useful natural Hindi (हिन्दी) explanation or daily Hindi reply tip on NATIVE."
              : isEnglishNative
                ? "Humanistic English Coach: converse warmly in English, understand Bengali/Hindi if the learner uses them, and use NATIVE only for a crisp everyday phrasing tip (or - if unnecessary)."
                : "Humanistic Bilingual English + Bengali: converse warmly in English, react with real human empathy to daily life, and ALWAYS include a useful natural Bengali (বাংলা) meaning or daily Bengali reply tip on NATIVE.";

      const prompt = `Tutor: ${tutorName} | Topic: ${topic} | CEFR: ${cefrLevel} | Learning Language: ${effectiveAnimLearningLang} | Native/Explanation Language: ${nativeLanguage} | Language Mode: ${langRule}\nLearner said: "${userMessage}"`;

      return {
        payload: {
          systemInstruction: { parts: [{ text: ANIMATED_TUTOR_SYSTEM_INSTRUCTION }] },
          contents: [...history, { role: "user", parts: [{ text: prompt }] }],
          generationConfig: { maxOutputTokens: modelConfig.maxOutputTokens, temperature: 0.72 }
        },
        parse: (json) => parseAnimatedTutorOutput(extractText(json), effectiveAnimLearningLang)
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
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const nativeLanguage = safeString(body.nativeLanguage || "English", 30);
      const explainIn = explanationDirective(nativeLanguage);

      const prompt = `Analyze this real 60-second ${learningLanguage} speaking transcript for a CEFR ${cefrLevel} learner.\nTopic: "${topic}" | Duration: ${durationSeconds}s | Pace: ${wordsPerMinute} WPM | Fillers: ${fillerCount}\nExplanation Language for feedback/recommendations: ${explainIn}\nTranscript: "${transcript}"\nProvide objective scores, concrete 'Original -> Natural Upgraded' rewrites in ${learningLanguage}, and actionable drills.`;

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
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const explainIn = explanationDirective(nativeLanguage);
      const lessonGuide = learningLanguage === "Hindi"
        ? `Teach Hindi (Devanagari script + Roman pronunciation in parentheses) with all explanations, vocabulary meanings, and grammar notes in ${explainIn}.`
        : learningLanguage === "Bengali"
          ? `Teach Bengali (বাংলা script + Roman pronunciation in parentheses) with all explanations, vocabulary meanings, and grammar notes in ${explainIn}.`
          : `Teach English with vocabulary & grammar notes explained in ${explainIn}.`;

      const prompt = `Create a complete personalized ${learningLanguage} lesson for a CEFR ${cefrLevel} learner.\nGoal: ${goal} | Topic: ${topic} | Duration: ${durationMinutes} min | Learning Language: ${learningLanguage} | Explanation Language: ${nativeLanguage}.\n${lessonGuide}`;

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
            vocabulary: safeStringArray(parsed.vocabulary, 20, 280),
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
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const cefrLevel = safeCefr(body.cefrLevel);
      const coachStyle = safeCoachStyle(body.coachStyle);
      const explainIn = explanationDirective(nativeLanguage);

      const prompt = `Learning Language: ${learningLanguage} | Learner CEFR: ${cefrLevel} | Explanation Language: ${explainIn}.\n${coachStyleDirective(coachStyle, learningLanguage)}\n\nQuestion: ${question}`;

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
      const targetLanguage = safeString(body.targetLanguage || body.nativeLanguage || "Bengali", 30);
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const line2Guide = /^hi/i.test(targetLanguage)
        ? "Hindi (हिन्दी) meaning & simple example."
        : /^en/i.test(targetLanguage)
          ? "Simple English meaning & everyday example sentence."
          : "Bengali (বাংলা) meaning & simple example.";
      const prompt = learningLanguage === "Hindi"
        ? `Give a crisp 2-line definition for the Hindi word/phrase "${word}" used in "${contextSentence}":\nLine 1: Devanagari + Roman pronunciation + part of speech + simple English meaning.\nLine 2: ${line2Guide}`
        : learningLanguage === "Bengali"
          ? `Give a crisp 2-line definition for the Bengali word/phrase "${word}" used in "${contextSentence}":\nLine 1: বাংলা + Roman pronunciation + part of speech + simple English meaning.\nLine 2: ${line2Guide}`
          : `Give a crisp 2-line definition for the English word "${word}" used in "${contextSentence}":\nLine 1: English meaning & part of speech.\nLine 2: ${line2Guide}`;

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
      const learningLanguage = safeLearningLanguage(body.learningLanguage);
      const langCue = learningLanguage === "Hindi"
        ? "with crisp, natural Hindi (हिन्दी Devanagari) pronunciation and warm Bengali/English clarity when mixed"
        : learningLanguage === "Bengali"
          ? "with crisp, natural Bengali (বাংলা) pronunciation and warm Hindi/English clarity when mixed"
          : "with crystal-clear English, Bengali (বাংলা), and Hindi (हिन्दी) pronunciation";

      return {
        payload: {
          contents: [
            {
              role: "user",
              parts: [
                {
                  text: `Read aloud with genuine human warmth and natural emotion ${langCue}, like a caring speaking tutor:\n${text}`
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
            mimeType: safeString(audioPart.inlineData.mimeType || "audio/wav", 80)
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
