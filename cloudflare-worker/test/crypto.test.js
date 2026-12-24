import test from "node:test";
import assert from "node:assert/strict";
import {
  base64ToBytes,
  base64UrlToString,
  bytesToBase64,
  bytesToHex,
  bytesToUtf8,
  computeHmacSha256Hex,
  hexToBytes,
  importRs256PrivateKey,
  signRs256Jwt,
  timingSafeEqualBytes,
  utf8ToBytes,
  verifyHmacSha256Hex
} from "../src/crypto.js";

test("utf8 / hex / base64 round-trip cleanly", () => {
  const sample = "SpeakMate বাংলা ₹1 Trial";
  const bytes = utf8ToBytes(sample);
  assert.equal(bytesToUtf8(bytes), sample);
  assert.deepEqual(hexToBytes(bytesToHex(bytes)), bytes);
  assert.deepEqual(base64ToBytes(bytesToBase64(bytes)), bytes);
  assert.equal(hexToBytes("xyz"), null);
  assert.equal(hexToBytes("abc"), null);
});

test("Web Crypto HMAC-SHA256 verifies exact raw bytes and rejects tampering/whitespace", async () => {
  const secret = "test-webhook-secret-key-001";
  const rawBody = utf8ToBytes('{"event":"payment.success","order_id":"ord_1","amount":99}');
  const sig = await computeHmacSha256Hex(rawBody, secret);

  assert.equal(sig.length, 64);
  assert.equal(await verifyHmacSha256Hex(rawBody, sig, secret), true);
  assert.equal(await verifyHmacSha256Hex(rawBody, sig.toUpperCase(), secret), true);
  // Strict parity with functions/core.js: reject sha256= prefixed headers
  assert.equal(await verifyHmacSha256Hex(rawBody, `sha256=${sig}`, secret), false);

  // Whitespace mutation must fail raw-body HMAC verification
  const mutatedWhitespace = utf8ToBytes('{"event":"payment.success", "order_id":"ord_1","amount":99}');
  assert.equal(await verifyHmacSha256Hex(mutatedWhitespace, sig, secret), false);

  // Wrong secret or missing signature must fail
  assert.equal(await verifyHmacSha256Hex(rawBody, sig, "wrong-secret"), false);
  assert.equal(await verifyHmacSha256Hex(rawBody, "", secret), false);
  assert.equal(await verifyHmacSha256Hex(rawBody, "not-hex", secret), false);
  assert.equal(await verifyHmacSha256Hex(rawBody, sig, ""), false);
});

test("timingSafeEqualBytes compares length and content safely", () => {
  assert.equal(timingSafeEqualBytes(utf8ToBytes("abc"), utf8ToBytes("abc")), true);
  assert.equal(timingSafeEqualBytes(utf8ToBytes("abc"), utf8ToBytes("abd")), false);
  assert.equal(timingSafeEqualBytes(utf8ToBytes("abc"), utf8ToBytes("abcd")), false);
});

test("RS256 JWT signing with Web Crypto produces verifiable JWT", async () => {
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
  const pkcs8 = await crypto.subtle.exportKey("pkcs8", kp.privateKey);
  const pem = `-----BEGIN PRIVATE KEY-----\n${bytesToBase64(new Uint8Array(pkcs8))}\n-----END PRIVATE KEY-----`;

  const imported = await importRs256PrivateKey(pem);
  const jwt = await signRs256Jwt(
    { alg: "RS256", typ: "JWT" },
    { iss: "svc@example.iam.gserviceaccount.com", aud: "https://oauth2.googleapis.com/token", iat: 100, exp: 3700 },
    imported
  );

  const parts = jwt.split(".");
  assert.equal(parts.length, 3);
  assert.equal(JSON.parse(base64UrlToString(parts[0])).alg, "RS256");
  assert.equal(JSON.parse(base64UrlToString(parts[1])).iss, "svc@example.iam.gserviceaccount.com");

  const sigBytes = Uint8Array.from(atob(parts[2].replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
  const verified = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    kp.publicKey,
    sigBytes,
    utf8ToBytes(`${parts[0]}.${parts[1]}`)
  );
  assert.equal(verified, true);
});
