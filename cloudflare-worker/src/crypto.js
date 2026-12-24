const utf8Encoder = new TextEncoder();
const utf8Decoder = new TextDecoder("utf-8", { fatal: true });

export function utf8ToBytes(str) {
  return utf8Encoder.encode(String(str ?? ""));
}

export function bytesToUtf8(bytes) {
  return utf8Decoder.decode(bytes);
}

export function bytesToHex(bytes) {
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let hex = "";
  for (let i = 0; i < arr.length; i += 1) {
    hex += arr[i].toString(16).padStart(2, "0");
  }
  return hex;
}

export function hexToBytes(hex) {
  const clean = String(hex || "").trim().toLowerCase();
  if (!clean || clean.length % 2 !== 0 || !/^[a-f0-9]+$/.test(clean)) {
    return null;
  }
  const out = new Uint8Array(clean.length / 2);
  for (let i = 0; i < out.length; i += 1) {
    out[i] = parseInt(clean.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

export function bytesToBase64(bytes) {
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let binary = "";
  const chunk = 0x8000;
  for (let i = 0; i < arr.length; i += chunk) {
    binary += String.fromCharCode(...arr.subarray(i, i + chunk));
  }
  return btoa(binary);
}

export function base64ToBytes(b64) {
  const clean = String(b64 || "").trim().replace(/\s+/g, "");
  const binary = atob(clean);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

export function bytesToBase64Url(bytes) {
  return bytesToBase64(bytes).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

export function stringToBase64Url(str) {
  return bytesToBase64Url(utf8ToBytes(str));
}

export function base64UrlToBytes(b64url) {
  let b64 = String(b64url || "").trim().replace(/-/g, "+").replace(/_/g, "/");
  const pad = b64.length % 4;
  if (pad === 2) b64 += "==";
  else if (pad === 3) b64 += "=";
  else if (pad === 1) throw new Error("Invalid base64url length");
  return base64ToBytes(b64);
}

export function base64UrlToString(b64url) {
  return bytesToUtf8(base64UrlToBytes(b64url));
}

export function pemPkcs8ToDer(pem) {
  const cleaned = String(pem || "")
    .replace(/\\n/g, "\n")
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  if (!cleaned) {
    throw new Error("Invalid PEM private key");
  }
  return base64ToBytes(cleaned);
}

export async function importRs256PrivateKey(pem) {
  const der = pemPkcs8ToDer(pem);
  return await crypto.subtle.importKey(
    "pkcs8",
    der,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
}

export async function signRs256Jwt(header, payload, privateKey) {
  const encodedHeader = stringToBase64Url(JSON.stringify(header));
  const encodedPayload = stringToBase64Url(JSON.stringify(payload));
  const signingInput = `${encodedHeader}.${encodedPayload}`;
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    privateKey,
    utf8ToBytes(signingInput)
  );
  return `${signingInput}.${bytesToBase64Url(new Uint8Array(sig))}`;
}

export function timingSafeEqualBytes(a, b) {
  const left = a instanceof Uint8Array ? a : new Uint8Array(a);
  const right = b instanceof Uint8Array ? b : new Uint8Array(b);
  if (left.length !== right.length) return false;
  let diff = 0;
  for (let i = 0; i < left.length; i += 1) {
    diff |= left[i] ^ right[i];
  }
  return diff === 0;
}

/**
 * Verifies FamGateway X-FamGateway-Signature using Web Crypto HMAC-SHA256
 * directly over the exact raw POST body bytes (never re-serialized JSON).
 */
export async function verifyHmacSha256Hex(rawBody, signatureHeader, secret) {
  if (!rawBody || !signatureHeader || !secret) return false;
  const sigHex = String(signatureHeader).trim().toLowerCase();
  if (!/^[a-f0-9]{64}$/.test(sigHex)) return false;

  const sigBytes = hexToBytes(sigHex);
  if (!sigBytes || sigBytes.length !== 32) return false;

  const bodyBytes =
    rawBody instanceof Uint8Array
      ? rawBody
      : rawBody instanceof ArrayBuffer
        ? new Uint8Array(rawBody)
        : utf8ToBytes(String(rawBody));

  const key = await crypto.subtle.importKey(
    "raw",
    utf8ToBytes(String(secret)),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["verify"]
  );
  return await crypto.subtle.verify("HMAC", key, sigBytes, bodyBytes);
}

export async function computeHmacSha256Hex(rawBody, secret) {
  const bodyBytes =
    rawBody instanceof Uint8Array
      ? rawBody
      : rawBody instanceof ArrayBuffer
        ? new Uint8Array(rawBody)
        : utf8ToBytes(String(rawBody));

  const key = await crypto.subtle.importKey(
    "raw",
    utf8ToBytes(String(secret)),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign("HMAC", key, bodyBytes);
  return bytesToHex(new Uint8Array(sig));
}
