import {
  FIRESTORE_DATABASE_ID,
  PRIMARY_ADMIN_EMAIL,
  SITE_CONFIG_COLLECTION,
  SITE_CONFIG_DOC_ID,
  resolveFirebaseConfig
} from "./firebase-config.js";
import { sanitizeEmail, sanitizeUrl } from "./app.js";

const FIREBASE_CDN = "https://www.gstatic.com/firebasejs/11.0.2";
const FUNCTIONS_BASE_URL = "https://speakmateai-english.ishanmukherjee60.workers.dev";

let fb = null; // Loaded lazily only when Firebase config is populated
let draftShots = [];
let draftFaqs = [];
let cachedPlans = [];
let cachedOrders = [];
let cachedTxns = [];
let cachedSubs = [];
let activePayView = "txns";
let plansLoadedOnce = false;

async function ensureFirebase() {
  if (fb) return fb;
  const activeConfig = await resolveFirebaseConfig();
  if (!activeConfig) return null;

  const [appMod, authMod, fsMod, storageMod] = await Promise.all([
    import(`${FIREBASE_CDN}/firebase-app.js`),
    import(`${FIREBASE_CDN}/firebase-auth.js`),
    import(`${FIREBASE_CDN}/firebase-firestore.js`),
    import(`${FIREBASE_CDN}/firebase-storage.js`)
  ]);

  const app = appMod.getApps().length
    ? appMod.getApp()
    : appMod.initializeApp(activeConfig);
  const auth = authMod.getAuth(app);
  const db = FIRESTORE_DATABASE_ID && FIRESTORE_DATABASE_ID !== "(default)"
    ? fsMod.getFirestore(app, FIRESTORE_DATABASE_ID)
    : fsMod.getFirestore(app);
  const storage = storageMod.getStorage(app);

  fb = { app, auth, db, storage, authMod, fsMod, storageMod };
  return fb;
}

export async function loadLiveSiteConfig() {
  try {
    const ctx = await ensureFirebase();
    if (!ctx) return null;
    const ref = ctx.fsMod.doc(ctx.db, SITE_CONFIG_COLLECTION, SITE_CONFIG_DOC_ID);
    const snap = await ctx.fsMod.getDoc(ref);
    if (!snap.exists()) return null;
    return snap.data();
  } catch {
    return null;
  }
}

async function isAuthorizedAdmin(user) {
  if (!user || !fb) return false;
  if (user.emailVerified && user.email?.toLowerCase() === PRIMARY_ADMIN_EMAIL.toLowerCase()) {
    return true;
  }
  try {
    const adminDoc = await fb.fsMod.getDoc(fb.fsMod.doc(fb.db, "admins", user.uid));
    return adminDoc.exists();
  } catch {
    return false;
  }
}

function createAdminCard(title, subtitle, onRemove) {
  const card = document.createElement("div");
  card.className = "admin-list-card";
  const row = document.createElement("div");
  row.className = "admin-row";
  const textCol = document.createElement("div");
  const strong = document.createElement("strong");
  strong.textContent = title;
  const sub = document.createElement("div");
  sub.style.fontSize = "0.82rem";
  sub.style.color = "var(--text-muted)";
  sub.textContent = subtitle;
  textCol.append(strong, sub);

  const removeBtn = document.createElement("button");
  removeBtn.type = "button";
  removeBtn.className = "btn btn-danger btn-sm";
  removeBtn.textContent = "Remove";
  removeBtn.addEventListener("click", onRemove);

  row.append(textCol, removeBtn);
  card.appendChild(row);
  return card;
}

let authListenerAttached = false;

export function initAdminModule({ onDataUpdated, getSiteData, showToast }) {
  const backdrop = document.getElementById("admin-modal-backdrop");
  const loginView = document.getElementById("admin-login-view");
  const dashView = document.getElementById("admin-dashboard-view");
  const notice = document.getElementById("admin-firebase-notice");
  const signedInLabel = document.getElementById("admin-signed-in-label");

  const openAdmin = async () => {
    backdrop?.classList.add("open");
    document.getElementById("mobile-drawer")?.classList.remove("open");

    const ctx = await ensureFirebase();
    if (!ctx) {
      if (notice) {
        notice.style.display = "block";
        notice.textContent =
          "Firebase Web App config is not set yet. Register a Web app in Firebase Console and add apiKey and appId to website/firebase-config.js (or redeploy to Firebase Hosting after registering the Web app), then sign in as administrator.";
      }
      if (loginView) loginView.style.display = "flex";
      if (dashView) dashView.style.display = "none";
      return;
    }

    if (notice) notice.style.display = "none";

    if (!authListenerAttached) {
      authListenerAttached = true;
      ctx.authMod.onAuthStateChanged(ctx.auth, async (user) => {
        if (user) {
          const ok = await isAuthorizedAdmin(user);
          if (!ok) {
            if (notice) {
              notice.style.display = "block";
              notice.textContent =
                `Signed in as ${user.email || user.uid}, which is not an authorized administrator. Writes are blocked server-side.`;
            }
            if (loginView) loginView.style.display = "flex";
            if (dashView) dashView.style.display = "none";
            return;
          }
          if (notice) notice.style.display = "none";
          if (signedInLabel) signedInLabel.textContent = `Verified Admin: ${user.email}`;
          if (loginView) loginView.style.display = "none";
          if (dashView) dashView.style.display = "block";
          populateForm(getSiteData());
          const plansPanelActive = document.getElementById("admin-panel-plans")?.classList.contains("active");
          if (plansPanelActive) {
            loadPlansAndPayments(showToast);
          }
        } else {
          plansLoadedOnce = false;
          if (loginView) loginView.style.display = "flex";
          if (dashView) dashView.style.display = "none";
        }
      });
    } else if (ctx.auth.currentUser && dashView?.style.display === "block") {
      populateForm(getSiteData());
    }
  };

  const closeAdmin = () => backdrop?.classList.remove("open");

  document.getElementById("open-admin-btn")?.addEventListener("click", openAdmin);
  document.getElementById("mobile-admin-btn")?.addEventListener("click", openAdmin);
  document.getElementById("footer-admin-btn")?.addEventListener("click", openAdmin);
  document.getElementById("admin-close-btn")?.addEventListener("click", closeAdmin);
  backdrop?.addEventListener("click", (e) => {
    if (e.target === backdrop) closeAdmin();
  });

  // Tab switching inside Admin modal
  document.querySelectorAll("[data-admin-tab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = btn.dataset.adminTab;
      document.querySelectorAll("[data-admin-tab]").forEach((b) => b.classList.toggle("active", b === btn));
      document.querySelectorAll(".admin-panel").forEach((p) => {
        p.classList.toggle("active", p.id === `admin-panel-${target}`);
      });
      const siteSaveBar = document.getElementById("admin-site-save-bar");
      if (siteSaveBar) siteSaveBar.style.display = target === "plans" ? "none" : "flex";
      if (target === "plans" && !plansLoadedOnce) {
        loadPlansAndPayments(showToast);
      }
    });
  });

  initPlansAndPaymentsHandlers(showToast);

  // Google Sign-In
  document.getElementById("admin-google-btn")?.addEventListener("click", async () => {
    const ctx = await ensureFirebase();
    if (!ctx) {
      showToast("Configure website/firebase-config.js before signing in.", "error");
      return;
    }
    try {
      const provider = new ctx.authMod.GoogleAuthProvider();
      await ctx.authMod.signInWithPopup(ctx.auth, provider);
    } catch (err) {
      showToast(err?.message || "Google sign-in failed.", "error");
    }
  });

  // Email/Password Sign-In
  document.getElementById("admin-email-form")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    const ctx = await ensureFirebase();
    if (!ctx) {
      showToast("Configure website/firebase-config.js before signing in.", "error");
      return;
    }
    const email = document.getElementById("admin-email-input").value.trim();
    const pass = document.getElementById("admin-password-input").value;
    try {
      await ctx.authMod.signInWithEmailAndPassword(ctx.auth, email, pass);
    } catch (err) {
      showToast(err?.message || "Email sign-in failed.", "error");
    }
  });

  document.getElementById("admin-signout-btn")?.addEventListener("click", async () => {
    if (fb) await fb.authMod.signOut(fb.auth);
    showToast("Signed out of Admin Dashboard.", "info");
  });

  // Upload helper for logo / screenshot / APK
  async function uploadAssetToStorage(file, folder, onProgress) {
    const ctx = await ensureFirebase();
    if (!ctx || !ctx.auth.currentUser) throw new Error("Administrator sign-in required.");
    const safeName = file.name.replace(/[^a-zA-Z0-9._-]/g, "_");
    const path = `${folder}/${Date.now()}_${safeName}`;
    const storageRef = ctx.storageMod.ref(ctx.storage, path);
    const task = ctx.storageMod.uploadBytesResumable(storageRef, file, {
      contentType: file.type || "application/octet-stream"
    });
    return await new Promise((resolve, reject) => {
      task.on(
        "state_changed",
        (snap) => {
          const pct = Math.round((snap.bytesTransferred / Math.max(snap.totalBytes, 1)) * 100);
          if (onProgress) onProgress(pct);
        },
        reject,
        async () => {
          try {
            resolve(await ctx.storageMod.getDownloadURL(task.snapshot.ref));
          } catch (e) {
            reject(e);
          }
        }
      );
    });
  }

  const ALLOWED_IMAGE_MIME_BY_EXT = {
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".webp": "image/webp"
  };

  function validateRasterImageFile(file, maxBytes, label) {
    if (!file) return `${label} file is required.`;
    const lowerName = String(file.name || "").trim().toLowerCase();
    if (/\.svgz?(\.|$)/.test(lowerName)) {
      return `SVG files are not allowed for ${label}. Use PNG, JPEG, or WebP.`;
    }
    const match = lowerName.match(/\.(png|jpe?g|webp)$/);
    if (!match) {
      return `${label} must be a PNG, JPEG, or WebP image file.`;
    }
    const expectedMime = ALLOWED_IMAGE_MIME_BY_EXT[match[0]];
    const actualMime = String(file.type || "").trim().toLowerCase();
    if (actualMime !== expectedMime) {
      return `${label} MIME type (${actualMime || "unknown"}) does not match extension ${match[0]}.`;
    }
    if (file.size <= 0 || file.size > maxBytes) {
      return `${label} file must be between 1 byte and ${Math.round(maxBytes / (1024 * 1024))} MB.`;
    }
    return null;
  }

  // Logo upload input
  document.getElementById("adm-logo-file")?.addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const validationError = validateRasterImageFile(file, 5 * 1024 * 1024, "Logo");
    if (validationError) {
      e.target.value = "";
      showToast(validationError, "error");
      return;
    }
    try {
      showToast("Uploading logo to Firebase Storage...", "info");
      const url = await uploadAssetToStorage(file, "website_branding");
      document.getElementById("adm-logoUrl").value = url;
      showToast("Logo uploaded! Click Save & Publish Changes to go live.", "success");
    } catch (err) {
      showToast(err?.message || "Logo upload failed.", "error");
    }
  });

  // APK file upload input
  document.getElementById("adm-apk-file")?.addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.name.toLowerCase().endsWith(".apk")) {
      showToast("Please select a valid .apk Android installer file.", "error");
      return;
    }
    const wrap = document.getElementById("adm-apk-progress-wrap");
    const bar = document.getElementById("adm-apk-progress-bar");
    const pct = document.getElementById("adm-apk-progress-pct");
    const lbl = document.getElementById("adm-apk-progress-label");
    wrap?.classList.add("visible");

    try {
      const url = await uploadAssetToStorage(file, "website_releases", (p) => {
        if (bar) bar.style.width = `${p}%`;
        if (pct) pct.textContent = `${p}%`;
        if (lbl) lbl.textContent = `Uploading ${file.name}...`;
      });
      document.getElementById("adm-apkDownloadUrl").value = url;
      document.getElementById("adm-fileSize").value = `${(file.size / 1048576).toFixed(1)} MB`;
      if (lbl) lbl.textContent = "Upload complete — click Save & Publish Changes.";
      showToast("APK uploaded to Firebase Storage! Save to publish.", "success");
    } catch (err) {
      if (lbl) lbl.textContent = "Upload failed.";
      showToast(err?.message || "APK upload failed.", "error");
    }
  });

  // Add Screenshot button
  document.getElementById("adm-add-shot-btn")?.addEventListener("click", async () => {
    const title = document.getElementById("adm-shot-title").value.trim();
    const caption = document.getElementById("adm-shot-caption").value.trim();
    let imageUrl = sanitizeUrl(document.getElementById("adm-shot-url").value, { allowRelative: false });
    const file = document.getElementById("adm-shot-file").files?.[0];

    if (!title) {
      showToast("Enter a screenshot title.", "error");
      return;
    }

    try {
      if (file) {
        const validationError = validateRasterImageFile(file, 10 * 1024 * 1024, "Screenshot");
        if (validationError) {
          showToast(validationError, "error");
          return;
        }
        showToast("Uploading screenshot...", "info");
        imageUrl = await uploadAssetToStorage(file, "website_screenshots");
      }
      if (!imageUrl) {
        showToast("Provide an HTTPS image URL or upload an image file.", "error");
        return;
      }
      draftShots.push({ id: `shot-${Date.now()}`, title, caption, imageUrl });
      document.getElementById("adm-shot-title").value = "";
      document.getElementById("adm-shot-caption").value = "";
      document.getElementById("adm-shot-url").value = "";
      document.getElementById("adm-shot-file").value = "";
      renderAdminShots();
      showToast("Screenshot added to draft. Save & Publish to go live.", "success");
    } catch (err) {
      showToast(err?.message || "Failed to add screenshot.", "error");
    }
  });

  // Add FAQ button
  document.getElementById("adm-add-faq-btn")?.addEventListener("click", () => {
    const q = document.getElementById("adm-faq-q").value.trim();
    const a = document.getElementById("adm-faq-a").value.trim();
    if (!q || !a) {
      showToast("Enter both a question and an answer.", "error");
      return;
    }
    draftFaqs.push({ id: `faq-${Date.now()}`, question: q, answer: a });
    document.getElementById("adm-faq-q").value = "";
    document.getElementById("adm-faq-a").value = "";
    renderAdminFaqs();
    showToast("FAQ added to draft. Save & Publish to go live.", "success");
  });

  // Save & Publish Changes to Firestore
  document.getElementById("admin-save-btn")?.addEventListener("click", async () => {
    const ctx = await ensureFirebase();
    if (!ctx || !ctx.auth.currentUser) {
      showToast("Sign in as verified administrator first.", "error");
      return;
    }

    const rawApkUrl = document.getElementById("adm-apkDownloadUrl").value.trim();
    const safeApkUrl = rawApkUrl ? sanitizeUrl(rawApkUrl, { allowRelative: false, requireHttpsForDownload: true }) : "";
    if (rawApkUrl && !safeApkUrl) {
      showToast("APK download URL must start with https://", "error");
      return;
    }

    const rawLogo = document.getElementById("adm-logoUrl").value.trim();
    const safeLogo = rawLogo ? sanitizeUrl(rawLogo, { allowRelative: true }) : "assets/logo-192.png";
    const safeEmail = sanitizeEmail(document.getElementById("adm-supportEmail").value);
    if (!safeEmail) {
      showToast("Please enter a valid support email address.", "error");
      return;
    }

    const existing = getSiteData();
    const versionName = document.getElementById("adm-versionName").value.trim() || existing.versionName;
    const versionCodeRaw = Number(document.getElementById("adm-versionCode").value);
    const versionCode = Number.isInteger(versionCodeRaw) && versionCodeRaw >= 1 && versionCodeRaw <= 1000000
      ? versionCodeRaw
      : Number(existing.versionCode) || 1;
    const minSupportedEl = document.getElementById("adm-minSupportedVersionCode");
    const minSupportedRaw = Number(minSupportedEl?.value ?? existing.minimumSupportedVersionCode ?? 1);
    if (!Number.isInteger(minSupportedRaw) || minSupportedRaw < 1 || minSupportedRaw > versionCode) {
      showToast("Minimum supported version code must be a whole number between 1 and Version Code.", "error");
      return;
    }
    const forceUpdate = Boolean(document.getElementById("adm-forceUpdate")?.checked);
    const published = Boolean(document.getElementById("adm-published")?.checked);
    if (published && !safeApkUrl) {
      showToast("Provide a valid HTTPS APK download URL before publishing an update.", "error");
      return;
    }
    const fileSize = document.getElementById("adm-fileSize").value.trim() || existing.fileSize;
    const releaseDate = document.getElementById("adm-releaseDate").value.trim() || existing.releaseDate;
    const whatsNew = document.getElementById("adm-whatsNew").value
      .split("\n")
      .map((s) => s.trim())
      .filter(Boolean);

    const payload = {
      ...existing,
      appName: document.getElementById("adm-appName").value.trim() || existing.appName,
      category: document.getElementById("adm-category").value.trim() || existing.category,
      tagline: document.getElementById("adm-tagline").value.trim() || existing.tagline,
      shortDescription: document.getElementById("adm-shortDescription").value.trim() || existing.shortDescription,
      logoUrl: safeLogo,
      supportEmail: safeEmail,
      websiteBrand: document.getElementById("adm-websiteBrand").value.trim() || existing.websiteBrand,
      copyrightHolder: document.getElementById("adm-copyrightHolder").value.trim() || existing.copyrightHolder,
      apkDownloadUrl: safeApkUrl,
      versionName,
      versionCode,
      minimumSupportedVersionCode: minSupportedRaw,
      forceUpdate,
      published,
      fileSize,
      releaseDate,
      minAndroid: document.getElementById("adm-minAndroid").value.trim() || existing.minAndroid,
      sha256Checksum: document.getElementById("adm-sha256").value.trim(),
      whatsNew: whatsNew.length ? whatsNew : existing.whatsNew,
      screenshots: draftShots,
      faqs: draftFaqs,
      legal: {
        privacyPolicy: document.getElementById("adm-privacy").value.trim(),
        termsConditions: document.getElementById("adm-terms").value.trim(),
        refundPolicy: document.getElementById("adm-refund").value.trim()
      },
      updatedAt: ctx.fsMod.serverTimestamp(),
      updatedBy: ctx.auth.currentUser.uid
    };

    try {
      await ctx.fsMod.setDoc(
        ctx.fsMod.doc(ctx.db, SITE_CONFIG_COLLECTION, SITE_CONFIG_DOC_ID),
        payload,
        { merge: true }
      );
      onDataUpdated(payload);
      showToast("Published live to Firestore! All visitors now see your updates.", "success");
    } catch (err) {
      showToast(err?.message || "Save rejected by server rules. Verify admin permissions.", "error");
    }
  });
}

function populateForm(data) {
  document.getElementById("adm-appName").value = data.appName || "";
  document.getElementById("adm-category").value = data.category || "";
  document.getElementById("adm-tagline").value = data.tagline || "";
  document.getElementById("adm-shortDescription").value = data.shortDescription || "";
  document.getElementById("adm-logoUrl").value = data.logoUrl || "";
  document.getElementById("adm-supportEmail").value = data.supportEmail || "";
  document.getElementById("adm-websiteBrand").value = data.websiteBrand || "";
  document.getElementById("adm-copyrightHolder").value = data.copyrightHolder || "";

  document.getElementById("adm-apkDownloadUrl").value = data.apkDownloadUrl || "";
  document.getElementById("adm-versionName").value = data.versionName || "";
  document.getElementById("adm-versionCode").value = data.versionCode || 1;
  document.getElementById("adm-fileSize").value = data.fileSize || "";
  document.getElementById("adm-releaseDate").value = data.releaseDate || "";
  document.getElementById("adm-minAndroid").value = data.minAndroid || "";
  document.getElementById("adm-sha256").value = data.sha256Checksum || "";
  const minSupEl = document.getElementById("adm-minSupportedVersionCode");
  if (minSupEl) minSupEl.value = data.minimumSupportedVersionCode || 1;
  const forceEl = document.getElementById("adm-forceUpdate");
  if (forceEl) forceEl.checked = Boolean(data.forceUpdate);
  const pubEl = document.getElementById("adm-published");
  if (pubEl) pubEl.checked = Boolean(data.published);
  document.getElementById("adm-whatsNew").value = (data.whatsNew || []).join("\n");

  document.getElementById("adm-privacy").value = data.legal?.privacyPolicy || "";
  document.getElementById("adm-terms").value = data.legal?.termsConditions || "";
  document.getElementById("adm-refund").value = data.legal?.refundPolicy || "";

  draftShots = structuredClone(data.screenshots || []);
  draftFaqs = structuredClone(data.faqs || []);
  renderAdminShots();
  renderAdminFaqs();
}

function renderAdminShots() {
  const list = document.getElementById("adm-shots-list");
  if (!list) return;
  list.replaceChildren();
  draftShots.forEach((shot, i) => {
    list.appendChild(
      createAdminCard(shot.title || `Screenshot ${i + 1}`, shot.caption || shot.imageUrl, () => {
        draftShots.splice(i, 1);
        renderAdminShots();
      })
    );
  });
}

function renderAdminFaqs() {
  const list = document.getElementById("adm-faqs-list");
  if (!list) return;
  list.replaceChildren();
  draftFaqs.forEach((faq, i) => {
    list.appendChild(
      createAdminCard(faq.question, faq.answer, () => {
        draftFaqs.splice(i, 1);
        renderAdminFaqs();
      })
    );
  });
}

/* ==================== Plans & FamGateway Payments Admin ==================== */

function setPlansError(message) {
  const box = document.getElementById("adm-plans-error");
  if (!box) return;
  if (!message) {
    box.style.display = "none";
    box.textContent = "";
    return;
  }
  box.style.display = "block";
  box.textContent = message;
}

async function callCloudFunction(name, payload = {}) {
  const ctx = await ensureFirebase();
  if (!ctx || !ctx.auth.currentUser) {
    throw new Error("Sign in as verified administrator first.");
  }
  const token = await ctx.auth.currentUser.getIdToken();
  const res = await fetch(`${FUNCTIONS_BASE_URL}/${name}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`
    },
    body: JSON.stringify(payload)
  });
  let data = null;
  try {
    data = await res.json();
  } catch {
    data = null;
  }
  if (!res.ok || data?.ok === false) {
    throw new Error(data?.error || `Request failed (${res.status})`);
  }
  return data;
}

function toMillis(ts) {
  if (!ts) return 0;
  if (typeof ts === "number") return ts;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts.seconds === "number") return ts.seconds * 1000;
  return 0;
}

function formatDateTime(ts) {
  const ms = toMillis(ts);
  if (!ms) return "—";
  try {
    return new Date(ms).toLocaleString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit"
    });
  } catch {
    return "—";
  }
}

function makeBadge(text, variant = "") {
  const span = document.createElement("span");
  span.className = variant ? `admin-badge ${variant}` : "admin-badge";
  span.textContent = text;
  return span;
}

function makeEmptyNotice(text) {
  const p = document.createElement("p");
  p.style.color = "var(--text-soft)";
  p.style.fontSize = "0.86rem";
  p.style.margin = "8px 0";
  p.textContent = text;
  return p;
}

async function loadPlansAndPayments(showToast) {
  const ctx = await ensureFirebase();
  if (!ctx || !ctx.auth.currentUser) return;
  setPlansError("");
  try {
    const [plansSnap, subsSnap, ordersSnap, txnsSnap] = await Promise.all([
      ctx.fsMod.getDocs(ctx.fsMod.collection(ctx.db, "subscription_plans")),
      ctx.fsMod.getDocs(ctx.fsMod.collection(ctx.db, "subscriptions")),
      ctx.fsMod.getDocs(ctx.fsMod.collection(ctx.db, "payment_orders")),
      ctx.fsMod.getDocs(ctx.fsMod.collection(ctx.db, "payment_transactions"))
    ]);

    cachedPlans = plansSnap.docs
      .map((d) => ({ planId: d.id, ...d.data() }))
      .sort((a, b) => (Number(a.sortOrder) || 0) - (Number(b.sortOrder) || 0));

    cachedSubs = subsSnap.docs
      .map((d) => ({ userId: d.id, ...d.data() }))
      .sort((a, b) => toMillis(b.updatedAt) - toMillis(a.updatedAt));

    cachedOrders = ordersSnap.docs
      .map((d) => ({ orderId: d.id, ...d.data() }))
      .sort((a, b) => toMillis(b.createdAt) - toMillis(a.createdAt));

    cachedTxns = txnsSnap.docs
      .map((d) => ({ transactionId: d.id, ...d.data() }))
      .sort((a, b) => toMillis(b.createdAt) - toMillis(a.createdAt));

    plansLoadedOnce = true;
    renderPayKpis();
    renderAdminPlansList(showToast);
    renderPaySubpanels(showToast);
  } catch (err) {
    setPlansError(err?.message || "Could not load plans/payments from Firestore.");
    showToast("Failed to load payment records.", "error");
  }
}

function renderPayKpis() {
  const activePlans = cachedPlans.filter((p) => p.active === true).length;
  const nowMs = Date.now();
  const activeSubs = cachedSubs.filter((s) => s.active === true && toMillis(s.expiresAt) > nowMs).length;
  const paidRevenue = cachedTxns
    .filter((t) => String(t.status || "").toUpperCase() === "PAID" && String(t.refundStatus || "NONE") !== "REFUNDED")
    .reduce((sum, t) => sum + (Number(t.paidAmountInr) || Number(t.payableAmountInr) || Number(t.amountInr) || 0), 0);
  const paidOrders = cachedOrders.filter((o) => String(o.status || "").toUpperCase() === "PAID").length;
  const pendingOrders = cachedOrders.filter((o) => String(o.status || "").toUpperCase() === "PENDING").length;

  const setText = (id, val) => {
    const el = document.getElementById(id);
    if (el) el.textContent = val;
  };
  setText("kpi-active-plans", `${activePlans} / ${cachedPlans.length}`);
  setText("kpi-active-subs", String(activeSubs));
  setText("kpi-revenue", `₹${Math.round(paidRevenue).toLocaleString("en-IN")}`);
  setText("kpi-orders", `${paidOrders} / ${pendingOrders}`);
}

function fillPlanForm(plan) {
  document.getElementById("adm-plan-id").value = plan?.planId || "";
  document.getElementById("adm-plan-name").value = plan?.name || "";
  document.getElementById("adm-plan-tier").value = plan?.tier || "PREMIUM_MONTHLY";
  document.getElementById("adm-plan-price").value = plan?.priceInr ?? "";
  document.getElementById("adm-plan-days").value = plan?.durationDays ?? "";
  document.getElementById("adm-plan-limit").value = plan?.fairUseDailyAiLimit ?? 250;
  document.getElementById("adm-plan-badge").value = plan?.badge || "";
  document.getElementById("adm-plan-sort").value = plan?.sortOrder ?? 1;
  document.getElementById("adm-plan-desc").value = plan?.description || "";
  document.getElementById("adm-plan-benefits").value = Array.isArray(plan?.benefits) ? plan.benefits.join("\n") : "";
  document.getElementById("adm-plan-active").checked = plan ? plan.active !== false : true;
}

function renderAdminPlansList(showToast) {
  const host = document.getElementById("adm-plans-list");
  if (!host) return;
  host.replaceChildren();
  if (!cachedPlans.length) {
    host.appendChild(makeEmptyNotice("No subscription plans found yet. Click 'Seed Default Plans' to create One-Day Trial (₹1), Weekly (₹49), Monthly (₹99), and Yearly (₹799)."));
    return;
  }

  const REGULAR_TIERS = new Set(["PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY"]);
  const activeRegularCount = cachedPlans.filter((p) => p.active === true && REGULAR_TIERS.has(String(p.tier || "").toUpperCase())).length;

  cachedPlans.forEach((plan) => {
    const card = document.createElement("div");
    card.className = "admin-list-card";

    const top = document.createElement("div");
    top.className = "admin-row";

    const info = document.createElement("div");
    const titleRow = document.createElement("div");
    titleRow.style.display = "flex";
    titleRow.style.alignItems = "center";
    titleRow.style.gap = "8px";
    titleRow.style.flexWrap = "wrap";

    const strong = document.createElement("strong");
    strong.textContent = `${plan.name || plan.planId} — ₹${plan.priceInr}`;
    titleRow.appendChild(strong);
    titleRow.appendChild(makeBadge(plan.active ? "ACTIVE" : "INACTIVE", plan.active ? "ok" : "warn"));
    if (plan.badge) titleRow.appendChild(makeBadge(plan.badge));

    const meta = document.createElement("div");
    meta.style.fontSize = "0.8rem";
    meta.style.color = "var(--text-muted)";
    const isTrial = String(plan.tier || "").toUpperCase() === "TRIAL_1DAY";
    meta.textContent = `ID: ${plan.planId} • Tier: ${plan.tier}${isTrial ? " (one-time, new accounts only)" : ""} • ${plan.durationDays} days • Limit: ${plan.fairUseDailyAiLimit || 200}/day`;
    info.append(titleRow, meta);

    const actions = document.createElement("div");
    actions.style.display = "flex";
    actions.style.gap = "6px";
    actions.style.flexWrap = "wrap";

    const editBtn = document.createElement("button");
    editBtn.type = "button";
    editBtn.className = "btn btn-ghost btn-sm";
    editBtn.textContent = "Edit";
    editBtn.addEventListener("click", () => {
      fillPlanForm(plan);
      document.getElementById("adm-plan-id")?.scrollIntoView({ behavior: "smooth", block: "center" });
    });

    const isRegularPlan = REGULAR_TIERS.has(String(plan.tier || "").toUpperCase());
    const isLastActiveRegular = isRegularPlan && plan.active === true && activeRegularCount <= 1;

    const toggleBtn = document.createElement("button");
    toggleBtn.type = "button";
    toggleBtn.className = "btn btn-secondary btn-sm";
    toggleBtn.textContent = plan.active ? "Deactivate" : "Activate";
    toggleBtn.addEventListener("click", async () => {
      const nextActive = !plan.active;
      if (!nextActive && isLastActiveRegular) {
        const msg = "At least one regular Premium plan (Weekly, Monthly, or Yearly) must remain active.";
        setPlansError(msg);
        showToast(msg, "error");
        return;
      }
      setPlansError("");
      try {
        await callCloudFunction("adminManagePlan", {
          action: "toggle",
          planId: plan.planId,
          active: nextActive
        });
        showToast(`${plan.name} ${nextActive ? "activated" : "deactivated"}.`, "success");
        await loadPlansAndPayments(showToast);
      } catch (err) {
        setPlansError(err.message);
        showToast(err.message, "error");
      }
    });

    const delBtn = document.createElement("button");
    delBtn.type = "button";
    delBtn.className = "btn btn-danger btn-sm";
    delBtn.textContent = "Delete";
    delBtn.addEventListener("click", async () => {
      if (isLastActiveRegular) {
        const msg = "Cannot delete the last active regular Premium plan (Weekly, Monthly, or Yearly).";
        setPlansError(msg);
        showToast(msg, "error");
        return;
      }
      if (!window.confirm(`Delete plan "${plan.name}"? Existing subscribers will keep their active expiry.`)) {
        return;
      }
      setPlansError("");
      try {
        await callCloudFunction("adminManagePlan", {
          action: "delete",
          planId: plan.planId
        });
        showToast(`Deleted plan ${plan.planId}.`, "success");
        await loadPlansAndPayments(showToast);
      } catch (err) {
        setPlansError(err.message);
        showToast(err.message, "error");
      }
    });

    actions.append(editBtn, toggleBtn, delBtn);
    top.append(info, actions);
    card.appendChild(top);

    if (Array.isArray(plan.benefits) && plan.benefits.length) {
      const bText = document.createElement("div");
      bText.style.fontSize = "0.78rem";
      bText.style.color = "var(--text-soft)";
      bText.textContent = plan.benefits.join(" • ");
      card.appendChild(bText);
    }

    host.appendChild(card);
  });
}

function matchesSearch(fields, q) {
  if (!q) return true;
  return fields.some((f) => String(f || "").toLowerCase().includes(q));
}

function renderPaySubpanels(showToast) {
  const q = (document.getElementById("adm-pay-search")?.value || "").trim().toLowerCase();
  const filter = document.getElementById("adm-pay-filter")?.value || "ALL";

  // Transactions
  const txHost = document.getElementById("adm-pay-view-txns");
  if (txHost) {
    txHost.replaceChildren();
    const list = cachedTxns.filter((t) => {
      const st = String(t.status || "").toUpperCase();
      const rf = String(t.refundStatus || "NONE").toUpperCase();
      const filterOk =
        filter === "ALL" ||
        (filter === "PAID" && st === "PAID" && rf !== "REFUNDED") ||
        (filter === "PENDING_FAILED" && st !== "PAID") ||
        (filter === "REFUND" && (rf === "REFUND_REQUESTED" || rf === "REFUNDED"));
      return filterOk && matchesSearch([t.orderId, t.uid, t.utr, t.senderName, t.planName], q);
    });
    if (!list.length) {
      txHost.appendChild(makeEmptyNotice("No verified transactions match this filter."));
    } else {
      list.slice(0, 60).forEach((t) => {
        const card = document.createElement("div");
        card.className = "admin-list-card";
        const top = document.createElement("div");
        top.className = "admin-row";
        const left = document.createElement("div");
        const title = document.createElement("strong");
        const paidDisplay = Number(t.paidAmountInr) || Number(t.payableAmountInr) || Number(t.amountInr) || 0;
        const planDisplay = Number(t.amountInr) || paidDisplay;
        title.textContent = paidDisplay !== planDisplay
          ? `${t.planName || t.planId} — ₹${paidDisplay.toFixed(2)} paid (plan ₹${planDisplay})`
          : `${t.planName || t.planId} — ₹${paidDisplay}`;
        const sub = document.createElement("div");
        sub.style.fontSize = "0.78rem";
        sub.style.color = "var(--text-muted)";
        sub.textContent = `Order: ${t.orderId} • UID: ${t.uid} • UTR: ${t.utr || "—"} • ${formatDateTime(t.createdAt)}`;
        left.append(title, sub);

        const right = document.createElement("div");
        right.style.display = "flex";
        right.style.gap = "6px";
        right.style.flexWrap = "wrap";
        right.style.alignItems = "center";
        const rf = String(t.refundStatus || "NONE").toUpperCase();
        right.appendChild(makeBadge(t.status || "PAID", "ok"));
        if (rf !== "NONE") {
          right.appendChild(makeBadge(rf, rf === "REFUNDED" ? "danger" : "warn"));
        }

        const sel = document.createElement("select");
        sel.className = "admin-inline-input";
        sel.setAttribute("aria-label", `Refund status for ${t.orderId}`);
        ["NONE", "REFUND_REQUESTED", "REFUNDED", "REJECTED"].forEach((optVal) => {
          const opt = document.createElement("option");
          opt.value = optVal;
          opt.textContent = optVal;
          if (optVal === rf) opt.selected = true;
          sel.appendChild(opt);
        });

        const updBtn = document.createElement("button");
        updBtn.type = "button";
        updBtn.className = "btn btn-ghost btn-sm";
        updBtn.textContent = "Save Refund";
        updBtn.addEventListener("click", async () => {
          const note = window.prompt("Optional refund note (e.g. manual UPI ref ID):", t.refundNote || "") ?? "";
          try {
            await callCloudFunction("adminMarkRefund", {
              transactionId: t.transactionId,
              refundStatus: sel.value,
              refundNote: note
            });
            showToast(`Refund status updated to ${sel.value}.`, "success");
            await loadPlansAndPayments(showToast);
          } catch (err) {
            showToast(err.message, "error");
          }
        });

        right.append(sel, updBtn);
        top.append(left, right);
        card.appendChild(top);
        if (t.refundNote) {
          const noteEl = document.createElement("div");
          noteEl.style.fontSize = "0.76rem";
          noteEl.style.color = "var(--text-soft)";
          noteEl.textContent = `Note: ${t.refundNote}`;
          card.appendChild(noteEl);
        }
        txHost.appendChild(card);
      });
    }
  }

  // Orders
  const ordHost = document.getElementById("adm-pay-view-orders");
  if (ordHost) {
    ordHost.replaceChildren();
    const list = cachedOrders.filter((o) => {
      const st = String(o.status || "PENDING").toUpperCase();
      const filterOk =
        filter === "ALL" ||
        (filter === "PAID" && st === "PAID") ||
        (filter === "PENDING_FAILED" && st !== "PAID") ||
        filter === "REFUND";
      return filterOk && matchesSearch([o.orderId, o.uid, o.utr, o.planName], q);
    });
    if (!list.length) {
      ordHost.appendChild(makeEmptyNotice("No payment orders match this filter."));
    } else {
      list.slice(0, 60).forEach((o) => {
        const card = document.createElement("div");
        card.className = "admin-list-card";
        const top = document.createElement("div");
        top.className = "admin-row";
        const left = document.createElement("div");
        const title = document.createElement("strong");
        const ordPayable = Number(o.payableAmountInr) || Number(o.amountInr) || 0;
        const ordPaid = Number(o.paidAmountInr) || 0;
        const ordAmountLabel = ordPaid > 0 ? `₹${ordPaid.toFixed(2)} paid` : `₹${ordPayable}`;
        title.textContent = `${o.orderId} — ${ordAmountLabel} (${o.planName || o.planId})`;
        const sub = document.createElement("div");
        sub.style.fontSize = "0.78rem";
        sub.style.color = "var(--text-muted)";
        sub.textContent = `UID: ${o.uid} • Source: ${o.verifiedSource || "—"} • ${formatDateTime(o.createdAt)}`;
        left.append(title, sub);

        const right = document.createElement("div");
        right.style.display = "flex";
        right.style.gap = "8px";
        right.style.alignItems = "center";
        const st = String(o.status || "PENDING").toUpperCase();
        right.appendChild(makeBadge(st, st === "PAID" ? "ok" : st === "PENDING" ? "warn" : "danger"));

        if (st !== "PAID") {
          const checkBtn = document.createElement("button");
          checkBtn.type = "button";
          checkBtn.className = "btn btn-secondary btn-sm";
          checkBtn.textContent = "Verify Now";
          checkBtn.addEventListener("click", async () => {
            try {
              const res = await callCloudFunction("verifyFamOrder", { orderId: o.orderId });
              showToast(`Order ${o.orderId}: ${res.status}`, res.status === "PAID" ? "success" : "info");
              await loadPlansAndPayments(showToast);
            } catch (err) {
              showToast(err.message, "error");
            }
          });
          right.appendChild(checkBtn);
        }
        top.append(left, right);
        card.appendChild(top);
        ordHost.appendChild(card);
      });
    }
  }

  // Subscriptions
  const subHost = document.getElementById("adm-pay-view-subs");
  if (subHost) {
    subHost.replaceChildren();
    const nowMs = Date.now();
    const list = cachedSubs.filter((s) => matchesSearch([s.userId, s.planName, s.tier, s.lastOrderId, s.lastUtr], q));
    if (!list.length) {
      subHost.appendChild(makeEmptyNotice("No subscription records match this search."));
    } else {
      list.slice(0, 60).forEach((s) => {
        const card = document.createElement("div");
        card.className = "admin-list-card";
        const top = document.createElement("div");
        top.className = "admin-row";
        const left = document.createElement("div");
        const title = document.createElement("strong");
        title.textContent = `${s.planName || s.tier} — ${s.userId}`;
        const sub = document.createElement("div");
        sub.style.fontSize = "0.78rem";
        sub.style.color = "var(--text-muted)";
        sub.textContent = `Expires: ${formatDateTime(s.expiresAt)} • Last Order: ${s.lastOrderId || "—"}`;
        left.append(title, sub);

        const isActive = s.active === true && toMillis(s.expiresAt) > nowMs;
        top.append(left, makeBadge(isActive ? "ACTIVE" : (s.status || "EXPIRED"), isActive ? "ok" : "warn"));
        card.appendChild(top);
        subHost.appendChild(card);
      });
    }
  }
}

function initPlansAndPaymentsHandlers(showToast) {
  document.getElementById("adm-refresh-pay-btn")?.addEventListener("click", () => {
    loadPlansAndPayments(showToast);
  });

  document.getElementById("adm-seed-plans-btn")?.addEventListener("click", async () => {
    setPlansError("");
    try {
      const res = await callCloudFunction("adminManagePlan", { action: "seed" });
      showToast(`Seeded ${res.seededCount ?? 0} default plan(s).`, "success");
      await loadPlansAndPayments(showToast);
    } catch (err) {
      setPlansError(err.message);
      showToast(err.message, "error");
    }
  });

  document.getElementById("adm-plan-reset-btn")?.addEventListener("click", () => {
    setPlansError("");
    fillPlanForm(null);
  });

  document.getElementById("adm-plan-form")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    setPlansError("");
    const plan = {
      planId: document.getElementById("adm-plan-id").value.trim().toLowerCase(),
      name: document.getElementById("adm-plan-name").value.trim(),
      tier: document.getElementById("adm-plan-tier").value,
      priceInr: Number(document.getElementById("adm-plan-price").value),
      durationDays: Number(document.getElementById("adm-plan-days").value),
      fairUseDailyAiLimit: Number(document.getElementById("adm-plan-limit").value) || 200,
      badge: document.getElementById("adm-plan-badge").value.trim(),
      sortOrder: Number(document.getElementById("adm-plan-sort").value) || 1,
      description: document.getElementById("adm-plan-desc").value.trim(),
      benefits: document.getElementById("adm-plan-benefits").value
        .split("\n")
        .map((s) => s.trim())
        .filter(Boolean),
      active: document.getElementById("adm-plan-active").checked
    };
    try {
      await callCloudFunction("adminManagePlan", { action: "upsert", plan });
      showToast(`Saved plan "${plan.name}".`, "success");
      await loadPlansAndPayments(showToast);
    } catch (err) {
      setPlansError(err.message);
      showToast(err.message, "error");
    }
  });

  document.querySelectorAll("[data-pay-view]").forEach((btn) => {
    btn.addEventListener("click", () => {
      activePayView = btn.dataset.payView;
      document.querySelectorAll("[data-pay-view]").forEach((b) => b.classList.toggle("active", b === btn));
      document.querySelectorAll(".pay-subpanel").forEach((p) => {
        p.classList.toggle("active", p.id === `adm-pay-view-${activePayView}`);
      });
    });
  });

  document.getElementById("adm-pay-search")?.addEventListener("input", () => renderPaySubpanels(showToast));
  document.getElementById("adm-pay-filter")?.addEventListener("change", () => renderPaySubpanels(showToast));
}
