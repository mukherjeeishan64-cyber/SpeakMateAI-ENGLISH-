import http from "node:http";
import {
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

const PORT = Math.max(1, Number(process.env.PORT) || 8080);
const MAX_BODY_BYTES = 1024 * 1024; // 1 MB

const ROUTES = {
  "/createFamOrder": handleCreateFamOrder,
  "/verifyFamOrder": handleVerifyFamOrder,
  "/famgatewayWebhook": handleFamgatewayWebhook,
  "/checkMySubscription": handleCheckMySubscription,
  "/adminManagePlan": handleAdminManagePlan,
  "/adminUpdateUserSubscription": handleAdminUpdateUserSubscription,
  "/adminMarkRefund": handleAdminMarkRefund,
  // REST-style aliases pointing to the exact same verified handlers
  "/api/payments/famgateway/create-order": handleCreateFamOrder,
  "/api/payments/famgateway/status": handleVerifyFamOrder,
  "/api/payments/famgateway/webhook": handleFamgatewayWebhook,
  "/api/payments/famgateway/subscription": handleCheckMySubscription,
  // Authenticated Gemini AI proxy routes
  "/ai/usage": handleGetAiUsage,
  "/ai/tutor": handleAiTutor,
  "/ai/voice-call": handleAiVoiceCall,
  "/ai/animated-tutor": handleAiAnimatedTutor,
  "/ai/fluency-xray": handleAiFluencyXRay,
  "/ai/lesson-generator": handleAiLessonGenerator,
  "/ai/teacher": handleAiTeacher,
  "/ai/translate": handleAiTranslate,
  "/ai/tts": handleAiTts,
  // Server-authoritative gamification & privacy account deletion routes
  "/gamification/record-activity": handleRecordGamificationActivity,
  "/gamification/sync-leaderboard": handleSyncLeaderboard,
  "/account/delete": handleDeleteMyAccount
};

function readRawBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(new Error("Payload too large"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => resolve(Buffer.concat(chunks)));
    req.on("error", reject);
  });
}

function adaptResponse(nodeRes) {
  let statusCode = 200;
  return {
    set(name, value) {
      nodeRes.setHeader(name, value);
      return this;
    },
    status(code) {
      statusCode = code;
      nodeRes.statusCode = code;
      return this;
    },
    json(payload) {
      if (!nodeRes.headersSent) {
        nodeRes.statusCode = statusCode;
        nodeRes.setHeader("Content-Type", "application/json; charset=utf-8");
      }
      nodeRes.end(JSON.stringify(payload));
      return this;
    },
    send(body) {
      if (!nodeRes.headersSent) {
        nodeRes.statusCode = statusCode;
      }
      nodeRes.end(body ?? "");
      return this;
    }
  };
}

/**
 * Standalone portable Node.js 20 server for FamGateway + Firebase Admin.
 * Can run on any Node.js host with server-side environment variables
 * (no Firebase Secret Manager and no Firebase Blaze plan required).
 */
const server = http.createServer(async (nodeReq, nodeRes) => {
  const url = new URL(nodeReq.url || "/", "http://localhost");
  const res = adaptResponse(nodeRes);

  if (url.pathname === "/health" && nodeReq.method === "GET") {
    res.status(200).json({
      ok: true,
      paymentsConfigured: Boolean(String(process.env.FAMGATEWAY_API_KEY || "").trim()),
      aiConfigured: Boolean(String(process.env.GEMINI_API_KEY || "").trim())
    });
    return;
  }

  const handler = ROUTES[url.pathname];
  if (!handler) {
    res.status(404).json({ ok: false, error: "Route not found." });
    return;
  }

  try {
    const rawBody = await readRawBody(nodeReq);
    let parsedBody = {};
    if (rawBody.length > 0) {
      const contentType = String(nodeReq.headers["content-type"] || "").toLowerCase();
      if (contentType.includes("application/json")) {
        parsedBody = JSON.parse(rawBody.toString("utf8"));
        if (parsedBody === null || typeof parsedBody !== "object" || Array.isArray(parsedBody)) {
          res.status(400).json({ ok: false, error: "JSON body must be an object." });
          return;
        }
      }
    }
    const isStatusGetAlias =
      url.pathname === "/api/payments/famgateway/status" && nodeReq.method === "GET";
    if (isStatusGetAlias) {
      const orderIdParam = url.searchParams.get("order_id") || url.searchParams.get("orderId") || "";
      parsedBody = { orderId: orderIdParam };
    }
    const adaptedReq = {
      method: isStatusGetAlias ? "POST" : nodeReq.method,
      headers: nodeReq.headers,
      query: Object.fromEntries(url.searchParams.entries()),
      rawBody,
      body: parsedBody
    };
    await handler(adaptedReq, res);
  } catch (err) {
    if (err?.message === "Payload too large") {
      res.status(413).json({ ok: false, error: "Request payload too large." });
      return;
    }
    if (err instanceof SyntaxError) {
      res.status(400).json({ ok: false, error: "Invalid JSON body." });
      return;
    }
    console.error("HTTP server error", { message: err?.message });
    res.status(500).json({ ok: false, error: "Internal server error." });
  }
});

const expiryTimer = setInterval(() => {
  runExpireSubscriptions().catch((err) => {
    console.error("Scheduled expiry error", { message: err?.message });
  });
}, 15 * 60 * 1000);
expiryTimer.unref?.();

server.listen(PORT, () => {
  console.log(`SpeakMate AI FamGateway backend listening on port ${PORT}`);
});
