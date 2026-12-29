/* SpeakMate AI Official Website Service Worker (v3)
 * Network-first for HTML/JS/CSS so updates and Firebase config changes go live immediately.
 * Cache-first for static images/icons.
 * Never caches APK binaries, sitemap.xml, robots.txt, app-update.json, Firebase reserved endpoints (/__/), or cross-origin requests.
 */
const CACHE_NAME = "speakmate-site-v3";
const SHELL_ASSETS = [
  "./",
  "./index.html",
  "./styles.css",
  "./app.js",
  "./admin.js",
  "./i18n.js",
  "./default-data.js",
  "./firebase-config.js",
  "./manifest.webmanifest",
  "./assets/favicon.svg",
  "./assets/logo-192.png",
  "./assets/hero-wave.jpg",
  "./assets/onboarding-art.jpg",
  "./assets/fluency-xray.jpg",
  "./assets/caller-sia.jpg"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(SHELL_ASSETS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;

  const url = new URL(req.url);
  // Never intercept cross-origin, Firebase Hosting reserved endpoints, crawl files, update JSON, or APK downloads
  const pathLower = url.pathname.toLowerCase();
  if (
    url.origin !== self.location.origin ||
    pathLower.endsWith(".apk") ||
    pathLower.endsWith("/app-update.json") ||
    pathLower.endsWith("/sitemap.xml") ||
    pathLower.endsWith("/robots.txt") ||
    pathLower.includes("/__/")
  ) {
    return;
  }

  const isCodeOrDoc =
    req.mode === "navigate" ||
    url.pathname.endsWith(".html") ||
    url.pathname.endsWith(".js") ||
    url.pathname.endsWith(".css") ||
    url.pathname.endsWith(".webmanifest") ||
    url.pathname === "/";

  if (isCodeOrDoc) {
    event.respondWith(
      fetch(req)
        .then((res) => {
          if (res && res.status === 200 && res.type === "basic") {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy));
          }
          return res;
        })
        .catch(() => caches.match(req).then((cached) => cached || caches.match("./index.html")))
    );
    return;
  }

  event.respondWith(
    caches.match(req).then((cached) => {
      if (cached) return cached;
      return fetch(req).then((res) => {
        if (res && res.status === 200 && res.type === "basic") {
          const copy = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, copy));
        }
        return res;
      });
    })
  );
});
