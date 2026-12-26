export const DEFAULT_APP_ID = "com.aistudio.speakmate.kqzmxp";

const MAX_RELEASE_NOTES = 10;
const MAX_NOTE_LENGTH = 300;
const MAX_VERSION_NAME_LENGTH = 32;
const MAX_VERSION_CODE = 1_000_000;
const SHA256_HEX_RE = /^[a-f0-9]{64}$/i;
const IPV4_LITERAL_RE = /^\d{1,3}(?:\.\d{1,3}){3}$/;

const TRUSTED_DOWNLOAD_HOST_EXACT = new Set([
  "firebasestorage.googleapis.com",
  "gen-lang-client-0077075850.firebasestorage.app",
  "gen-lang-client-0077075850.web.app",
  "gen-lang-client-0077075850.firebaseapp.com",
  "speakmateai-english.ishanmukherjee60.workers.dev"
]);

function isTrustedDownloadHost(hostname) {
  const host = String(hostname || "").trim().toLowerCase();
  if (!host || host === "localhost" || host.endsWith(".local")) return false;
  if (IPV4_LITERAL_RE.test(host) || host.includes(":")) return false;
  if (TRUSTED_DOWNLOAD_HOST_EXACT.has(host)) return true;
  return host.endsWith(".firebasestorage.app");
}

/**
 * Validates that an APK download URL uses strict HTTPS, contains no userinfo,
 * targets no loopback/IP literal, and belongs to an allowlisted SpeakMate host.
 */
export function isValidHttpsUpdateUrl(raw) {
  const candidate = String(raw || "").trim();
  if (!candidate || candidate.length > 2048) return false;
  try {
    const parsed = new URL(candidate);
    if (parsed.protocol !== "https:") return false;
    if (parsed.username || parsed.password) return false;
    if (!isTrustedDownloadHost(parsed.hostname)) return false;
    return true;
  } catch {
    return false;
  }
}

function sanitizePositiveInt(raw, fallback = 1) {
  const num = Number(raw);
  if (!Number.isFinite(num)) return fallback;
  const intVal = Math.floor(num);
  if (intVal < 1) return fallback;
  return Math.min(intVal, MAX_VERSION_CODE);
}

function sanitizeReleaseNotes(docData) {
  const source = Array.isArray(docData?.releaseNotes)
    ? docData.releaseNotes
    : Array.isArray(docData?.whatsNew)
      ? docData.whatsNew
      : [];
  return source
    .filter((item) => typeof item === "string")
    .map((item) => item.trim().slice(0, MAX_NOTE_LENGTH))
    .filter(Boolean)
    .slice(0, MAX_RELEASE_NOTES);
}

/**
 * Normalizes Firestore `website_config/main` into the strict central
 * remote update configuration schema consumed by the Android app.
 */
export function normalizeUpdateConfig(docData, fallbackAppId = DEFAULT_APP_ID) {
  if (!docData || typeof docData !== "object") {
    return {
      appId: fallbackAppId,
      versionCode: 0,
      versionName: "",
      downloadUrl: "",
      releaseNotes: [],
      minimumSupportedVersionCode: 1,
      forceUpdate: false,
      published: false,
      sha256Checksum: "",
      releaseDate: "",
      fileSize: ""
    };
  }

  const rawAppId = typeof docData.packageName === "string"
    ? docData.packageName.trim()
    : typeof docData.appId === "string"
      ? docData.appId.trim()
      : "";
  const appId = /^[a-zA-Z0-9._-]{3,120}$/.test(rawAppId) ? rawAppId : fallbackAppId;

  const versionCode = sanitizePositiveInt(docData.versionCode, 0);
  const rawVersionName = typeof docData.versionName === "string" ? docData.versionName.trim() : "";
  const versionName = rawVersionName.slice(0, MAX_VERSION_NAME_LENGTH);

  const rawUrl = typeof docData.apkDownloadUrl === "string" && docData.apkDownloadUrl.trim()
    ? docData.apkDownloadUrl.trim()
    : typeof docData.downloadUrl === "string"
      ? docData.downloadUrl.trim()
      : "";
  const downloadUrl = isValidHttpsUpdateUrl(rawUrl) ? rawUrl : "";

  const releaseNotes = sanitizeReleaseNotes(docData);
  const rawMinSupported = sanitizePositiveInt(docData.minimumSupportedVersionCode, 1);
  const minimumSupportedVersionCode =
    versionCode > 0 ? Math.min(rawMinSupported, versionCode) : 1;

  const forceUpdate = docData.forceUpdate === true;
  // Fail closed: never advertise an update as published without a valid version & HTTPS trusted URL.
  const published =
    docData.published === true &&
    versionCode >= 1 &&
    Boolean(versionName) &&
    Boolean(downloadUrl);

  const rawSha = typeof docData.sha256Checksum === "string" ? docData.sha256Checksum.trim() : "";
  const sha256Checksum = SHA256_HEX_RE.test(rawSha) ? rawSha.toLowerCase() : "";

  const releaseDate = typeof docData.releaseDate === "string" ? docData.releaseDate.trim().slice(0, 64) : "";
  const fileSize = typeof docData.fileSize === "string" ? docData.fileSize.trim().slice(0, 32) : "";

  return {
    appId,
    versionCode,
    versionName,
    downloadUrl,
    releaseNotes,
    minimumSupportedVersionCode,
    forceUpdate: published ? forceUpdate : false,
    published,
    sha256Checksum,
    releaseDate,
    fileSize
  };
}

/**
 * Public read-only service serving `/app-update.json` directly from Firestore
 * `website_config/main` so publishing in Website Admin immediately updates all
 * installed Android apps without redeploying the Worker.
 */
export function createUpdateService({
  db,
  primaryAppId = DEFAULT_APP_ID
}) {
  async function handleGetAppUpdateConfig(req, res) {
    if (String(req?.method || "GET").toUpperCase() !== "GET") {
      return res.status(405).json({ ok: false, error: "Method not allowed." });
    }

    const snap = await db.doc("website_config/main").get();
    const payload = snap.exists
      ? normalizeUpdateConfig(snap.data(), primaryAppId)
      : normalizeUpdateConfig(null, primaryAppId);

    res.set("Cache-Control", "public, max-age=60, must-revalidate");
    res.set("Access-Control-Allow-Origin", "*");
    return res.status(200).json(payload);
  }

  return {
    handleGetAppUpdateConfig
  };
}
