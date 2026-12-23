/**
 * Local Staging Environment & Smoke Test Runner (No External Auth Required)
 *
 * Boots the real pre-cached Firebase Firestore Emulator v1.22.0 with `firestore.rules`,
 * mounts SpeakMate AI's real `createNetlifyHandler()` + `service.js` + `aiService.js` +
 * `gamificationService.js` over a live local HTTP server, verifies real Firestore Rules
 * enforcement and live HTTP API behavior end-to-end, then shuts down cleanly.
 *
 * IMPORTANT:
 * - Strictly LOCAL ONLY (`127.0.0.1`). Zero production network calls or credentials.
 * - Payments are forced disabled (`PAYMENTS_ENABLED=false`).
 * - Gemini AI stays unconfigured (`GEMINI_API_KEY` blank) and fails closed (503).
 * - NOT production-ready and NOT reachable directly from an external physical phone.
 */
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import http from "node:http";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createNetlifyHandler } from "../netlify/lib/adapter.js";
import { createPaymentService } from "../functions/service.js";
import { createAiProxyService } from "../functions/aiService.js";
import { createGamificationService } from "../functions/gamificationService.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT_DIR = path.resolve(__dirname, "..");

const EMULATOR_JAR = path.join(
  process.env.FIREBASE_EMULATORS_PATH || "/opt/firebase-emulators",
  "cloud-firestore-emulator-v1.22.0.jar"
);
const EMULATOR_HOST = "127.0.0.1";
const EMULATOR_PORT = 8095;
const PROJECT_ID = "speakmate-local-staging";
const DB_BASE = `http://${EMULATOR_HOST}:${EMULATOR_PORT}/v1/projects/${PROJECT_ID}/databases/(default)/documents`;
const COMMIT_URL = `http://${EMULATOR_HOST}:${EMULATOR_PORT}/v1/projects/${PROJECT_ID}/databases/(default)/documents:commit`;
const RUN_QUERY_URL = `http://${EMULATOR_HOST}:${EMULATOR_PORT}/v1/projects/${PROJECT_ID}/databases/(default)/documents:runQuery`;
const DOC_PREFIX = `projects/${PROJECT_ID}/databases/(default)/documents`;
const API_PORT = 8787;
const API_BASE = `http://127.0.0.1:${API_PORT}`;

const SERVER_TS_SENTINEL = { __type: "SERVER_TIMESTAMP" };

class EmulatorTimestamp {
  constructor(ms) {
    this._ms = Number(ms);
  }
  toMillis() {
    return this._ms;
  }
  toDate() {
    return new Date(this._ms);
  }
  toISOString() {
    return new Date(this._ms).toISOString();
  }
  static fromMillis(ms) {
    return new EmulatorTimestamp(ms);
  }
  static now() {
    return new EmulatorTimestamp(Date.now());
  }
}

function encodeValue(v) {
  if (v === SERVER_TS_SENTINEL) {
    return { timestampValue: new Date().toISOString() };
  }
  if (v === null || v === undefined) return { nullValue: null };
  if (v instanceof EmulatorTimestamp) return { timestampValue: v.toISOString() };
  if (v instanceof Date) return { timestampValue: v.toISOString() };
  if (typeof v === "boolean") return { booleanValue: v };
  if (typeof v === "number") {
    return Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v };
  }
  if (typeof v === "string") return { stringValue: v };
  if (Array.isArray(v)) return { arrayValue: { values: v.map(encodeValue) } };
  if (typeof v === "object") {
    const fields = {};
    for (const [k, val] of Object.entries(v)) {
      if (val !== undefined) fields[k] = encodeValue(val);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(v) };
}

function decodeValue(fv) {
  if (!fv || typeof fv !== "object") return null;
  if ("nullValue" in fv) return null;
  if ("booleanValue" in fv) return Boolean(fv.booleanValue);
  if ("integerValue" in fv) return Number(fv.integerValue);
  if ("doubleValue" in fv) return Number(fv.doubleValue);
  if ("stringValue" in fv) return String(fv.stringValue);
  if ("timestampValue" in fv) return new EmulatorTimestamp(Date.parse(fv.timestampValue));
  if ("arrayValue" in fv) return (fv.arrayValue.values || []).map(decodeValue);
  if ("mapValue" in fv) return decodeFields(fv.mapValue.fields || {});
  return null;
}

function decodeFields(fields = {}) {
  const out = {};
  for (const [k, v] of Object.entries(fields)) {
    out[k] = decodeValue(v);
  }
  return out;
}

function encodeDocFields(obj = {}) {
  const fields = {};
  for (const [k, v] of Object.entries(obj)) {
    if (v !== undefined) fields[k] = encodeValue(v);
  }
  return fields;
}

function makeFakeJwt(claims) {
  const b64 = (obj) => Buffer.from(JSON.stringify(obj)).toString("base64url");
  return `${b64({ alg: "none", typ: "JWT" })}.${b64(claims)}.`;
}

async function emuFetch(url, { method = "GET", body, token = "owner" } = {}) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(url, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined
  });
  const text = await res.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = { raw: text };
  }
  return { status: res.status, ok: res.ok, json };
}

function createEmulatorDb() {
  function docRef(docPath) {
    const clean = docPath.replace(/^\/+|\/+$/g, "");
    const parts = clean.split("/");
    const id = parts[parts.length - 1];
    const fullName = `${DOC_PREFIX}/${clean}`;
    const url = `${DB_BASE}/${clean}`;
    return {
      id,
      path: clean,
      _fullName: fullName,
      collection(subName) {
        return collectionRef(`${clean}/${subName}`);
      },
      async get() {
        const res = await emuFetch(url);
        if (res.status === 404) {
          return { exists: false, id, ref: this, data: () => undefined };
        }
        if (!res.ok) throw new Error(`Emulator GET failed (${res.status}): ${JSON.stringify(res.json)}`);
        const data = decodeFields(res.json?.fields);
        return { exists: true, id, ref: this, data: () => data };
      },
      async set(data, opts = {}) {
        if (opts.merge) {
          const existing = await this.get();
          const merged = existing.exists ? { ...existing.data(), ...data } : { ...data };
          const res = await emuFetch(url, {
            method: "PATCH",
            body: { fields: encodeDocFields(merged) }
          });
          if (!res.ok) throw new Error(`Emulator SET(merge) failed (${res.status}): ${JSON.stringify(res.json)}`);
          return;
        }
        const res = await emuFetch(url, {
          method: "PATCH",
          body: { fields: encodeDocFields(data) }
        });
        if (!res.ok) throw new Error(`Emulator SET failed (${res.status}): ${JSON.stringify(res.json)}`);
      },
      async update(patch) {
        const existing = await this.get();
        if (!existing.exists) throw new Error(`Document not found for update: ${clean}`);
        const merged = { ...existing.data(), ...patch };
        const res = await emuFetch(url, {
          method: "PATCH",
          body: { fields: encodeDocFields(merged) }
        });
        if (!res.ok) throw new Error(`Emulator UPDATE failed (${res.status}): ${JSON.stringify(res.json)}`);
      },
      async delete() {
        const res = await emuFetch(url, { method: "DELETE" });
        if (!res.ok && res.status !== 404) {
          throw new Error(`Emulator DELETE failed (${res.status}): ${JSON.stringify(res.json)}`);
        }
      }
    };
  }

  function makeQuery(colPath, filters = [], limitVal = null) {
    return {
      where(field, op, value) {
        return makeQuery(colPath, [...filters, { field, op, value }], limitVal);
      },
      limit(n) {
        return makeQuery(colPath, filters, n);
      },
      async get() {
        const parts = colPath.split("/");
        const collectionId = parts.pop();
        const parent = parts.length > 0 ? `${DOC_PREFIX}/${parts.join("/")}` : DOC_PREFIX;
        const structuredQuery = { from: [{ collectionId }] };
        if (filters.length === 1) {
          structuredQuery.where = {
            fieldFilter: {
              field: { fieldPath: filters[0].field },
              op: "EQUAL",
              value: encodeValue(filters[0].value)
            }
          };
        } else if (filters.length > 1) {
          structuredQuery.where = {
            compositeFilter: {
              op: "AND",
              filters: filters.map((f) => ({
                fieldFilter: {
                  field: { fieldPath: f.field },
                  op: "EQUAL",
                  value: encodeValue(f.value)
                }
              }))
            }
          };
        }
        if (limitVal !== null) structuredQuery.limit = limitVal;
        const res = await emuFetch(
          `http://${EMULATOR_HOST}:${EMULATOR_PORT}/v1/${parent}:runQuery`,
          { method: "POST", body: { structuredQuery } }
        );
        if (!res.ok) throw new Error(`Emulator QUERY failed (${res.status}): ${JSON.stringify(res.json)}`);
        const docs = (res.json || [])
          .filter((row) => row.document)
          .map((row) => {
            const rel = row.document.name.replace(`${DOC_PREFIX}/`, "");
            const data = decodeFields(row.document.fields);
            return { id: rel.split("/").pop(), ref: docRef(rel), exists: true, data: () => data };
          });
        return { empty: docs.length === 0, size: docs.length, docs };
      }
    };
  }

  function collectionRef(colPath) {
    const clean = colPath.replace(/^\/+|\/+$/g, "");
    const baseQuery = makeQuery(clean);
    return {
      doc(id) {
        const docId = id || `auto_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
        return docRef(`${clean}/${docId}`);
      },
      where: baseQuery.where,
      limit: baseQuery.limit,
      get: baseQuery.get
    };
  }

  async function commitOps(ops) {
    if (ops.length === 0) return;
    const writes = [];
    for (const op of ops) {
      if (op.type === "set") {
        let data = op.data;
        if (op.opts?.merge) {
          const cur = await op.ref.get();
          data = cur.exists ? { ...cur.data(), ...op.data } : { ...op.data };
        }
        writes.push({ update: { name: op.ref._fullName, fields: encodeDocFields(data) } });
      } else if (op.type === "update") {
        const cur = await op.ref.get();
        if (!cur.exists) throw new Error(`Document missing for tx.update: ${op.ref.path}`);
        writes.push({ update: { name: op.ref._fullName, fields: encodeDocFields({ ...cur.data(), ...op.data }) } });
      } else if (op.type === "delete") {
        writes.push({ delete: op.ref._fullName });
      }
    }
    const res = await emuFetch(COMMIT_URL, { method: "POST", body: { writes } });
    if (!res.ok) throw new Error(`Emulator COMMIT failed (${res.status}): ${JSON.stringify(res.json)}`);
  }

  return {
    collection: collectionRef,
    batch() {
      const ops = [];
      return {
        set(ref, data, opts) { ops.push({ type: "set", ref, data, opts }); return this; },
        update(ref, data) { ops.push({ type: "update", ref, data }); return this; },
        delete(ref) { ops.push({ type: "delete", ref }); return this; },
        commit: () => commitOps(ops)
      };
    },
    async runTransaction(fn) {
      const ops = [];
      const tx = {
        get: (target) => target.get(),
        set(ref, data, opts) { ops.push({ type: "set", ref, data, opts }); },
        update(ref, data) { ops.push({ type: "update", ref, data }); },
        delete(ref) { ops.push({ type: "delete", ref }); }
      };
      const result = await fn(tx);
      await commitOps(ops);
      return result;
    }
  };
}

async function waitForEmulator(timeoutMs = 20000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(`http://${EMULATOR_HOST}:${EMULATOR_PORT}/`);
      if (res.status < 500) return;
    } catch {
      // still booting
    }
    await new Promise((r) => setTimeout(r, 250));
  }
  throw new Error("Firestore Emulator failed to become ready in time.");
}

function startEmulator() {
  const proc = spawn(
    "java",
    [
      "-jar",
      EMULATOR_JAR,
      "--host",
      EMULATOR_HOST,
      "--port",
      String(EMULATOR_PORT),
      "--project_id",
      PROJECT_ID,
      "--rules",
      path.join(ROOT_DIR, "firestore.rules")
    ],
    { stdio: ["ignore", "pipe", "pipe"] }
  );
  let logs = "";
  proc.stdout.on("data", (d) => { logs += d.toString(); });
  proc.stderr.on("data", (d) => { logs += d.toString(); });
  return { proc, getLogs: () => logs };
}

function startLocalHttpServer(handler) {
  return new Promise((resolve) => {
    const server = http.createServer(async (req, res) => {
      const chunks = [];
      for await (const c of req) chunks.push(c);
      const rawBody = Buffer.concat(chunks).toString("utf8");
      const out = await handler({
        httpMethod: req.method,
        path: (req.url || "/").split("?")[0],
        rawUrl: `http://127.0.0.1:${API_PORT}${req.url || "/"}`,
        headers: req.headers,
        body: rawBody,
        isBase64Encoded: false
      });
      res.writeHead(out.statusCode, out.headers);
      res.end(out.body);
    });
    server.listen(API_PORT, "127.0.0.1", () => resolve(server));
  });
}

async function run() {
  const emu = startEmulator();
  let server = null;
  try {
    await waitForEmulator();
    console.log(`[OK] Firestore Emulator v1.22.0 listening on ${EMULATOR_HOST}:${EMULATOR_PORT} (project: ${PROJECT_ID})`);

    const db = createEmulatorDb();
    const now = Date.now();
    const DAY = 24 * 60 * 60 * 1000;

    // Seed local-only test fixtures in the real Firestore Emulator (never production).
    const testUsers = {
      alice_token: { uid: "alice", email: "alice@local.test", email_verified: true, auth_time: Math.floor(now / 1000) },
      bob_token: { uid: "bob", email: "bob@local.test", email_verified: true, auth_time: Math.floor(now / 1000) },
      eve_token: { uid: "eve", email: "eve@local.test", email_verified: true, auth_time: Math.floor(now / 1000) }
    };
    const fakeAuth = {
      async verifyIdToken(token) {
        if (!testUsers[token]) throw new Error("Invalid local token");
        return testUsers[token];
      },
      async deleteUser() { /* emulator-only no-op */ }
    };

    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "Alice Local",
      email: "alice@local.test",
      xp: 0,
      streakDays: 1,
      lessonsCompletedCount: 0,
      speakingMinutesTotal: 0,
      currentLevel: "B1",
      accountSuspended: false,
      leaderboardOptIn: true,
      username: "AliceLocal",
      subscriptionTier: "PREMIUM_MONTHLY"
    });
    await db.collection("subscriptions").doc("alice").set({
      userId: "alice",
      planId: "monthly",
      tier: "PREMIUM_MONTHLY",
      active: true,
      status: "ACTIVE",
      fairUseDailyAiLimit: 250,
      expiresAt: EmulatorTimestamp.fromMillis(now + 30 * DAY)
    });
    await db.collection("users").doc("alice").collection("lesson_progress").doc("lesson_01").set({
      lessonId: "lesson_01",
      completed: true,
      score: 90
    });

    await db.collection("users").doc("bob").set({
      uid: "bob",
      displayName: "Bob Expired",
      email: "bob@local.test",
      xp: 120,
      streakDays: 3,
      lessonsCompletedCount: 2,
      speakingMinutesTotal: 15,
      currentLevel: "A2",
      accountSuspended: false,
      subscriptionTier: "NONE"
    });
    await db.collection("subscriptions").doc("bob").set({
      userId: "bob",
      planId: "weekly",
      tier: "PREMIUM_WEEKLY",
      active: false,
      status: "EXPIRED",
      fairUseDailyAiLimit: 120,
      expiresAt: EmulatorTimestamp.fromMillis(now - 2 * DAY)
    });
    await db.collection("trial_claims").doc("bob").set({
      uid: "bob",
      claimedAt: EmulatorTimestamp.fromMillis(now - 10 * DAY),
      status: "CLAIMED"
    });

    await db.collection("users").doc("eve").set({
      uid: "eve",
      displayName: "Eve Suspended",
      email: "eve@local.test",
      xp: 50,
      streakDays: 1,
      lessonsCompletedCount: 1,
      speakingMinutesTotal: 5,
      currentLevel: "A1",
      accountSuspended: true,
      leaderboardOptIn: true,
      username: "EveSuspended",
      subscriptionTier: "PREMIUM_MONTHLY"
    });
    await db.collection("subscriptions").doc("eve").set({
      userId: "eve",
      planId: "monthly",
      tier: "PREMIUM_MONTHLY",
      active: true,
      status: "ACTIVE",
      fairUseDailyAiLimit: 250,
      expiresAt: EmulatorTimestamp.fromMillis(now + 30 * DAY)
    });

    const localEnv = {
      APP_ENV: "staging",
      CONTEXT: "dev",
      PAYMENTS_ENABLED: "false",
      ALLOW_LOCALHOST_CORS: "false",
      FIRESTORE_DATABASE_ID: "(default)",
      // Format-only placeholder for adapter validation; never a real credential.
      FIREBASE_SERVICE_ACCOUNT_JSON: JSON.stringify({
        project_id: PROJECT_ID,
        client_email: "local-emulator@speakmate-local-staging.invalid",
        private_key: "LOCAL_EMULATOR_PLACEHOLDER_NOT_A_REAL_KEY"
      }),
      PUBLIC_BACKEND_BASE_URL: "https://local-staging.invalid",
      ALLOWED_ORIGINS: "https://local-staging.invalid",
      GEMINI_API_KEY: "",
      FAMGATEWAY_API_KEY: ""
    };

    const allowedOrigins = new Set(["https://local-staging.invalid"]);
    const paymentService = createPaymentService({
      db,
      auth: fakeAuth,
      serverTimestamp: () => SERVER_TS_SENTINEL,
      fromMillis: (ms) => EmulatorTimestamp.fromMillis(ms),
      nowTimestamp: () => EmulatorTimestamp.now(),
      isTimestamp: (v) => v instanceof EmulatorTimestamp,
      getApiKey: () => null,
      getWebhookUrl: () => "",
      getAllowedOrigins: () => allowedOrigins,
      primaryAdminEmail: "ishanmukherjee60@gmail.com",
      getTrialCutoffMs: () => Date.parse("2026-12-22T06:00:00Z")
    });
    const aiService = createAiProxyService({
      db,
      auth: fakeAuth,
      serverTimestamp: () => SERVER_TS_SENTINEL,
      fromMillis: (ms) => EmulatorTimestamp.fromMillis(ms),
      isTimestamp: (v) => v instanceof EmulatorTimestamp,
      getGeminiApiKey: () => null,
      getAllowedOrigins: () => allowedOrigins,
      primaryAdminEmail: "ishanmukherjee60@gmail.com"
    });
    const gamificationService = createGamificationService({
      db,
      auth: fakeAuth,
      serverTimestamp: () => SERVER_TS_SENTINEL,
      isTimestamp: (v) => v instanceof EmulatorTimestamp,
      getAllowedOrigins: () => allowedOrigins,
      primaryAdminEmail: "ishanmukherjee60@gmail.com"
    });

    const netlifyHandler = createNetlifyHandler({
      env: localEnv,
      logger: { warn() {}, error() {} },
      getService: async () => ({ ...paymentService, ...aiService, ...gamificationService })
    });

    server = await startLocalHttpServer(netlifyHandler);
    console.log(`[OK] Local staging HTTP backend listening on ${API_BASE}`);

    // 1. Health & staging isolation
    const healthRes = await fetch(`${API_BASE}/health`);
    const health = await healthRes.json();
    assert.equal(healthRes.status, 200);
    assert.equal(health.environment, "staging");
    assert.equal(health.stagingIsolated, true);
    assert.equal(health.paymentsEnabled, false);
    assert.equal(health.paymentsConfigured, false);
    assert.equal(health.aiConfigured, false);
    console.log("[PASS] 1. /health reports isolated staging, payments disabled, Gemini unconfigured");

    // 2. Payments disabled
    for (const p of ["/createFamOrder", "/verifyFamOrder", "/famgatewayWebhook", "/api/payments/famgateway/create-order"]) {
      const r = await fetch(`${API_BASE}${p}`, {
        method: "POST",
        headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
        body: "{}"
      });
      assert.equal(r.status, 503, `Expected 503 on ${p}`);
    }
    console.log("[PASS] 2. All payment mutation routes return 503 (disabled)");

    // 3. CORS isolation
    const cLocal = await fetch(`${API_BASE}/ai/tutor`, {
      method: "OPTIONS",
      headers: { Origin: "http://localhost:3000" }
    });
    assert.equal(cLocal.headers.get("access-control-allow-origin"), null);
    const cProd = await fetch(`${API_BASE}/ai/tutor`, {
      method: "OPTIONS",
      headers: { Origin: "https://gen-lang-client-0077075850.web.app" }
    });
    assert.equal(cProd.headers.get("access-control-allow-origin"), null);
    const cStage = await fetch(`${API_BASE}/ai/tutor`, {
      method: "OPTIONS",
      headers: { Origin: "https://local-staging.invalid" }
    });
    assert.equal(cStage.headers.get("access-control-allow-origin"), "https://local-staging.invalid");
    console.log("[PASS] 3. CORS blocks localhost & production web origin, allows staging origin");

    // 4. Real Firestore Security Rules enforced by Firestore Emulator v1.22.0
    const unauthRead = await emuFetch(`${DB_BASE}/users/alice`, { token: null });
    assert.equal(unauthRead.status, 403);
    const unauthSubWrite = await emuFetch(`${DB_BASE}/subscriptions/alice`, {
      method: "PATCH",
      token: null,
      body: { fields: encodeDocFields({ active: true, tier: "PREMIUM_YEARLY" }) }
    });
    assert.equal(unauthSubWrite.status, 403);

    const aliceJwt = makeFakeJwt({ sub: "alice", user_id: "alice", email: "alice@local.test", email_verified: true, aud: PROJECT_ID, iss: `https://securetoken.google.com/${PROJECT_ID}` });
    const bobJwt = makeFakeJwt({ sub: "bob", user_id: "bob", email: "bob@local.test", email_verified: true, aud: PROJECT_ID, iss: `https://securetoken.google.com/${PROJECT_ID}` });
    const eveJwt = makeFakeJwt({ sub: "eve", user_id: "eve", email: "eve@local.test", email_verified: true, aud: PROJECT_ID, iss: `https://securetoken.google.com/${PROJECT_ID}` });

    const aliceReadOwn = await emuFetch(`${DB_BASE}/users/alice`, { token: aliceJwt });
    assert.equal(aliceReadOwn.status, 200);
    const bobReadOwn = await emuFetch(`${DB_BASE}/users/bob`, { token: bobJwt });
    assert.equal(bobReadOwn.status, 200);
    const bobForgeXp = await emuFetch(`${DB_BASE}/users/bob?updateMask.fieldPaths=xp`, {
      method: "PATCH",
      token: bobJwt,
      body: { fields: encodeDocFields({ xp: 99999 }) }
    });
    assert.equal(bobForgeXp.status, 403);
    const eveLessonWrite = await emuFetch(`${DB_BASE}/users/eve/lesson_progress/l1`, {
      method: "PATCH",
      token: eveJwt,
      body: { fields: encodeDocFields({ lessonId: "l1", completed: true }) }
    });
    assert.equal(eveLessonWrite.status, 403);
    console.log("[PASS] 4. Real firestore.rules enforced by Emulator (unauth, XP forge, suspended write denied; owner reads allowed)");

    // 5. Live HTTP gamification + idempotency persisted inside real Firestore Emulator
    const unauthGam = await fetch(`${API_BASE}/gamification/record-activity`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ eventType: "LESSON_COMPLETED", entityId: "lesson_01" })
    });
    assert.equal(unauthGam.status, 401);

    const bobGam = await fetch(`${API_BASE}/gamification/record-activity`, {
      method: "POST",
      headers: { Authorization: "Bearer bob_token", "Content-Type": "application/json" },
      body: JSON.stringify({ eventType: "LESSON_COMPLETED", entityId: "lesson_01" })
    });
    assert.equal(bobGam.status, 403);

    const eveGam = await fetch(`${API_BASE}/gamification/record-activity`, {
      method: "POST",
      headers: { Authorization: "Bearer eve_token", "Content-Type": "application/json" },
      body: JSON.stringify({ eventType: "LESSON_COMPLETED", entityId: "lesson_01" })
    });
    assert.equal(eveGam.status, 403);

    const aliceGam1 = await fetch(`${API_BASE}/gamification/record-activity`, {
      method: "POST",
      headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
      body: JSON.stringify({ eventType: "LESSON_COMPLETED", entityId: "lesson_01", xpDelta: 9999 })
    });
    assert.equal(aliceGam1.status, 200);
    const aliceGam1Body = await aliceGam1.json();
    assert.equal(aliceGam1Body.ok, true);
    assert.equal(aliceGam1Body.duplicate, false);
    assert.ok(aliceGam1Body.xpAwarded > 0 && aliceGam1Body.xpAwarded < 9999);

    const aliceGam2 = await fetch(`${API_BASE}/gamification/record-activity`, {
      method: "POST",
      headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
      body: JSON.stringify({ eventType: "LESSON_COMPLETED", entityId: "lesson_01" })
    });
    assert.equal(aliceGam2.status, 200);
    const aliceGam2Body = await aliceGam2.json();
    assert.equal(aliceGam2Body.duplicate, true);
    assert.equal(aliceGam2Body.xpAwarded, 0);

    const aliceDocAfter = await db.collection("users").doc("alice").get();
    assert.equal(aliceDocAfter.data().xp, aliceGam1Body.xpAwarded);
    console.log(`[PASS] 5. /gamification/record-activity persisted server XP (${aliceGam1Body.xpAwarded}) & blocked duplicate replay in real Emulator`);

    // 6. Leaderboard sync persisted in real Firestore Emulator, suspended denied
    const eveLb = await fetch(`${API_BASE}/gamification/sync-leaderboard`, {
      method: "POST",
      headers: { Authorization: "Bearer eve_token", "Content-Type": "application/json" },
      body: "{}"
    });
    assert.equal(eveLb.status, 403);
    const aliceLb = await fetch(`${API_BASE}/gamification/sync-leaderboard`, {
      method: "POST",
      headers: { Authorization: "Bearer alice_token", "Content-Type": "application/json" },
      body: "{}"
    });
    assert.equal(aliceLb.status, 200);
    const lbDoc = await db.collection("leaderboard").doc("alice").get();
    assert.equal(lbDoc.exists, true);
    assert.equal(lbDoc.data().xp, aliceGam1Body.xpAwarded);
    console.log("[PASS] 6. /gamification/sync-leaderboard persisted in real Emulator & blocked suspended user");

    // 7. AI route fails closed without GEMINI_API_KEY
    const aiUsage = await fetch(`${API_BASE}/ai/usage`, {
      headers: { Authorization: "Bearer alice_token" }
    });
    assert.equal(aiUsage.status, 503);
    console.log("[PASS] 7. /ai/usage fails closed (503) when GEMINI_API_KEY is absent");

    // 8. Expired user can delete account while trial_claims survives in real Firestore Emulator
    const bobDel = await fetch(`${API_BASE}/account/delete`, {
      method: "POST",
      headers: { Authorization: "Bearer bob_token", "Content-Type": "application/json" },
      body: "{}"
    });
    assert.equal(bobDel.status, 200);
    assert.equal((await db.collection("users").doc("bob").get()).exists, false);
    assert.equal((await db.collection("trial_claims").doc("bob").get()).exists, true);
    console.log("[PASS] 8. /account/delete allowed for expired user & preserved trial_claims in real Emulator");

    console.log("\nALL 8/8 LIVE LOCAL STAGING SMOKE CHECKS PASSED.");
  } catch (err) {
    console.error("[FAIL]", err);
    if (emu.getLogs()) console.error("--- Emulator logs ---\n" + emu.getLogs().slice(-2000));
    process.exitCode = 1;
  } finally {
    if (server) server.close();
    emu.proc.kill("SIGTERM");
  }
}

run();
