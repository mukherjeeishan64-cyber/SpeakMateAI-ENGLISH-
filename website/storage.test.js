const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-speakmate-storage";
const ADMIN_EMAIL = "ishanmukherjee60@gmail.com";
const [storageHost, storagePortStr] = (
  process.env.FIREBASE_STORAGE_EMULATOR_HOST || "127.0.0.1:9199"
).split(":");
const storagePort = parseInt(storagePortStr, 10);

function bytesOfSize(n) {
  return new Uint8Array(n);
}

before(async () => {
  const rules = fs.readFileSync("./website/storage.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    storage: {
      rules,
      host: storageHost,
      port: storagePort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test("Storage rules allow authorized safe raster/APK uploads and public reads, deny default paths", async () => {
  const adminStorage = testEnv
    .authenticatedContext("admin_1", { email: "IshanMukherjee60@gmail.com", email_verified: true })
    .storage();
  const unauthStorage = testEnv.unauthenticatedContext().storage();

  // Valid raster uploads by Primary Admin
  await assertSucceeds(adminStorage.ref("website_branding/logo.png").put(bytesOfSize(64), { contentType: "image/png" }));
  await assertSucceeds(adminStorage.ref("website_branding/logo.jpg").put(bytesOfSize(64), { contentType: "image/jpeg" }));
  await assertSucceeds(adminStorage.ref("website_branding/logo.jpeg").put(bytesOfSize(64), { contentType: "image/jpeg" }));
  await assertSucceeds(adminStorage.ref("website_branding/logo.webp").put(bytesOfSize(64), { contentType: "image/webp" }));
  await assertSucceeds(adminStorage.ref("website_screenshots/screen_1.png").put(bytesOfSize(64), { contentType: "image/png" }));
  await assertSucceeds(adminStorage.ref("website_screenshots/screen_2.jpeg").put(bytesOfSize(64), { contentType: "image/jpeg" }));
  await assertSucceeds(adminStorage.ref("website_screenshots/screen_3.webp").put(bytesOfSize(64), { contentType: "image/webp" }));

  // Valid APK uploads by Primary Admin
  await assertSucceeds(adminStorage.ref("website_releases/speakmate_v1.apk").put(bytesOfSize(128), { contentType: "application/vnd.android.package-archive" }));
  await assertSucceeds(adminStorage.ref("website_releases/speakmate_v2.apk").put(bytesOfSize(128), { contentType: "application/octet-stream" }));

  // Public reads allowed on release/branding/screenshot assets
  await assertSucceeds(unauthStorage.ref("website_branding/logo.png").getMetadata());
  await assertSucceeds(unauthStorage.ref("website_screenshots/screen_1.png").getMetadata());
  await assertSucceeds(unauthStorage.ref("website_releases/speakmate_v1.apk").getMetadata());

  // Default deny for arbitrary paths (even Primary Admin)
  await assertFails(adminStorage.ref("private/secret.png").put(bytesOfSize(16), { contentType: "image/png" }));
  await assertFails(unauthStorage.ref("private/secret.png").getMetadata());

  // Primary Admin can delete authorized assets
  await assertSucceeds(adminStorage.ref("website_branding/logo.webp").delete());
});

test("Storage rules reject unauthenticated, regular users, Staff, forged custom claims, and unverified/missing email_verified", async () => {
  const unauthStorage = testEnv.unauthenticatedContext().storage();
  const userStorage = testEnv.authenticatedContext("user_1", { email: "user@example.com", email_verified: true }).storage();
  const staffStorage = testEnv.authenticatedContext("staff_1", { role: "STAFF", email: "staff@example.com", email_verified: true }).storage();
  const forgedStorage = testEnv.authenticatedContext("att_1", { admin: true, role: "ADMIN", email: "attacker@example.com", email_verified: true }).storage();
  const unverifiedStorage = testEnv.authenticatedContext("att_2", { email: ADMIN_EMAIL, email_verified: false }).storage();
  const missingVerifiedStorage = testEnv.authenticatedContext("att_3", { email: ADMIN_EMAIL }).storage();

  for (const s of [unauthStorage, userStorage, staffStorage, forgedStorage, unverifiedStorage, missingVerifiedStorage]) {
    await assertFails(s.ref("website_branding/evil.png").put(bytesOfSize(32), { contentType: "image/png" }));
    await assertFails(s.ref("website_screenshots/evil.png").put(bytesOfSize(32), { contentType: "image/png" }));
    await assertFails(s.ref("website_releases/evil.apk").put(bytesOfSize(32), { contentType: "application/vnd.android.package-archive" }));
    await assertFails(s.ref("website_branding/logo.png").delete());
    await assertFails(s.ref("website_releases/speakmate_v1.apk").delete());
  }
});

test("Storage rules reject SVG uploads, disguised extensions, MIME mismatches, invalid types, zero-byte, and oversized files", async () => {
  const adminStorage = testEnv
    .authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true })
    .storage();

  // SVG & SVGZ blocked everywhere (including disguised double extensions and spoofed MIME)
  await assertFails(adminStorage.ref("website_branding/logo.svg").put(bytesOfSize(32), { contentType: "image/svg+xml" }));
  await assertFails(adminStorage.ref("website_branding/logo.svg").put(bytesOfSize(32), { contentType: "image/png" }));
  await assertFails(adminStorage.ref("website_branding/logo.svg.png").put(bytesOfSize(32), { contentType: "image/png" }));
  await assertFails(adminStorage.ref("website_branding/logo.svgz").put(bytesOfSize(32), { contentType: "image/svg+xml" }));
  await assertFails(adminStorage.ref("website_screenshots/xss.svg").put(bytesOfSize(32), { contentType: "image/svg+xml" }));
  await assertFails(adminStorage.ref("website_screenshots/xss.svg.png").put(bytesOfSize(32), { contentType: "image/png" }));
  await assertFails(adminStorage.ref("website_releases/bad.svg.apk").put(bytesOfSize(32), { contentType: "application/vnd.android.package-archive" }));

  // MIME vs extension mismatches rejected
  await assertFails(adminStorage.ref("website_branding/mismatch.png").put(bytesOfSize(32), { contentType: "image/jpeg" }));
  await assertFails(adminStorage.ref("website_branding/mismatch.jpg").put(bytesOfSize(32), { contentType: "image/png" }));
  await assertFails(adminStorage.ref("website_branding/mismatch.webp").put(bytesOfSize(32), { contentType: "image/png" }));
  await assertFails(adminStorage.ref("website_screenshots/mismatch.png").put(bytesOfSize(32), { contentType: "text/html" }));
  await assertFails(adminStorage.ref("website_releases/not_apk.zip").put(bytesOfSize(32), { contentType: "application/vnd.android.package-archive" }));
  await assertFails(adminStorage.ref("website_releases/bad_mime.apk").put(bytesOfSize(32), { contentType: "image/png" }));

  // Invalid MIME types rejected
  await assertFails(adminStorage.ref("website_branding/bad.html").put(bytesOfSize(32), { contentType: "text/html" }));
  await assertFails(adminStorage.ref("website_branding/bad.gif").put(bytesOfSize(32), { contentType: "image/gif" }));
  await assertFails(adminStorage.ref("website_screenshots/bad.js").put(bytesOfSize(32), { contentType: "application/javascript" }));

  // Zero-byte and oversized uploads rejected
  await assertFails(adminStorage.ref("website_branding/empty.png").put(bytesOfSize(0), { contentType: "image/png" }));
  await assertFails(adminStorage.ref("website_branding/too_big.png").put(bytesOfSize(5 * 1024 * 1024 + 1), { contentType: "image/png" }));
  await assertFails(adminStorage.ref("website_screenshots/too_big.png").put(bytesOfSize(10 * 1024 * 1024 + 1), { contentType: "image/png" }));
});
