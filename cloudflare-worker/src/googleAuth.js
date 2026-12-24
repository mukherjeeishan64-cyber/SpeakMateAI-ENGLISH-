import { importRs256PrivateKey, signRs256Jwt } from "./crypto.js";

const DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token";
const DEFAULT_SCOPES = [
  "https://www.googleapis.com/auth/datastore",
  "https://www.googleapis.com/auth/identitytoolkit"
];

// Isolate-level caches keyed by client_email + scopes so each Worker isolate reuses
// the imported CryptoKey and short-lived OAuth2 access token across requests.
const keyCache = new Map();
const tokenCache = new Map();

/**
 * Mints and caches a short-lived Google OAuth2 access token using a Firebase
 * service account private key and Web Crypto RS256 JWT assertion.
 */
export function createGoogleAccessTokenProvider({
  serviceAccount,
  scopes = DEFAULT_SCOPES,
  fetchFn = globalThis.fetch,
  nowMs = () => Date.now()
}) {
  if (!serviceAccount?.client_email || !serviceAccount?.private_key) {
    throw new Error("Invalid service account credentials.");
  }
  const scopeStr = scopes.join(" ");
  const tokenUri = serviceAccount.token_uri || DEFAULT_TOKEN_URI;
  const cacheKey = `${serviceAccount.client_email}|${scopeStr}`;
  const pemHashKey = `${serviceAccount.client_email}|${serviceAccount.private_key.length}|${serviceAccount.private_key.slice(-24)}`;

  async function getPrivateKey() {
    let cached = keyCache.get(pemHashKey);
    if (!cached) {
      cached = await importRs256PrivateKey(serviceAccount.private_key);
      keyCache.set(pemHashKey, cached);
    }
    return cached;
  }

  return async function getAccessToken({ forceRefresh = false } = {}) {
    const now = nowMs();
    const cached = tokenCache.get(cacheKey);
    if (!forceRefresh && cached && cached.expiresAtMs - 60_000 > now) {
      return cached.accessToken;
    }

    const privateKey = await getPrivateKey();
    const iat = Math.floor(now / 1000);
    const exp = iat + 3600;
    const assertion = await signRs256Jwt(
      { alg: "RS256", typ: "JWT" },
      {
        iss: serviceAccount.client_email,
        scope: scopeStr,
        aud: tokenUri,
        iat,
        exp
      },
      privateKey
    );

    const body = new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    });

    const res = await fetchFn(tokenUri, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body.toString()
    });

    if (!res.ok) {
      const err = new Error(`OAuth2 token exchange failed (${res.status}).`);
      err.status = 503;
      throw err;
    }

    const json = await res.json();
    if (!json?.access_token) {
      const err = new Error("OAuth2 token response missing access_token.");
      err.status = 503;
      throw err;
    }

    const expiresInSec = Math.max(60, Math.floor(Number(json.expires_in) || 3600));
    tokenCache.set(cacheKey, {
      accessToken: json.access_token,
      expiresAtMs: now + expiresInSec * 1000
    });
    return json.access_token;
  };
}

export function clearGoogleAuthCaches() {
  keyCache.clear();
  tokenCache.clear();
}
