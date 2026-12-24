import test from "node:test";
import assert from "node:assert/strict";
import { signRs256Jwt } from "../src/crypto.js";
import { clearJwksCache, createFirebaseAuthVerifier } from "../src/firebaseAuth.js";

async function generateRsaPair(kid) {
  const kp = await crypto.subtle.generateKey(
    {
      name: "RSASSA-PKCS1-v1_5",
      modulusLength: 2048,
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: "SHA-256"
    },
    true,
    ["sign", "verify"]
  );
  const publicJwk = { ...(await crypto.subtle.exportKey("jwk", kp.publicKey)), kid, alg: "RS256", use: "sig" };
  return { privateKey: kp.privateKey, publicJwk };
}

test("Firebase Auth verifier validates RS256 JWKS, rotates kid, checks revocation, and reads creationTime", async () => {
  clearJwksCache();
  const projectId = "speakmate-test-proj";
  const nowMs = Date.UTC(2026, 11, 24, 12, 0, 0);
  const nowSec = Math.floor(nowMs / 1000);

  const key1 = await generateRsaPair("kid-1");
  const key2 = await generateRsaPair("kid-2");

  let activeKeys = [key1.publicJwk];
  let jwksFetchCount = 0;
  let accountRecord = {
    localId: "uid-1",
    email: "learner@example.com",
    emailVerified: true,
    disabled: false,
    validSince: String(nowSec - 1000),
    createdAt: String(Date.UTC(2026, 11, 23, 0, 0, 0))
  };

  const fakeFetch = async (url) => {
    if (String(url).includes("jwks.test")) {
      jwksFetchCount += 1;
      return new Response(JSON.stringify({ keys: activeKeys }), {
        status: 200,
        headers: { "Content-Type": "application/json", "Cache-Control": "public, max-age=3600" }
      });
    }
    if (String(url).includes("accounts:lookup")) {
      return new Response(JSON.stringify({ users: accountRecord ? [accountRecord] : [] }), {
        status: 200,
        headers: { "Content-Type": "application/json" }
      });
    }
    return new Response("not found", { status: 404 });
  };

  const verifier = createFirebaseAuthVerifier({
    projectId,
    getAccessToken: async () => "fake-google-token",
    fetchFn: fakeFetch,
    jwksUrl: "https://jwks.test/keys",
    nowMs: () => nowMs
  });

  const makeToken = (privateKey, kid, overrides = {}) =>
    signRs256Jwt(
      { alg: "RS256", kid },
      {
        iss: `https://securetoken.google.com/${projectId}`,
        aud: projectId,
        sub: "uid-1",
        email: "learner@example.com",
        email_verified: true,
        iat: nowSec - 60,
        auth_time: nowSec - 60,
        exp: nowSec + 3600,
        ...overrides
      },
      privateKey
    );

  // Valid token passes and caches JWKS
  const token1 = await makeToken(key1.privateKey, "kid-1");
  const decoded1 = await verifier.verifyIdToken(token1, true);
  assert.equal(decoded1.uid, "uid-1");
  assert.equal(decoded1.email_verified, true);
  assert.equal(jwksFetchCount, 1);

  // Key rotation forces a single JWKS refresh
  activeKeys = [key1.publicJwk, key2.publicJwk];
  const token2 = await makeToken(key2.privateKey, "kid-2");
  const decoded2 = await verifier.verifyIdToken(token2, true);
  assert.equal(decoded2.uid, "uid-1");
  assert.equal(jwksFetchCount, 2);

  // Expired token rejected
  const expired = await makeToken(key2.privateKey, "kid-2", { exp: nowSec - 1 });
  await assert.rejects(() => verifier.verifyIdToken(expired, false), (err) => err.code === "auth/id-token-expired");

  // Wrong audience/issuer rejected
  const badAud = await makeToken(key2.privateKey, "kid-2", { aud: "other-proj" });
  await assert.rejects(() => verifier.verifyIdToken(badAud, false), (err) => err.code === "auth/invalid-id-token");

  const badIss = await makeToken(key2.privateKey, "kid-2", { iss: "https://securetoken.google.com/other" });
  await assert.rejects(() => verifier.verifyIdToken(badIss, false), (err) => err.code === "auth/invalid-id-token");

  // Revoked token (auth_time < validSince) rejected
  accountRecord = { ...accountRecord, validSince: String(nowSec - 10) };
  await assert.rejects(() => verifier.verifyIdToken(token2, true), (err) => err.code === "auth/id-token-revoked");

  // Disabled account rejected
  accountRecord = { ...accountRecord, validSince: "0", disabled: true };
  await assert.rejects(() => verifier.verifyIdToken(token2, true), (err) => err.code === "auth/user-disabled");

  // getUser returns metadata.creationTime
  accountRecord = { ...accountRecord, disabled: false };
  const userRecord = await verifier.getUser("uid-1");
  assert.equal(userRecord.uid, "uid-1");
  assert.equal(Date.parse(userRecord.metadata.creationTime), Date.UTC(2026, 11, 23, 0, 0, 0));
});
