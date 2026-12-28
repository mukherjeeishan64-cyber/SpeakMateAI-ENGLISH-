import { DEFAULT_SITE_DATA } from "./default-data.js";
import { initAdminModule, loadLiveSiteConfig } from "./admin.js";
import {
  LANG_LABELS,
  detectInitialLanguage,
  getLocalePack,
  normalizeLang,
  saveLanguage,
  t
} from "./i18n.js";

/**
 * Safely validates external and relative URLs, blocking javascript:/data:/vbscript:.
 */
export function sanitizeUrl(raw, { allowRelative = true, requireHttpsForDownload = false } = {}) {
  const value = String(raw ?? "").trim();
  if (!value) return "";

  if (allowRelative && !requireHttpsForDownload && /^assets\/[a-zA-Z0-9._\-/]+$/.test(value)) {
    return value;
  }

  try {
    const parsed = new URL(value, window.location.origin);
    if (requireHttpsForDownload) {
      if (parsed.protocol !== "https:") return "";
      return parsed.href;
    }
    if (parsed.protocol === "https:" || parsed.protocol === "http:") {
      return parsed.href;
    }
    return "";
  } catch {
    return "";
  }
}

export function sanitizeEmail(raw) {
  const value = String(raw ?? "").trim();
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value) ? value : "";
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = String(text);
  return node;
}

const FEATURE_ICON_PATHS = {
  sparkles: "M12 3l2.2 5.4L20 10l-4.5 3.6L17 19l-5-3-5 3 1.5-5.4L4 10l5.8-1.6L12 3z",
  phone: "M22 16.9v3a2 2 0 0 1-2.2 2 19.8 19.8 0 0 1-8.6-3.1 19.5 19.5 0 0 1-6-6A19.8 19.8 0 0 1 2.1 4.2 2 2 0 0 1 4.1 2h3a2 2 0 0 1 2 1.7c.1 1 .4 1.9.7 2.8a2 2 0 0 1-.4 2.1L8.1 9.9a16 16 0 0 0 6 6l1.3-1.3a2 2 0 0 1 2.1-.4c.9.3 1.8.6 2.8.7a2 2 0 0 1 1.7 2z",
  globe: "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM2 12h20M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z",
  activity: "M22 12h-4l-3 9L9 3l-3 9H2",
  book: "M4 19.5A2.5 2.5 0 0 1 6.5 17H20M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z",
  layers: "M12 2 2 7l10 5 10-5-10-5zM2 17l10 5 10-5M2 12l10 5 10-5",
  bookmark: "M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z",
  headphones: "M3 18v-6a9 9 0 0 1 18 0v6M21 19a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3zM3 19a2 2 0 0 0 2 2h1a2 2 0 0 0 2-2v-3a2 2 0 0 0-2-2H3z"
};

function createFeatureSvg(iconKey) {
  const ns = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("fill", "none");
  svg.setAttribute("stroke", "currentColor");
  svg.setAttribute("stroke-width", "2");
  svg.setAttribute("stroke-linecap", "round");
  svg.setAttribute("stroke-linejoin", "round");
  svg.setAttribute("aria-hidden", "true");
  const path = document.createElementNS(ns, "path");
  path.setAttribute("d", FEATURE_ICON_PATHS[iconKey] || FEATURE_ICON_PATHS.sparkles);
  svg.appendChild(path);
  return svg;
}

let siteData = structuredClone(DEFAULT_SITE_DATA);
let activePolicyTab = "privacy";
let lightboxIndex = 0;
let activeLang = "en";

export function getCurrentSiteData() {
  return siteData;
}

export function getActiveLanguage() {
  return activeLang;
}

function applyStaticTranslations(lang) {
  const normalized = normalizeLang(lang);
  document.documentElement.lang = normalized;

  const metaDesc = document.querySelector('meta[name="description"]');
  if (metaDesc) {
    metaDesc.setAttribute("content", t(normalized, "metaDescription"));
  }

  document.querySelectorAll("[data-i18n]").forEach((node) => {
    const key = node.dataset.i18n;
    if (key) node.textContent = t(normalized, key);
  });

  document.querySelectorAll("[data-lang-btn]").forEach((btn) => {
    const code = btn.dataset.langBtn;
    const isActive = code === normalized;
    btn.classList.toggle("active", isActive);
    btn.setAttribute("aria-pressed", String(isActive));
    if (LANG_LABELS[code]?.aria) {
      btn.setAttribute("aria-label", LANG_LABELS[code].aria);
    }
  });

  document.getElementById("theme-toggle")?.setAttribute("title", t(normalized, "toggleThemeTitle"));
  document.getElementById("open-admin-btn")?.setAttribute("title", t(normalized, "openAdminTitle"));
  document.getElementById("menu-toggle")?.setAttribute("aria-label", t(normalized, "openMenuLabel"));
  document.getElementById("lightbox-close")?.setAttribute("aria-label", t(normalized, "lightboxCloseLabel"));
  document.getElementById("gallery-prev")?.setAttribute("aria-label", t(normalized, "galleryPrevLabel"));
  document.getElementById("gallery-next")?.setAttribute("aria-label", t(normalized, "galleryNextLabel"));
}

export function setSiteLanguage(lang) {
  activeLang = saveLanguage(lang);
  applyStaticTranslations(activeLang);
  renderSite(siteData);
}

export function showToast(message, type = "info") {
  const container = document.getElementById("toast-container");
  if (!container) return;
  const toast = el("div", `toast ${type}`);
  const badge = el("span", "", type === "success" ? "✅" : type === "error" ? "⚠️" : "ℹ️");
  const text = el("span", "", message);
  toast.append(badge, text);
  container.appendChild(toast);
  window.setTimeout(() => {
    toast.style.opacity = "0";
    toast.style.transform = "translateY(8px)";
    toast.style.transition = "opacity 0.22s ease, transform 0.22s ease";
    window.setTimeout(() => toast.remove(), 240);
  }, 4200);
}

function setText(id, value) {
  const node = document.getElementById(id);
  if (node && value !== undefined && value !== null) {
    node.textContent = String(value);
  }
}

function setLogo(id, url, appName) {
  const node = document.getElementById(id);
  if (!node) return;
  const safe = sanitizeUrl(url, { allowRelative: true }) || "assets/logo-192.png";
  node.src = safe;
  node.alt = `${appName} logo`;
}

export function renderSite(data) {
  siteData = {
    ...DEFAULT_SITE_DATA,
    ...data,
    legal: { ...DEFAULT_SITE_DATA.legal, ...(data?.legal || {}) },
    features: Array.isArray(data?.features) && data.features.length ? data.features : DEFAULT_SITE_DATA.features,
    screenshots: Array.isArray(data?.screenshots) ? data.screenshots : DEFAULT_SITE_DATA.screenshots,
    faqs: Array.isArray(data?.faqs) ? data.faqs : DEFAULT_SITE_DATA.faqs,
    whatsNew: Array.isArray(data?.whatsNew) ? data.whatsNew : DEFAULT_SITE_DATA.whatsNew,
    versionHistory: Array.isArray(data?.versionHistory) ? data.versionHistory : DEFAULT_SITE_DATA.versionHistory,
    aboutBenefits: Array.isArray(data?.aboutBenefits) ? data.aboutBenefits : DEFAULT_SITE_DATA.aboutBenefits
  };

  const d = siteData;
  const pack = getLocalePack(activeLang);
  const localizedOverride = d.i18n?.[activeLang] || {};
  const useLocalizedDefaults = activeLang !== "en";

  const displayTagline =
    localizedOverride.tagline || (useLocalizedDefaults ? pack.heroTagline : d.tagline);
  const displayDesc =
    localizedOverride.shortDescription || (useLocalizedDefaults ? pack.heroDesc : d.shortDescription);
  const displayCategory =
    localizedOverride.category || (useLocalizedDefaults ? pack.heroCategoryDefault : d.category);
  const displayWhatsNew =
    Array.isArray(localizedOverride.whatsNew) && localizedOverride.whatsNew.length
      ? localizedOverride.whatsNew
      : useLocalizedDefaults
        ? pack.whatsNew
        : d.whatsNew;
  const displayFeatures =
    Array.isArray(localizedOverride.features) && localizedOverride.features.length
      ? localizedOverride.features
      : useLocalizedDefaults
        ? pack.features
        : d.features;
  const displayFaqs =
    Array.isArray(localizedOverride.faqs) && localizedOverride.faqs.length
      ? localizedOverride.faqs
      : useLocalizedDefaults
        ? pack.faqs
        : d.faqs;
  const displayOverview =
    localizedOverride.aboutOverview || (useLocalizedDefaults ? pack.aboutOverview : d.aboutOverview);
  const displayMission =
    localizedOverride.aboutMission || (useLocalizedDefaults ? pack.aboutMission : d.aboutMission);
  const displayBenefits =
    Array.isArray(localizedOverride.aboutBenefits) && localizedOverride.aboutBenefits.length
      ? localizedOverride.aboutBenefits
      : useLocalizedDefaults
        ? pack.aboutBenefits
        : d.aboutBenefits;

  applyStaticTranslations(activeLang);
  document.title = t(activeLang, "metaTitle", {
    appName: d.appName,
    version: d.versionName
  });

  // Logos & Branding
  setLogo("nav-logo", d.logoUrl, d.appName);
  setLogo("hero-logo", d.logoUrl, d.appName);
  setLogo("dl-logo", d.logoUrl, d.appName);
  setLogo("footer-logo", d.logoUrl, d.appName);

  setText("nav-brand-name", d.appName);
  setText("hero-app-name", d.appName);
  setText("hero-tagline", displayTagline);
  setText("hero-description", displayDesc);
  setText("hero-version-pill", `v${d.versionName}`);
  setText("hero-category-pill", displayCategory);

  setText("meta-version", `v${d.versionName}`);
  setText("meta-size", d.fileSize);
  setText("meta-android", d.minAndroid.replace(" (Nougat, API 24)+", "+"));
  setText("meta-date", d.releaseDate);

  // Download Section
  setText("dl-app-name", d.appName);
  setText("dl-package", d.packageName);
  setText("dl-version", `v${d.versionName} (Build ${d.versionCode || 1})`);
  setText("dl-size", d.fileSize);
  setText("dl-date", d.releaseDate);
  setText("dl-android", d.minAndroid);
  setText("whats-new-version", `v${d.versionName}`);

  const checksumEl = document.getElementById("dl-checksum");
  if (checksumEl) {
    checksumEl.textContent = d.sha256Checksum?.trim()
      ? d.sha256Checksum.trim()
      : t(activeLang, "dlChecksumEmpty");
  }

  const validApkUrl = sanitizeUrl(d.apkDownloadUrl, { allowRelative: false, requireHttpsForDownload: true });
  const statusBanner = document.getElementById("dl-status-banner");
  const statusIcon = document.getElementById("dl-status-icon");
  const statusText = document.getElementById("dl-status-text");
  if (statusBanner && statusIcon && statusText) {
    statusBanner.classList.remove("ready", "error");
    if (validApkUrl) {
      statusBanner.classList.add("ready");
      statusIcon.textContent = "✅";
      statusText.textContent = t(activeLang, "dlStatusReady", {
        version: d.versionName,
        size: d.fileSize
      });
    } else {
      statusIcon.textContent = "ℹ️";
      statusText.textContent = t(activeLang, "dlStatusMissing");
    }
  }

  // What's New
  const wnList = document.getElementById("whats-new-list");
  if (wnList) {
    wnList.replaceChildren();
    displayWhatsNew.filter((x) => String(x).trim()).forEach((item) => {
      wnList.appendChild(el("li", "", item));
    });
  }

  // Version History
  const histList = document.getElementById("version-history-list");
  if (histList) {
    histList.replaceChildren();
    d.versionHistory.forEach((h) => {
      const card = el("div", "history-item");
      const head = el("div", "history-head");
      head.append(el("strong", "", `v${h.version}`), el("span", "", `${h.date} • ${h.size}`));
      const notes = el("p", "", h.notes);
      card.append(head, notes);
      histList.appendChild(card);
    });
  }

  // Features
  const featuresGrid = document.getElementById("features-grid");
  if (featuresGrid) {
    featuresGrid.replaceChildren();
    displayFeatures.forEach((f) => {
      const card = el("article", "feature-card glass");
      const iconWrap = el("div", "feature-icon");
      iconWrap.appendChild(createFeatureSvg(f.icon));
      card.append(iconWrap, el("h3", "", f.title), el("p", "", f.description));
      featuresGrid.appendChild(card);
    });
  }

  // Screenshots
  renderScreenshots(d.screenshots);

  // About
  setText("about-overview", displayOverview);
  setText("about-mission", displayMission);
  const benefitsList = document.getElementById("about-benefits");
  if (benefitsList) {
    benefitsList.replaceChildren();
    displayBenefits.forEach((b, idx) => {
      const li = el("li");
      li.append(el("span", "benefit-dot", String(idx + 1)), el("span", "", b));
      benefitsList.appendChild(li);
    });
  }

  // FAQs
  renderFaqs(displayFaqs);

  // Trust Panel
  renderPolicyTab(activePolicyTab);

  // Footer
  setText("footer-brand-name", d.appName);
  setText("footer-package", d.packageName);
  const safeEmail = sanitizeEmail(d.supportEmail) || "ishanmukherjee60@gmail.com";
  const emailLink = document.getElementById("footer-support-email");
  if (emailLink) {
    emailLink.textContent = safeEmail;
    emailLink.href = `mailto:${safeEmail}`;
  }
  const year = new Date().getFullYear();
  setText("footer-copyright", t(activeLang, "footerCopyright", {
    year,
    holder: d.copyrightHolder || d.appName
  }));
  setText("footer-official-label", t(activeLang, "footerOfficial", {
    brand: d.websiteBrand || d.appName
  }));
}

function renderScreenshots(shots) {
  const track = document.getElementById("gallery-track");
  const dots = document.getElementById("gallery-dots");
  if (!track || !dots) return;

  track.replaceChildren();
  dots.replaceChildren();

  if (!shots.length) {
    const empty = el("div", "glass", t(activeLang, "shotsEmpty"));
    empty.style.padding = "24px";
    empty.style.borderRadius = "18px";
    empty.style.color = "var(--text-muted)";
    track.appendChild(empty);
    return;
  }

  shots.forEach((shot, index) => {
    const safeImg = sanitizeUrl(shot.imageUrl, { allowRelative: true }) || "assets/hero-wave.jpg";
    const card = el("article", "shot-card glass");
    card.tabIndex = 0;
    card.setAttribute("role", "button");
    card.setAttribute("aria-label", `Preview ${shot.title}`);

    const media = el("div", "shot-media");
    const img = el("img");
    img.src = safeImg;
    img.alt = shot.title || t(activeLang, "shotScreenTag", { num: index + 1 });
    img.loading = "lazy";

    const overlay = el("div", "shot-overlay");
    overlay.append(el("span", "shot-tag", t(activeLang, "shotScreenTag", { num: index + 1 })));
    media.append(img, overlay);

    card.append(
      media,
      el("h4", "", shot.title || t(activeLang, "shotScreenTag", { num: index + 1 })),
      el("p", "", shot.caption || "")
    );

    const openPreview = () => openLightbox(index);
    card.addEventListener("click", openPreview);
    card.addEventListener("keydown", (e) => {
      if (e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        openPreview();
      }
    });
    track.appendChild(card);

    const dot = el("button", `gallery-dot${index === 0 ? " active" : ""}`);
    dot.type = "button";
    dot.setAttribute("aria-label", `Go to screenshot ${index + 1}`);
    dot.addEventListener("click", () => scrollGalleryTo(index));
    dots.appendChild(dot);
  });
}

function scrollGalleryTo(index) {
  const track = document.getElementById("gallery-track");
  if (!track) return;
  const cards = track.querySelectorAll(".shot-card");
  if (!cards.length) return;
  const clamped = ((index % cards.length) + cards.length) % cards.length;
  cards[clamped].scrollIntoView({ behavior: "smooth", inline: "center", block: "nearest" });
  updateGalleryDots(clamped);
}

function updateGalleryDots(activeIdx) {
  document.querySelectorAll(".gallery-dot").forEach((dot, idx) => {
    dot.classList.toggle("active", idx === activeIdx);
  });
}

function openLightbox(index) {
  const shots = siteData.screenshots;
  if (!shots.length) return;
  lightboxIndex = ((index % shots.length) + shots.length) % shots.length;
  const shot = shots[lightboxIndex];
  const modal = document.getElementById("lightbox-modal");
  const img = document.getElementById("lightbox-img");
  setText("lightbox-title", shot.title || `Screen ${lightboxIndex + 1}`);
  setText("lightbox-caption", shot.caption || "");
  if (img) {
    img.src = sanitizeUrl(shot.imageUrl, { allowRelative: true }) || "assets/hero-wave.jpg";
    img.alt = shot.title || "Screenshot preview";
  }
  modal?.classList.add("open");
}

function closeLightbox() {
  document.getElementById("lightbox-modal")?.classList.remove("open");
}

function renderFaqs(faqs) {
  const list = document.getElementById("faq-list");
  if (!list) return;
  list.replaceChildren();

  faqs.forEach((faq, idx) => {
    const item = el("div", `faq-item glass${idx === 0 ? " open" : ""}`);
    const trigger = el("button", "faq-trigger");
    trigger.type = "button";
    trigger.setAttribute("aria-expanded", idx === 0 ? "true" : "false");
    trigger.append(el("span", "", faq.question), el("span", "faq-icon", "+"));

    const panel = el("div", "faq-panel");
    const inner = el("div", "faq-panel-inner");
    inner.appendChild(el("p", "", faq.answer));
    panel.appendChild(inner);

    trigger.addEventListener("click", () => {
      const willOpen = !item.classList.contains("open");
      list.querySelectorAll(".faq-item").forEach((other) => {
        other.classList.remove("open");
        other.querySelector(".faq-trigger")?.setAttribute("aria-expanded", "false");
      });
      if (willOpen) {
        item.classList.add("open");
        trigger.setAttribute("aria-expanded", "true");
      }
    });

    item.append(trigger, panel);
    list.appendChild(item);
  });
}

function renderPolicyTab(tabKey) {
  activePolicyTab = tabKey;
  document.querySelectorAll("[data-policy-tab]").forEach((btn) => {
    const isActive = btn.dataset.policyTab === tabKey;
    btn.classList.toggle("active", isActive);
    btn.setAttribute("aria-selected", String(isActive));
  });

  const panel = document.getElementById("trust-panel");
  if (!panel) return;
  panel.replaceChildren();

  const safeEmail = sanitizeEmail(siteData.supportEmail) || "ishanmukherjee60@gmail.com";
  const pack = getLocalePack(activeLang);
  const localizedLegal = (activeLang !== "en" && pack.legal) ? pack.legal : null;

  if (tabKey === "privacy") {
    panel.append(
      el("h3", "", t(activeLang, "tabPrivacy")),
      el("p", "", localizedLegal?.privacyPolicy || siteData.legal.privacyPolicy)
    );
  } else if (tabKey === "terms") {
    panel.append(
      el("h3", "", t(activeLang, "tabTerms")),
      el("p", "", localizedLegal?.termsConditions || siteData.legal.termsConditions)
    );
  } else if (tabKey === "refund") {
    panel.append(
      el("h3", "", t(activeLang, "tabRefund")),
      el("p", "", localizedLegal?.refundPolicy || siteData.legal.refundPolicy)
    );
  } else {
    panel.append(
      el("h3", "", t(activeLang, "contactTitle")),
      el("p", "", t(activeLang, "contactBody", { appName: siteData.appName }))
    );
    const grid = el("div", "support-cards");

    const emailCard = el("div", "support-card");
    emailCard.appendChild(el("span", "", t(activeLang, "contactEmailLabel")));
    const mailA = el("a", "", safeEmail);
    mailA.href = `mailto:${safeEmail}`;
    emailCard.appendChild(mailA);

    const pkgCard = el("div", "support-card");
    pkgCard.append(el("span", "", t(activeLang, "contactPackageLabel")), el("strong", "", siteData.packageName));

    const devCard = el("div", "support-card");
    devCard.append(el("span", "", t(activeLang, "contactDeveloperLabel")), el("strong", "", siteData.developerName || siteData.appName));

    grid.append(emailCard, pkgCard, devCard);
    panel.appendChild(grid);
  }
}

/**
 * Real APK download handler:
 * - Strictly requires a verified https:// APK URL supplied by admin.
 * - Never simulates a fake download or claims success without a real file transfer.
 * - Attempts streaming download with real progress when CORS allows; otherwise triggers
 *   native browser download handoff with honest status messaging.
 */
async function triggerRealApkDownload() {
  const url = sanitizeUrl(siteData.apkDownloadUrl, { allowRelative: false, requireHttpsForDownload: true });
  const wrap = document.getElementById("dl-progress-wrap");
  const bar = document.getElementById("dl-progress-bar");
  const label = document.getElementById("dl-progress-label");
  const pct = document.getElementById("dl-progress-pct");

  if (!url) {
    document.getElementById("download")?.scrollIntoView({ behavior: "smooth" });
    showToast(t(activeLang, "toastNoUrl"), "error");
    return;
  }

  const fileName = `${(siteData.appName || "SpeakMateAI").replace(/[^a-zA-Z0-9._-]/g, "")}-v${siteData.versionName}.apk`;

  if (wrap && bar && label && pct) {
    wrap.classList.add("visible");
    bar.classList.add("indeterminate");
    bar.style.width = "40%";
    label.textContent = t(activeLang, "dlProgressConnect");
    pct.textContent = "—";
  }

  try {
    const response = await fetch(url, { method: "GET", mode: "cors" });
    if (!response.ok || !response.body) {
      throw new Error(`HTTP ${response.status}`);
    }

    const totalBytes = Number(response.headers.get("content-length") || 0);
    const reader = response.body.getReader();
    const chunks = [];
    let received = 0;

    if (bar) bar.classList.remove("indeterminate");

    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      chunks.push(value);
      received += value.byteLength;
      if (totalBytes > 0 && bar && pct && label) {
        const percent = Math.min(100, Math.round((received / totalBytes) * 100));
        bar.style.width = `${percent}%`;
        pct.textContent = `${percent}%`;
        label.textContent = t(activeLang, "dlProgressChunk", {
          received: (received / 1048576).toFixed(1),
          total: (totalBytes / 1048576).toFixed(1)
        });
      } else if (label) {
        label.textContent = t(activeLang, "dlProgressStream", {
          received: (received / 1048576).toFixed(1)
        });
      }
    }

    const blob = new Blob(chunks, { type: "application/vnd.android.package-archive" });
    const blobUrl = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = blobUrl;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    a.remove();
    window.setTimeout(() => URL.revokeObjectURL(blobUrl), 60000);

    if (bar && pct && label) {
      bar.style.width = "100%";
      pct.textContent = "100%";
      label.textContent = t(activeLang, "dlProgressSaved", { fileName });
    }
    showToast(t(activeLang, "toastDownloadDone", { fileName }), "success");
  } catch {
    // Fallback to direct browser download when host blocks CORS streaming
    const a = document.createElement("a");
    a.href = url;
    a.rel = "noopener noreferrer";
    a.target = "_blank";
    a.setAttribute("download", fileName);
    document.body.appendChild(a);
    a.click();
    a.remove();

    if (wrap && bar && label && pct) {
      bar.classList.remove("indeterminate");
      bar.style.width = "0%";
      pct.textContent = t(activeLang, "dlProgressBrowserBadge");
      label.textContent = t(activeLang, "dlProgressBrowserLabel");
    }
    showToast(t(activeLang, "toastDownloadHandoff"), "info");
  }
}

function initTheme() {
  const saved = localStorage.getItem("speakmate_theme");
  const prefersLight = window.matchMedia?.("(prefers-color-scheme: light)").matches;
  const theme = saved === "light" || saved === "dark" ? saved : prefersLight ? "light" : "dark";
  applyTheme(theme);

  document.getElementById("theme-toggle")?.addEventListener("click", () => {
    const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
    applyTheme(next);
    localStorage.setItem("speakmate_theme", next);
  });
}

function applyTheme(theme) {
  document.documentElement.setAttribute("data-theme", theme);
  const sun = document.getElementById("theme-icon-sun");
  const moon = document.getElementById("theme-icon-moon");
  if (sun && moon) {
    sun.style.display = theme === "dark" ? "block" : "none";
    moon.style.display = theme === "light" ? "block" : "none";
  }
}

function initNavigationAndAnimations() {
  const navbar = document.getElementById("navbar");
  const menuBtn = document.getElementById("menu-toggle");
  const drawer = document.getElementById("mobile-drawer");

  window.addEventListener("scroll", () => {
    navbar?.classList.toggle("scrolled", window.scrollY > 18);
  }, { passive: true });

  menuBtn?.addEventListener("click", () => {
    const open = drawer?.classList.toggle("open");
    menuBtn.setAttribute("aria-expanded", String(Boolean(open)));
  });

  drawer?.querySelectorAll("a").forEach((link) => {
    link.addEventListener("click", () => {
      drawer.classList.remove("open");
      menuBtn?.setAttribute("aria-expanded", "false");
    });
  });

  // Scroll-reveal observer
  if ("IntersectionObserver" in window) {
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add("visible");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12 }
    );
    document.querySelectorAll(".reveal").forEach((node) => observer.observe(node));
  } else {
    document.querySelectorAll(".reveal").forEach((node) => node.classList.add("visible"));
  }
}

function registerServiceWorker() {
  if ("serviceWorker" in navigator && (location.protocol === "https:" || location.hostname === "localhost")) {
    navigator.serviceWorker.register("./sw.js").catch(() => {
      // Service worker registration is optional
    });
  }
}

async function bootstrap() {
  activeLang = detectInitialLanguage();
  initTheme();
  initNavigationAndAnimations();
  renderSite(DEFAULT_SITE_DATA);

  // Language switchers (desktop navbar + mobile drawer)
  document.querySelectorAll("[data-lang-btn]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const code = btn.dataset.langBtn;
      if (code) setSiteLanguage(code);
    });
  });

  // Download CTA buttons
  document.getElementById("hero-download-btn")?.addEventListener("click", triggerRealApkDownload);
  document.getElementById("main-download-btn")?.addEventListener("click", triggerRealApkDownload);

  // Gallery navigation
  const track = document.getElementById("gallery-track");
  document.getElementById("gallery-prev")?.addEventListener("click", () => {
    const current = Math.round((track?.scrollLeft || 0) / 310);
    scrollGalleryTo(current - 1);
  });
  document.getElementById("gallery-next")?.addEventListener("click", () => {
    const current = Math.round((track?.scrollLeft || 0) / 310);
    scrollGalleryTo(current + 1);
  });
  track?.addEventListener("scroll", () => {
    const idx = Math.round(track.scrollLeft / 310);
    updateGalleryDots(idx);
  }, { passive: true });

  // Lightbox controls
  document.getElementById("lightbox-close")?.addEventListener("click", closeLightbox);
  document.getElementById("lightbox-prev")?.addEventListener("click", () => openLightbox(lightboxIndex - 1));
  document.getElementById("lightbox-next")?.addEventListener("click", () => openLightbox(lightboxIndex + 1));
  document.getElementById("lightbox-modal")?.addEventListener("click", (e) => {
    if (e.target.id === "lightbox-modal") closeLightbox();
  });

  // Escape & arrow keyboard support
  document.addEventListener("keydown", (e) => {
    const lbOpen = document.getElementById("lightbox-modal")?.classList.contains("open");
    if (e.key === "Escape") {
      closeLightbox();
      document.getElementById("admin-modal-backdrop")?.classList.remove("open");
    } else if (lbOpen && e.key === "ArrowLeft") {
      openLightbox(lightboxIndex - 1);
    } else if (lbOpen && e.key === "ArrowRight") {
      openLightbox(lightboxIndex + 1);
    }
  });

  // Trust & legal tabs + footer jump links
  document.querySelectorAll("[data-policy-tab]").forEach((btn) => {
    btn.addEventListener("click", () => renderPolicyTab(btn.dataset.policyTab));
  });
  document.querySelectorAll("[data-jump-policy]").forEach((link) => {
    link.addEventListener("click", (e) => {
      e.preventDefault();
      renderPolicyTab(link.dataset.jumpPolicy);
      document.getElementById("trust")?.scrollIntoView({ behavior: "smooth" });
    });
  });

  // Wire secure Admin Dashboard
  initAdminModule({
    onDataUpdated: (updated) => renderSite(updated),
    getSiteData: () => getCurrentSiteData(),
    showToast
  });

  // Load live site configuration from Firestore if Firebase is configured
  const live = await loadLiveSiteConfig();
  if (live) {
    renderSite(live);
  }

  registerServiceWorker();
}

document.addEventListener("DOMContentLoaded", bootstrap);
