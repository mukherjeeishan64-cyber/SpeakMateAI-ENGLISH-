# SpeakMate AI — Cloudflare Workers Mobile Deployment Guide

This guide lets you deploy the SpeakMate AI backend **completely from your Android phone** using **GitHub + Cloudflare Dashboard** on the **free plan** (no PC, no terminal, no credit card required).

> **Important safety notes**
> - Payments stay **disabled** (`PAYMENTS_ENABLED = "false"`) until you receive approved live FamGateway merchant credentials.
> - **Never** commit `GEMINI_API_KEY`, `FAMGATEWAY_API_KEY`, or `FIREBASE_SERVICE_ACCOUNT_JSON` into GitHub, `wrangler.toml`, website JavaScript, or the Android APK.
> - Your existing `functions/` backend is untouched and remains safe as a fallback.

---

## What You Need on Your Phone
1. Your Android phone browser (Chrome recommended).
2. A **GitHub** account containing this repository (synced from AI Studio).
3. A free **Cloudflare** account (no credit card needed for the Workers Free plan).
4. Access to **Firebase Console** (for the service account JSON and one Firestore index).
5. Your **Gemini API key** (stored only as an encrypted Cloudflare Worker Secret).

---

## Step 1: Sync This Project to GitHub
1. In AI Studio on your phone, tap the **GitHub** sync/push button.
2. Confirm the repository contains the new `cloudflare-worker/` folder (`package.json`, `wrangler.toml`, `src/`, `test/`).
3. Double-check that **no** `.env` file or API key JSON was committed.

---

## Step 2: Create a Free Cloudflare Account
1. Open Chrome on your phone and go to `https://dash.cloudflare.com/sign-up`.
2. Sign up with your email and verify it.
3. Skip any paid upgrade prompts—select the **Free** plan.

---

## Step 3: Import the Worker from GitHub
1. In Cloudflare Dashboard, open the left menu (`☰`) → **Compute (Workers)** → **Workers & Pages**.
2. Tap **Create** → **Workers** → **Import a repository** (connect your GitHub account if asked).
3. Pick your SpeakMate AI repository.
4. Enter these exact build settings:
   - **Project / Worker name:** `speakmate-ai-backend` (or any name you like)
   - **Production branch:** `main` (or your default branch)
   - **Root directory:** `cloudflare-worker`
   - **Build command:** *(leave blank)*
   - **Deploy command:** `npx wrangler deploy` *(default if Cloudflare asks)*
5. Tap **Save and Deploy**.
   - The first deploy will succeed, and `/health` will show `firebaseConfigured: false` and `aiConfigured: false` until you add the secrets in Step 4. That is expected.

---

## Step 4: Add Encrypted Secrets (Mobile Dashboard)
1. In Cloudflare Dashboard, open your new Worker → **Settings** → **Variables and Secrets**.
2. Under **Secrets** (tap **Add** → change type to **Secret**), add:

| Secret Name | Where to Get It | Required Now? |
|---|---|---|
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Firebase Console → Project Settings → Service accounts → **Generate new private key** (paste the full JSON file content, or base64-encoded string) | Yes |
| `GEMINI_API_KEY` | Google AI Studio API Keys | Yes (for AI Tutor, Voice, TTS, Lessons, Fluency X-Ray, Translate) |
| `FAMGATEWAY_API_KEY` | FamGateway Dashboard (only after live merchant approval) | Later (leave unset while `PAYMENTS_ENABLED=false`) |

3. Tap **Deploy** / **Save** after adding each secret so Cloudflare applies them.
   - Do **not** paste secrets as plain-text **Variables**—always choose **Secret** (encrypted).

---

## Step 5: Set Your Public Backend URL Variables
1. On your Worker's overview page, copy the assigned HTTPS URL, e.g.:
   `https://speakmate-ai-backend.<your-subdomain>.workers.dev`
2. Go back to **Settings** → **Variables and Secrets**.
3. Add these **plain-text Variables** (non-secret):
   - `PUBLIC_BACKEND_BASE_URL` = `https://speakmate-ai-backend.<your-subdomain>.workers.dev`
   - `FAMGATEWAY_WEBHOOK_URL` = `https://speakmate-ai-backend.<your-subdomain>.workers.dev/api/payments/famgateway/webhook`
4. Keep `PAYMENTS_ENABLED` set to `false` until approved live FamGateway credentials are ready.
5. Tap **Deploy** / **Save**.

---

## Step 6: Add the Required Firestore Index
To allow the 15-minute Cron job to expire Spark `user_subscriptions` records automatically without scanning the whole collection, create one composite index in Firebase Console:

1. Open `https://console.firebase.google.com` → your SpeakMate AI project → **Firestore Database** → select database `ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a`.
2. Tap **Indexes** → **Composite** → **Add index**.
3. Fill in (matches `cloudflare-worker/firestore.indexes.required.json`):
   - **Collection ID:** `user_subscriptions`
   - **Field 1:** `status` → **Ascending**
   - **Field 2:** `endDate` → **Ascending**
   - **Query scope:** **Collection**
4. Tap **Create** and wait until status shows **Enabled**.

*(Also verify the existing indexes on `subscriptions` (`active ASC, expiresAt ASC`) and `payment_orders` (`status ASC, expiresAt ASC`) are Enabled.)*

---

## Step 7: Confirm the Cron Trigger Is Active
1. In Cloudflare Dashboard → your Worker → **Settings** → **Triggers** → **Cron Triggers**.
2. Confirm `*/15 * * * *` is listed (read automatically from `wrangler.toml`).
3. Every 15 minutes, Cloudflare runs `scheduled()` to expire overdue `subscriptions`, `user_subscriptions`, and stale `PENDING` payment orders and release any pending locks.

---

## Step 8: Test `/health` From Your Phone Browser
Open this URL in Chrome on your phone:
```
https://speakmate-ai-backend.<your-subdomain>.workers.dev/health
```
Expected JSON response before live payments are enabled:
```json
{
  "ok": true,
  "platform": "cloudflare-workers",
  "environment": "production",
  "firebaseConfigured": true,
  "paymentsEnabled": false,
  "paymentsConfigured": false,
  "aiConfigured": true,
  "configured": false
}
```
Confirm **no** API keys, emails, or JSON private keys appear in the output.

---

## Step 9: Checklist Before Switching Payments On or Updating Android
Do **not** change Android's production backend URL or set `PAYMENTS_ENABLED = "true"` until every item below is complete:
- [ ] `GET /health` returns `firebaseConfigured: true` and `aiConfigured: true`.
- [ ] Firestore composite index on `user_subscriptions (status ASC, endDate ASC)` is **Enabled**.
- [ ] Cron Trigger `*/15 * * * *` shows recent healthy runs under **Logs**.
- [ ] Approved live `FAMGATEWAY_API_KEY` is added as an encrypted **Secret**.
- [ ] FamGateway dashboard webhook URL is set to `https://<your-worker>.workers.dev/api/payments/famgateway/webhook`.
- [ ] `PAYMENTS_ENABLED` is changed from `false` to `true` and redeployed.
- [ ] A verified ₹1 test order from a brand-new account activates both `subscriptions/{uid}` and `user_subscriptions/{uid}`, sets `trialUsed: true` only on success, and blocks a second trial attempt.
- [ ] After verification, update Android's `BACKEND_BASE_URL` to your `*.workers.dev` HTTPS URL (all 23 API paths stay identical).

---

## Free-Tier Notes
- **Requests:** 100,000 requests/day included on Workers Free plan.
- **Subrequests per invocation:** 50 max (account deletion and Cron lock cleanup are batched to stay well below this limit).
- **CPU time:** 10 ms per request on Free plan (network wait time for Gemini/Firestore does **not** count toward CPU time).
- **Fallback:** Your existing `functions/` backend remains intact if you ever want to switch back.
