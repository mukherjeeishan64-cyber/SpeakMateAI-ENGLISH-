import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import {
  ROUTE_KEYS,
  createStandaloneServer,
  isPaymentsEnabled,
  validateAiEnv,
  validateFirebaseEnv,
  validatePaymentEnv
} from "./server.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT_DIR = path.resolve(__dirname, "..");

const TEST_SA = JSON.stringify({
  type: "service_account",
  project_id: "speakmate-render-test",
  client_email: "render-test@speakmate-render-test.iam.gserviceaccount.com",
  private_key: "-----BEGIN PRIVATE KEY-----\nFAKE_TEST_ONLY_NOT_REAL\n-----END PRIVATE KEY-----\n"
});
const TEST_GEMINI = "TEST_ONLY_GEMINI_KEY_SENTINEL";
const TEST_FAM = "TEST_ONLY_FAM_KEY_SENTINEL";

function validEnv(overrides = {}) {
  return {
    RENDER: "true",
    APP_ENV: "production",
    PAYMENTS_ENABLED: "true",
    ALLOW_LOCALHOST_CORS: "false",
    FIREBASE_SERVICE_ACCOUNT_JSON: TEST_SA,
    FIRESTORE_DATABASE_ID: "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a",
    GEMINI_API_KEY: TEST_GEMINI,
    FAMGATEWAY_API_KEY: TEST_FAM,
    PUBLIC_BACKEND_BASE_URL: "https://speakmate-test.onrender.com",
    FAMGATEWAY_WEBHOOK_URL: "https://speakmate-test.onrender.com/famgatewayWebhook",
    ...overrides
  };
}

async function withServer(env, fn) {
  const hits = [];
  const routes = {};
  for (const route of ROUTE_KEYS) {
    routes[route] = async (req, res) => {
      hits.push({ route, method: req.method, query: req.query, body: req.body, raw: req.rawBody.toString("utf8") });
      res.status(200).json({ ok: true, route, method: req.method });
    };
  }
  const server = createStandaloneServer({
    getRoutes: async () => routes,
    env,
    logger: { warn() {}, error() {} }
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();
  const base = `http://127.0.0.1:${port}`;
  try {
    await fn(base, hits);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

function assertNoSecrets(text) {
  assert.doesNotMatch(text, new RegExp(TEST_GEMINI));
  assert.doesNotMatch(text, new RegExp(TEST_FAM));
  assert.doesNotMatch(text, /FAKE_TEST_ONLY_NOT_REAL/);
  assert.doesNotMatch(text, /private_key/i);
}

test("standalone /health accurately reports Firebase, Gemini, and paymentsConfigured without exposing secrets", async () => {
  // 1. All configured
  await withServer(validEnv(), async (base) => {
    const res = await fetch(`${base}/health`);
    const text = await res.text();
    assert.equal(res.status, 200);
    assert.equal(res.headers.get("x-content-type-options"), "nosniff");
    assertNoSecrets(text);
    assert.deepEqual(JSON.parse(text), {
      ok: true,
      platform: "render",
      environment: "production",
      firebaseConfigured: true,
      paymentsEnabled: true,
      paymentsConfigured: true,
      aiConfigured: true,
      configured: true
    });
  });

  // 2. Render default keeps payments disabled unless PAYMENTS_ENABLED=true
  await withServer(validEnv({ PAYMENTS_ENABLED: "" }), async (base) => {
    const body = await (await fetch(`${base}/health`)).json();
    assert.equal(isPaymentsEnabled({ RENDER: "true", PAYMENTS_ENABLED: "" }), false);
    assert.equal(body.paymentsEnabled, false);
    assert.equal(body.paymentsConfigured, false);
    assert.equal(body.configured, false);
    assert.equal(body.aiConfigured, true);
    assert.equal(body.firebaseConfigured, true);
  });

  // 3. Missing GEMINI_API_KEY disables only AI
  await withServer(validEnv({ GEMINI_API_KEY: "" }), async (base) => {
    const body = await (await fetch(`${base}/health`)).json();
    assert.equal(body.aiConfigured, false);
    assert.equal(body.paymentsConfigured, true);
    assert.equal(body.firebaseConfigured, true);
  });

  // 4. Malformed FIREBASE_SERVICE_ACCOUNT_JSON disables Firebase, AI, and Payments cleanly
  await withServer(validEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: "{broken" }), async (base) => {
    const res = await fetch(`${base}/health`);
    const text = await res.text();
    assert.equal(res.status, 200);
    assertNoSecrets(text);
    const body = JSON.parse(text);
    assert.equal(body.firebaseConfigured, false);
    assert.equal(body.aiConfigured, false);
    assert.equal(body.paymentsConfigured, false);
  });
});

test("all 23 API routes respond on standalone server, enforce CORS, validation, and PAYMENTS_ENABLED=false", async () => {
  await withServer(validEnv(), async (base, hits) => {
    assert.equal(ROUTE_KEYS.length, 23);

    for (const route of ROUTE_KEYS) {
      const opt = await fetch(`${base}${route}`, {
        method: "OPTIONS",
        headers: { Origin: "https://speakmate-test.onrender.com" }
      });
      assert.equal(opt.status, 204, `Expected OPTIONS 204 for ${route}`);
      assert.equal(opt.headers.get("access-control-allow-origin"), "https://speakmate-test.onrender.com");

      const post = await fetch(`${base}${route}/`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ userMessage: "hi" })
      });
      assert.equal(post.status, 200, `Expected POST 200 for ${route}`);
    }
    assert.equal(hits.length, 23);

    // Localhost CORS blocked when ALLOW_LOCALHOST_CORS=false
    const localCors = await fetch(`${base}/ai/tutor`, {
      method: "OPTIONS",
      headers: { Origin: "http://localhost:3000" }
    });
    assert.equal(localCors.headers.get("access-control-allow-origin"), null);

    // GET alias maps query order_id to POST body
    const statusRes = await fetch(`${base}/api/payments/famgateway/status?order_id=fg_test_1`);
    assert.equal(statusRes.status, 200);
    assert.equal(hits.at(-1).method, "POST");
    assert.equal(hits.at(-1).body.orderId, "fg_test_1");

    // 404, 400, 413
    assert.equal((await fetch(`${base}/unknown-route`)).status, 404);
    assert.equal(
      (await fetch(`${base}/ai/tutor`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: "{bad"
      })).status,
      400
    );
    assert.equal(
      (await fetch(`${base}/ai/tutor`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: "x".repeat(1024 * 1024 + 16)
      })).status,
      413
    );
  });

  // Payment mutation routes fail closed (503) when PAYMENTS_ENABLED=false even with FAMGATEWAY_API_KEY set
  await withServer(validEnv({ PAYMENTS_ENABLED: "false" }), async (base) => {
    for (const p of ["/createFamOrder", "/verifyFamOrder", "/famgatewayWebhook", "/api/payments/famgateway/create-order"]) {
      const r = await fetch(`${base}${p}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: "{}"
      });
      assert.equal(r.status, 503, `Expected 503 on ${p} when PAYMENTS_ENABLED=false`);
    }
    // AI routes stay independent of PAYMENTS_ENABLED=false
    assert.equal(
      (await fetch(`${base}/ai/tutor`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ userMessage: "hi" })
      })).status,
      200
    );
  });

  // AI routes fail closed (503) when GEMINI_API_KEY is missing
  await withServer(validEnv({ GEMINI_API_KEY: "" }), async (base) => {
    const r = await fetch(`${base}/ai/tutor`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ userMessage: "hi" })
    });
    assert.equal(r.status, 503);
  });
});

test("render.yaml, package.json, and aiService.js satisfy Render Node 20 and TTS model requirements", () => {
  const pkg = JSON.parse(fs.readFileSync(path.join(ROOT_DIR, "functions/package.json"), "utf8"));
  assert.equal(pkg.scripts.start, "node server.js");
  assert.match(pkg.engines.node, /^20/);

  const renderYaml = fs.readFileSync(path.join(ROOT_DIR, "render.yaml"), "utf8");
  assert.match(renderYaml, /rootDir:\s*functions/);
  assert.match(renderYaml, /plan:\s*free/);
  assert.match(renderYaml, /startCommand:\s*npm start/);
  assert.match(renderYaml, /healthCheckPath:\s*\/health/);
  assert.match(renderYaml, /key:\s*PAYMENTS_ENABLED\s*\n\s*value:\s*"false"/);
  assert.match(renderYaml, /key:\s*GEMINI_TTS_MODEL\s*\n\s*value:\s*gemini-3\.8-flash-tts/);
  assert.doesNotMatch(renderYaml, /AIzaSy|BEGIN PRIVATE KEY/);

  const aiSrc = fs.readFileSync(path.join(ROOT_DIR, "functions/aiService.js"), "utf8");
  assert.match(aiSrc, /DEFAULT_TTS_MODEL\s*=\s*"gemini-3\.8-flash-tts"/);

  assert.equal(validateFirebaseEnv(validEnv()).ok, true);
  assert.equal(validateAiEnv(validEnv()).ok, true);
  assert.equal(validatePaymentEnv(validEnv()).ok, true);
});
