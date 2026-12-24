import { base64UrlToBytes, base64UrlToString, utf8ToBytes } from "./crypto.js";

const FIREBASE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const IDENTITY_TOOLKIT_BASE = "https://identitytoolkit.googleapis.com/v1";

// Module-level JWKS cache honoring Cache-Control max-age
const jwksCache = new Map();

function makeAuthError(code, message) {
  const err = new Error(message);
  err.code = code;
  err.status = 401;
  return err;
}

function parseMaxAgeSeconds(cacheControlHeader) {
  const m = String(cacheControlHeader || "").match(/max-age=(\d+)/i);
  if (!m) return 3600;
  return Math.max(60, Math.min(86400, Number(m[1])));
}

function parseJwtParts(token) {
  const parts = String(token || "").split(".");
  if (parts.length !== 3 || !parts[0] || !parts[1] || !parts[2]) {
    throw makeAuthError("auth/argument-error", "Malformed Firebase ID token.");
  }
  let header;
  let payload;
  let signatureBytes;
  try {
    header = JSON.parse(base64UrlToString(parts[0]));
    payload = JSON.parse(base64UrlToString(parts[1]));
    signatureBytes = base64UrlToBytes(parts[2]);
  } catch {
    throw makeAuthError("auth/argument-error", "Could not decode Firebase ID token.");
  }
  return {
    signingInput: `${parts[0]}.${parts[1]}`,
    header,
    payload,
    signatureBytes
  };
}

/**
 * Pure Web-Crypto Firebase Auth verifier matching firebase-admin verifyIdToken(token, checkRevoked)
 * and getUser(uid) via Firebase public JWKS + Identity Toolkit REST accounts:lookup.
 */
export function createFirebaseAuthVerifier({
  projectId,
  getAccessToken,
  fetchFn = globalThis.fetch,
  jwksUrl = FIREBASE_JWKS_URL,
  nowMs = () => Date.now()
}) {
  if (!projectId) {
    throw new Error("projectId is required for Firebase Auth verification.");
  }
  const expectedIssuer = `https://securetoken.google.com/${projectId}`;

  async function loadJwks({ forceRefresh = false } = {}) {
    const now = nowMs();
    const cached = jwksCache.get(jwksUrl);
    if (!forceRefresh && cached && cached.expiresAtMs > now) {
      return cached.keysByKid;
    }

    const res = await fetchFn(jwksUrl, { method: "GET" });
    if (!res.ok) {
      const err = new Error(`Failed to fetch Firebase public keys (${res.status}).`);
      err.status = 503;
      throw err;
    }
    const json = await res.json();
    const keys = Array.isArray(json?.keys) ? json.keys : [];
    const keysByKid = new Map();
    for (const jwk of keys) {
      if (jwk?.kid && jwk.kty === "RSA") {
        keysByKid.set(jwk.kid, jwk);
      }
    }
    if (keysByKid.size === 0) {
      const err = new Error("Firebase JWKS returned no valid RSA keys.");
      err.status = 503;
      throw err;
    }

    const ttlSec = parseMaxAgeSeconds(res.headers?.get?.("cache-control"));
    jwksCache.set(jwksUrl, {
      keysByKid,
      expiresAtMs: now + ttlSec * 1000
    });
    return keysByKid;
  }

  async function lookupAccount(body) {
    if (typeof getAccessToken !== "function") {
      const err = new Error("Service account token provider required for revocation check.");
      err.status = 503;
      throw err;
    }
    const accessToken = await getAccessToken();
    const url = `${IDENTITY_TOOLKIT_BASE}/projects/${encodeURIComponent(projectId)}/accounts:lookup`;
    const res = await fetchFn(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${accessToken}`
      },
      body: JSON.stringify(body)
    });
    if (!res.ok) {
      const err = new Error(`Firebase Auth lookup failed (${res.status}).`);
      err.status = 503;
      throw err;
    }
    const json = await res.json();
    return Array.isArray(json?.users) ? json.users[0] || null : null;
  }

  async function verifyIdToken(token, checkRevoked = true) {
    const trimmed = String(token || "").trim();
    if (!trimmed) {
      throw makeAuthError("auth/argument-error", "Empty Firebase ID token.");
    }

    const { signingInput, header, payload, signatureBytes } = parseJwtParts(trimmed);
    if (header?.alg !== "RS256" || typeof header?.kid !== "string" || !header.kid) {
      throw makeAuthError("auth/invalid-id-token", "Unsupported Firebase ID token header.");
    }

    const nowSec = Math.floor(nowMs() / 1000);
    if (payload?.iss !== expectedIssuer) {
      throw makeAuthError("auth/invalid-id-token", "Invalid token issuer.");
    }
    if (payload?.aud !== projectId) {
      throw makeAuthError("auth/invalid-id-token", "Invalid token audience.");
    }
    if (typeof payload?.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) {
      throw makeAuthError("auth/invalid-id-token", "Invalid token subject.");
    }
    if (typeof payload?.exp !== "number" || payload.exp <= nowSec) {
      throw makeAuthError("auth/id-token-expired", "Firebase ID token has expired.");
    }
    if (typeof payload?.iat !== "number" || payload.iat > nowSec + 60) {
      throw makeAuthError("auth/invalid-id-token", "Invalid token issued-at claim.");
    }
    if (typeof payload?.auth_time !== "number" || payload.auth_time > nowSec + 60) {
      throw makeAuthError("auth/invalid-id-token", "Invalid token auth_time claim.");
    }

    let keysByKid = await loadJwks();
    let jwk = keysByKid.get(header.kid);
    if (!jwk) {
      // Handle Google public key rotation once by refreshing JWKS.
      keysByKid = await loadJwks({ forceRefresh: true });
      jwk = keysByKid.get(header.kid);
    }
    if (!jwk) {
      throw makeAuthError("auth/invalid-id-token", "Signing key not found.");
    }

    const cryptoKey = await crypto.subtle.importKey(
      "jwk",
      jwk,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"]
    );
    const validSig = await crypto.subtle.verify(
      "RSASSA-PKCS1-v1_5",
      cryptoKey,
      signatureBytes,
      utf8ToBytes(signingInput)
    );
    if (!validSig) {
      throw makeAuthError("auth/invalid-id-token", "Invalid Firebase ID token signature.");
    }

    if (checkRevoked) {
      const userRecord = await lookupAccount({ localId: [payload.sub] });
      if (!userRecord) {
        throw makeAuthError("auth/user-not-found", "User account no longer exists.");
      }
      if (userRecord.disabled === true) {
        throw makeAuthError("auth/user-disabled", "User account is disabled.");
      }
      const validSinceSec = Number(userRecord.validSince || 0);
      if (Number.isFinite(validSinceSec) && validSinceSec > 0 && payload.auth_time < validSinceSec) {
        throw makeAuthError("auth/id-token-revoked", "Firebase ID token has been revoked.");
      }
    }

    return {
      ...payload,
      uid: payload.sub,
      email: typeof payload.email === "string" ? payload.email : undefined,
      email_verified: payload.email_verified === true
    };
  }

  async function getUser(uid) {
    const cleanUid = String(uid || "").trim();
    if (!cleanUid) {
      throw makeAuthError("auth/invalid-uid", "UID is required.");
    }
    const userRecord = await lookupAccount({ localId: [cleanUid] });
    if (!userRecord) {
      throw makeAuthError("auth/user-not-found", "User not found.");
    }
    const createdMs = Number(userRecord.createdAt);
    return {
      uid: userRecord.localId || cleanUid,
      email: userRecord.email || null,
      emailVerified: userRecord.emailVerified === true,
      disabled: userRecord.disabled === true,
      metadata: {
        creationTime: Number.isFinite(createdMs) ? new Date(createdMs).toUTCString() : null
      }
    };
  }

  return { verifyIdToken, getUser };
}

export function clearJwksCache() {
  jwksCache.clear();
}
