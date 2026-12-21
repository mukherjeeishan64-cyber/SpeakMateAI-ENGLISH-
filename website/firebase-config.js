/**
 * SpeakMate AI Official Download Website — Firebase Web Configuration
 *
 * Fill in `apiKey` and `appId` from:
 * Firebase Console -> Project Settings -> General -> Your apps -> Web app (</>)
 *
 * When deployed on Firebase Hosting (*.web.app / *.firebaseapp.com), this file
 * will also automatically try `/__/firebase/init.json` if `apiKey` or `appId`
 * is still blank.
 *
 * Note: Firebase Web API keys are public client identifiers restricted by
 * Firebase Auth, App Check, Firestore Rules, and Storage Rules — never put
 * server secrets or Admin SDK credentials in this file.
 */
export const FIREBASE_CONFIG = {
  apiKey: "",
  authDomain: "gen-lang-client-0077075850.firebaseapp.com",
  projectId: "gen-lang-client-0077075850",
  storageBucket: "gen-lang-client-0077075850.firebasestorage.app",
  messagingSenderId: "564516110887",
  appId: ""
};

/**
 * Existing Firestore database ID used by SpeakMate AI Android app.
 * Change to "(default)" if you deploy this website against a default database.
 */
export const FIRESTORE_DATABASE_ID =
  "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a";

/**
 * Single public configuration document stored in Firestore.
 * Writes are locked server-side via firestore.rules to verified admins only.
 */
export const SITE_CONFIG_COLLECTION = "website_config";
export const SITE_CONFIG_DOC_ID = "main";

/**
 * Verified primary administrator email (must also match firestore.rules & storage.rules).
 */
export const PRIMARY_ADMIN_EMAIL = "ishanmukherjee60@gmail.com";

function isValidConfigObject(cfg) {
  if (!cfg || typeof cfg !== "object") return false;
  const apiKey = String(cfg.apiKey || "").trim();
  const projectId = String(cfg.projectId || "").trim();
  const appId = String(cfg.appId || "").trim();
  return Boolean(
    apiKey.length > 10 &&
    !apiKey.includes("YOUR_") &&
    projectId.length > 0 &&
    appId.length > 8 &&
    !appId.includes("YOUR_")
  );
}

export function isFirebaseConfigured() {
  return isValidConfigObject(FIREBASE_CONFIG);
}

let cachedResolvedConfig = undefined;

/**
 * Returns the active Firebase Web configuration from `FIREBASE_CONFIG`, or
 * falls back to Firebase Hosting's reserved `/__/firebase/init.json` endpoint
 * when running on `*.web.app` / `*.firebaseapp.com`.
 */
export async function resolveFirebaseConfig() {
  if (isValidConfigObject(FIREBASE_CONFIG)) {
    return FIREBASE_CONFIG;
  }
  if (cachedResolvedConfig !== undefined) {
    return cachedResolvedConfig;
  }
  if (
    typeof window === "undefined" ||
    window.location.protocol !== "https:" ||
    !(
      window.location.hostname.endsWith(".web.app") ||
      window.location.hostname.endsWith(".firebaseapp.com")
    )
  ) {
    cachedResolvedConfig = null;
    return null;
  }

  try {
    const res = await fetch("/__/firebase/init.json", { cache: "no-store" });
    if (!res.ok) {
      cachedResolvedConfig = null;
      return null;
    }
    const hostedCfg = await res.json();
    const merged = { ...FIREBASE_CONFIG, ...hostedCfg };
    cachedResolvedConfig = isValidConfigObject(merged) ? merged : null;
    return cachedResolvedConfig;
  } catch {
    cachedResolvedConfig = null;
    return null;
  }
}
