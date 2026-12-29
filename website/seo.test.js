import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import http from "node:http";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { DEFAULT_SITE_DATA } from "./default-data.js";
import { TRANSLATIONS } from "./i18n.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const read = (file) => fs.readFileSync(path.join(__dirname, file), "utf8");

test("sitemap.xml is well-formed, uses canonical .web.app URL, and includes valid W3C lastmod", () => {
  const xml = read("sitemap.xml");
  assert.match(xml, /^<\?xml version="1\.0" encoding="UTF-8"\?>/);
  assert.match(xml, /<urlset xmlns="http:\/\/www\.sitemaps\.org\/schemas\/sitemap\/0\.9">/);
  assert.match(xml, /<loc>https:\/\/gen-lang-client-0077075850\.web\.app\/<\/loc>/);
  assert.match(xml, /<lastmod>\d{4}-\d{2}-\d{2}<\/lastmod>/);
  assert.doesNotMatch(xml, /firebaseapp\.com/);
  assert.doesNotMatch(xml, /#/);
});

test("robots.txt allows crawling and points to canonical sitemap.xml", () => {
  const robots = read("robots.txt");
  assert.match(robots, /User-agent:\s*\*/);
  assert.match(robots, /Allow:\s*\//);
  assert.match(robots, /Sitemap:\s*https:\/\/gen-lang-client-0077075850\.web\.app\/sitemap\.xml/);
  assert.doesNotMatch(robots, /Disallow:\s*\/$/m);
});

test("firebase.json configures explicit MIME types, redirects, and cache rules without blocking sitemap.xml", () => {
  const fb = JSON.parse(read("firebase.json"));
  assert.equal(fb.hosting.public, ".");
  assert.equal(fb.hosting.cleanUrls, true);
  assert.equal(fb.hosting.trailingSlash, false);
  assert.ok(fb.hosting.ignore.includes("*.test.js"));
  assert.ok(fb.hosting.ignore.includes("*.example.js"));
  assert.ok(!fb.hosting.ignore.includes("sitemap.xml"));
  assert.ok(!fb.hosting.ignore.includes("robots.txt"));

  const rewrites = fb.hosting.rewrites || [];
  assert.ok(!rewrites.some((r) => r.source === "**" || r.source === "/**"), "Catch-all SPA rewrite must not swallow static XML files");

  const redirects = fb.hosting.redirects || [];
  assert.ok(redirects.some((r) => r.source === "/sitemap.xml/" && r.destination === "/sitemap.xml" && r.type === 301));

  const headerFor = (src) => fb.hosting.headers.find((h) => h.source === src)?.headers || [];
  const sitemapHeaders = Object.fromEntries(headerFor("sitemap.xml").map((h) => [h.key.toLowerCase(), h.value]));
  assert.match(sitemapHeaders["content-type"] || "", /^(application|text)\/xml/i);
  assert.match(sitemapHeaders["cache-control"] || "", /no-cache|must-revalidate/i);

  const robotsHeaders = Object.fromEntries(headerFor("robots.txt").map((h) => [h.key.toLowerCase(), h.value]));
  assert.match(robotsHeaders["content-type"] || "", /^text\/plain/i);

  const manifestHeaders = Object.fromEntries(headerFor("manifest.webmanifest").map((h) => [h.key.toLowerCase(), h.value]));
  assert.match(manifestHeaders["content-type"] || "", /^application\/manifest\+json/i);
});

test("sw.js bypasses sitemap.xml, robots.txt, app-update.json, and APKs", () => {
  const sw = read("sw.js");
  assert.match(sw, /sitemap\.xml/);
  assert.match(sw, /robots\.txt/);
  assert.match(sw, /app-update\.json/);
  assert.match(sw, /\.apk/);
});

test("index.html head metadata, canonical, robots, and Open Graph tags are complete", () => {
  const html = read("index.html");
  assert.match(html, /<link rel="canonical" href="https:\/\/gen-lang-client-0077075850\.web\.app\/"\s*\/>/);
  assert.match(html, /<link rel="sitemap" type="application\/xml" title="Sitemap" href="https:\/\/gen-lang-client-0077075850\.web\.app\/sitemap\.xml"\s*\/>/);
  assert.match(html, /<meta name="robots" content="index, follow, max-image-preview:large, max-snippet:-1, max-video-preview:-1"\s*\/>/);
  assert.doesNotMatch(html, /<meta name="keywords"/);
  assert.match(html, /<meta property="og:url" content="https:\/\/gen-lang-client-0077075850\.web\.app\/"\s*\/>/);
  assert.match(html, /<meta property="og:image" content="https:\/\/gen-lang-client-0077075850\.web\.app\/assets\/logo-512\.jpg"\s*\/>/);
  assert.match(html, /<meta name="twitter:image" content="https:\/\/gen-lang-client-0077075850\.web\.app\/assets\/logo-512\.jpg"\s*\/>/);
});

test("index.html JSON-LD parses cleanly, uses factual pricing without fake ratings, avoids duplicates, and enforces SpeakMate AI brand consistency", () => {
  const html = read("index.html");
  const ldMatches = [...html.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)];
  assert.equal(ldMatches.length, 1, "Expected exactly one JSON-LD block to prevent duplicate structured data");

  const parsed = JSON.parse(ldMatches[0][1]);
  assert.equal(parsed["@context"], "https://schema.org");
  assert.ok(Array.isArray(parsed["@graph"]));

  const webNodes = parsed["@graph"].filter((n) => n["@type"] === "WebSite");
  const appNodes = parsed["@graph"].filter((n) => n["@type"] === "SoftwareApplication");
  const faqNodes = parsed["@graph"].filter((n) => n["@type"] === "FAQPage");
  assert.equal(webNodes.length, 1, "Expected exactly one WebSite node");
  assert.equal(appNodes.length, 1, "Expected exactly one SoftwareApplication node");
  assert.equal(faqNodes.length, 1, "Expected exactly one FAQPage node");

  const webNode = webNodes[0];
  const appNode = appNodes[0];
  const faqNode = faqNodes[0];

  assert.equal(webNode.name, "SpeakMate AI");
  assert.equal(webNode.alternateName, "SpeakMateAI");
  assert.equal(webNode.url, "https://gen-lang-client-0077075850.web.app/");

  assert.equal(appNode.name, "SpeakMate AI");
  assert.equal(appNode.alternateName, "SpeakMateAI");
  assert.equal(appNode.publisher?.name, "SpeakMate AI");
  assert.equal(appNode.aggregateRating, undefined, "Must not invent aggregateRating");
  assert.equal(appNode.review, undefined, "Must not invent reviews");
  assert.equal(appNode.softwareVersion, DEFAULT_SITE_DATA.versionName);

  const titleMatch = html.match(/<title>([^<]+)<\/title>/);
  const ogTitleMatch = html.match(/<meta property="og:title" content="([^"]+)"\s*\/>/);
  const ogSiteNameMatch = html.match(/<meta property="og:site_name" content="([^"]+)"\s*\/>/);
  const h1Matches = [...html.matchAll(/<h1[^>]*>([\s\S]*?)<\/h1>/g)];

  assert.ok(titleMatch && /SpeakMate AI.*AI English Speaking Tutor/i.test(titleMatch[1]));
  assert.equal(ogTitleMatch?.[1], titleMatch?.[1]);
  assert.equal(ogSiteNameMatch?.[1], webNode.name);
  assert.equal(h1Matches.length, 1, "Expected exactly one visible H1 on homepage");
  const h1Text = h1Matches[0][1].replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim();
  assert.match(h1Text, /^SpeakMate AI\s+AI English Speaking Tutor$/);

  const prices = appNode.offers.map((o) => `${o.price}:${o.priceCurrency}`);
  assert.deepEqual(prices, ["0:INR", "1:INR", "49:INR", "99:INR", "799:INR"]);

  assert.equal(faqNode.mainEntity.length, DEFAULT_SITE_DATA.faqs.length);
  faqNode.mainEntity.forEach((item, idx) => {
    assert.equal(item.name, DEFAULT_SITE_DATA.faqs[idx].question);
    assert.equal(item.acceptedAnswer.text, DEFAULT_SITE_DATA.faqs[idx].answer);
  });
});

test("index.html pre-renders important content for server-delivered HTML crawlability", () => {
  const html = read("index.html");
  const css = read("styles.css");

  assert.doesNotMatch(css, /\.reveal\s*\{[^}]*opacity:\s*0\s*;/);

  const featureCount = (html.match(/<article class="feature-card glass">/g) || []).length;
  assert.equal(featureCount, 8);

  const shotCount = (html.match(/<article class="shot-card glass"/g) || []).length;
  assert.equal(shotCount, 4);

  const faqCount = (html.match(/class="faq-item glass/g) || []).length;
  assert.equal(faqCount, DEFAULT_SITE_DATA.faqs.length);

  assert.match(html, /id="about-overview">SpeakMate AI is built natively/);
  assert.match(html, /id="whats-new-list">\s*<li>/);
  assert.match(html, /id="version-history-list">\s*<div class="history-item">/);
  assert.match(html, /id="trust-panel"[^>]*>\s*<h3>Privacy Policy<\/h3>/);
  assert.doesNotMatch(html, /Google Play Billing/);
});

test("i18n FAQ counts match DEFAULT_SITE_DATA across EN, BN, and HI", () => {
  assert.equal(TRANSLATIONS.en.faqs.length, DEFAULT_SITE_DATA.faqs.length);
  assert.equal(TRANSLATIONS.bn.faqs.length, DEFAULT_SITE_DATA.faqs.length);
  assert.equal(TRANSLATIONS.hi.faqs.length, DEFAULT_SITE_DATA.faqs.length);
});

test("all internal #anchor links point to existing element IDs in index.html", () => {
  const html = read("index.html");
  const ids = new Set([...html.matchAll(/\sid="([^"]+)"/g)].map((m) => m[1]));
  const hrefs = [...html.matchAll(/href="#([^"]+)"/g)].map((m) => m[1]);
  assert.ok(hrefs.length > 0);
  for (const target of hrefs) {
    assert.ok(ids.has(target), `Missing target id="${target}" for internal link #${target}`);
  }
});

test("HTTP server configured from website/firebase.json serves /sitemap.xml with HTTP 200 and application/xml", async () => {
  const fb = JSON.parse(read("firebase.json"));
  const publicRoot = path.resolve(__dirname, fb.hosting.public);
  const defaultMime = {
    ".html": "text/html; charset=utf-8",
    ".xml": "application/xml; charset=utf-8",
    ".txt": "text/plain; charset=utf-8",
    ".json": "application/json; charset=utf-8",
    ".webmanifest": "application/manifest+json; charset=utf-8",
    ".js": "application/javascript; charset=utf-8",
    ".css": "text/css; charset=utf-8"
  };

  const isIgnored = (rel) =>
    fb.hosting.ignore.some((pattern) => {
      if (pattern === rel) return true;
      if (pattern === "*.test.js" && rel.endsWith(".test.js")) return true;
      if (pattern === "*.example.js" && rel.endsWith(".example.js")) return true;
      if (pattern === "*.rules" && rel.endsWith(".rules")) return true;
      if (pattern === "*.sh" && rel.endsWith(".sh")) return true;
      if (pattern === "**/.*" && rel.startsWith(".")) return true;
      return false;
    });

  const server = http.createServer((req, res) => {
    const reqPath = (req.url || "/").split("?")[0];
    const redirectRule = (fb.hosting.redirects || []).find((r) => r.source === reqPath);
    if (redirectRule) {
      res.writeHead(redirectRule.type || 301, { Location: redirectRule.destination });
      res.end();
      return;
    }

    const relPath = reqPath === "/" ? "index.html" : reqPath.replace(/^\/+/, "");
    const absPath = path.resolve(publicRoot, relPath);

    if (!absPath.startsWith(publicRoot) || isIgnored(relPath) || !fs.existsSync(absPath) || fs.statSync(absPath).isDirectory()) {
      res.writeHead(404, { "Content-Type": "text/html; charset=utf-8" });
      res.end(read("404.html"));
      return;
    }

    const ext = path.extname(relPath);
    const headers = { "Content-Type": defaultMime[ext] || "application/octet-stream" };
    for (const rule of fb.hosting.headers || []) {
      if (rule.source === relPath) {
        for (const h of rule.headers) headers[h.key] = h.value;
      }
    }
    res.writeHead(200, headers);
    res.end(fs.readFileSync(absPath));
  });

  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  try {
    const { port } = server.address();
    const base = `http://127.0.0.1:${port}`;

    const sitemapRes = await fetch(`${base}/sitemap.xml`, { redirect: "manual" });
    assert.equal(sitemapRes.status, 200);
    assert.match(sitemapRes.headers.get("content-type") || "", /^(application|text)\/xml/i);
    const sitemapBody = await sitemapRes.text();
    assert.match(sitemapBody, /<loc>https:\/\/gen-lang-client-0077075850\.web\.app\/<\/loc>/);
    assert.doesNotMatch(sitemapBody, /Error 404/i);

    const trailingSlashRes = await fetch(`${base}/sitemap.xml/`, { redirect: "manual" });
    assert.equal(trailingSlashRes.status, 301);
    assert.equal(trailingSlashRes.headers.get("location"), "/sitemap.xml");

    const robotsRes = await fetch(`${base}/robots.txt`);
    assert.equal(robotsRes.status, 200);
    assert.match(robotsRes.headers.get("content-type") || "", /^text\/plain/i);
    assert.match(await robotsRes.text(), /Sitemap:\s*https:\/\/gen-lang-client-0077075850\.web\.app\/sitemap\.xml/);

    const missingRes = await fetch(`${base}/non-existent-route-check`);
    assert.equal(missingRes.status, 404);
    assert.match(await missingRes.text(), /Error 404/);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
