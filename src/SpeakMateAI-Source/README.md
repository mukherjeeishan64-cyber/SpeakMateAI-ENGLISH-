# SpeakMate AI — Official Android App Download Website

A standalone, mobile-first, PWA-enabled download website for **SpeakMate AI** (`com.aistudio.speakmate.kqzmxp`), pre-configured for **Firebase Hosting**, **Firebase Authentication**, **Cloud Firestore**, and **Firebase Storage**.

## Deploy From Your Android Phone (Termux — No PC Required)

### Step 1: Turn on Firebase Hosting (1 minute)
1. Open [Firebase Console → Hosting](https://console.firebase.google.com/project/gen-lang-client-0077075850/hosting) in Chrome on your phone.
2. Tap **Get Started** to enable Firebase Hosting and create your permanent HTTPS site (`https://gen-lang-client-0077075850.web.app`).
3. Also open **Project Settings → General → Your apps → Add app → Web (`</>`)**, register a Web app (name it `SpeakMate Web`), and note down its `apiKey` and `appId` (needed for the Admin Dashboard).
4. In **Authentication → Sign-in method**, enable **Google** (and optionally **Email/Password**), and verify `gen-lang-client-0077075850.web.app` is listed under **Authorized domains**.
5. In **Storage**, tap **Get Started** if you want to upload APKs/screenshots directly from the Admin Dashboard.

### Step 2: Export the Project ZIP
1. Export this AI Studio project as a ZIP and extract it on your Android phone (for example inside `Download/SpeakMate`).

### Step 3: Deploy Using Termux
1. Install **Termux** from F-Droid (recommended over outdated Play Store versions).
2. Open Termux and run:
   ```bash
   termux-setup-storage
   pkg update -y && pkg install -y nodejs-lts
   cd ~/storage/downloads/SpeakMateAI-Source
   bash deploy-termux.sh
   ```
   *(If deploying directly from the full project ZIP instead of the standalone source ZIP, run `cd ~/storage/downloads/SpeakMate/website` instead.)*
3. When prompted to sign in, the script uses **`firebase login --no-localhost`**:
   - Tap/copy the login URL shown in Termux and open it in Chrome.
   - Sign in with your Google account (`ishanmukherjee60@gmail.com`).
   - Copy the authorization code and paste it back into Termux.
4. The script deploys your site and prints your permanent HTTPS URL:
   - **`https://gen-lang-client-0077075850.web.app`**
   - **`https://gen-lang-client-0077075850.firebaseapp.com`**

> **No Termux? Alternative (Phone Browser Only):**
> Open [shell.cloud.google.com](https://shell.cloud.google.com/) in Chrome, tap **⋮ → Upload** to upload the `website/` folder, then run `cd website && firebase deploy --only hosting,storage`.

## Firebase Configuration Notes

- `website/firebase.json` is configured for production Hosting (`cleanUrls`, `trailingSlash: false`, strict CSP & security headers, cache policies, and ignoring scripts/rules/`.firebaserc`) plus `storage.rules`.
- `website/firebase.json` intentionally does **not** include a `"firestore"` block so deploying from inside `website/` never overwrites the Android app's live Firestore rules.
- The `website_config/main` rule (public read, verified admin write only) has already been merged cleanly into the root `firestore.rules` alongside your Android app's existing rules.
- `website/firebase-config.js` supports either manually pasted Web App `apiKey` & `appId` **or** automatic loading from Firebase Hosting's `/__/firebase/init.json` endpoint on `*.web.app` / `*.firebaseapp.com`.
- `website/sw.js` (v2) uses network-first caching for HTML, JS, CSS, and config so updates appear immediately, and never caches `.apk` downloads or `/__/` endpoints.
- Included production files: `404.html`, `robots.txt`, `sitemap.xml`, `manifest.webmanifest`, `deploy-termux.sh`.

## Uploading the Real APK & Publishing Updates

1. Open `https://gen-lang-client-0077075850.web.app` and tap **Admin**.
2. Sign in with `ishanmukherjee60@gmail.com`.
3. Open the **APK Release** tab:
   - Either upload `src/SpeakMateAI.apk` directly to Firebase Storage (`website_releases/`), or paste a valid HTTPS download URL.
   - Optionally add the SHA-256 checksum (`sha256sum src/SpeakMateAI.apk`).
4. Tap **Save & Publish Changes**. All visitors immediately receive the live APK link and updated metadata.

### Adding Additional Admins
- **Firestore edits:** Add a document at `/admins/{USER_UID}`.
- **Storage uploads:** Grant the Firebase Auth custom claim `{ admin: true }` via the Firebase Admin SDK (or update `website/storage.rules`).
