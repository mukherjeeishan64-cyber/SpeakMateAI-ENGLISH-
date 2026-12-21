# Deploy SpeakMate AI FamGateway Backend on Netlify (Android Mobile Browser Guide)

This guide uses only **Chrome on Android** — no laptop, PC, or Termux required.

> **Important:** The Netlify backend is prepared and unit-tested locally, **not yet deployed**.  
> The existing Cloud Functions backend in `/functions` remains completely untouched and active until your Netlify site passes live testing.

---

## 1. What Was Added

- `netlify.toml` — Netlify build, bundler (`esbuild`, external `firebase-admin`), HTTPS security headers, and route redirects.
- `netlify/functions/api.js` — Serverless entry point lazily importing the shared `functions/handlers.js` backend.
- `netlify/functions/adapter.js` — Request/response adapter with lowercase header normalization, base64 raw-body reconstruction for HMAC-SHA256 webhook verification, 1 MB payload cap, JSON validation, CORS handling, and safe env checks (zero secret leakage).
- `netlify/functions/package.json` — Node 20 ESM package manifest with `firebase-admin`.
- `netlify/functions/.env.example` — Template of required server-side environment variables.
- `netlify/functions/netlify.test.js` — Unit tests covering auth, admin checks, payment verification, REST aliases, raw & base64 HMAC webhook signatures, duplicate UTR rejection, amount mismatch, idempotency, renewal stacking, and subscription expiry.

### Endpoints Exposed on Netlify

| Endpoint | Method | Purpose |
| --- | --- | --- |
| `/health` | `GET` | Health & configuration status check |
| `/createFamOrder` | `POST` | Create UPI order via FamGateway (auth required) |
| `/verifyFamOrder` | `POST` | Server-side payment verification & fulfillment (auth required) |
| `/famgatewayWebhook` | `POST` | FamGateway HMAC-SHA256 webhook (HTTPS) |
| `/checkMySubscription` | `POST` | Sync/expire user subscription (auth required) |
| `/adminManagePlan` | `POST` | Admin plan CRUD & seed (admin required) |
| `/adminUpdateUserSubscription` | `POST` | Admin manual subscription update (admin required) |
| `/adminMarkRefund` | `POST` | Admin refund status update (admin required) |
| `/api/payments/famgateway/create-order` | `POST` | REST alias for `createFamOrder` |
| `/api/payments/famgateway/status?order_id=...` | `GET` / `POST` | REST alias for `verifyFamOrder` |
| `/api/payments/famgateway/webhook` | `POST` | REST alias for `famgatewayWebhook` |
| `/api/payments/famgateway/subscription` | `POST` | REST alias for `checkMySubscription` |

---

## 2. Step-by-Step Deployment (Android Chrome Browser)

### Step 1: Push This Project to GitHub
1. In AI Studio, use the **GitHub sync/push** option to push the latest repository (including `netlify.toml`, `netlify/`, `functions/`, and `website/`) to your GitHub repo.
2. Open `https://github.com` in Chrome on Android and verify `netlify.toml` and `netlify/functions/api.js` appear in your repository.

### Step 2: Get Your Firebase Service Account JSON (One-Time)
1. In Chrome on Android, open `https://console.firebase.google.com`.
2. Select project **`gen-lang-client-0077075850`**.
3. Tap the gear icon (**Project settings**) → **Service accounts**.
4. Tap **Generate new private key** → confirm download.
5. Open the downloaded `.json` file with a plain text viewer on your phone, copy the entire JSON text (starting with `{` and ending with `}`).
   - **Security:** Never paste this into GitHub, chat, `.env.example`, or Android code.

### Step 3: Create & Connect Your Netlify Site
1. Open `https://app.netlify.com` in Chrome on Android (enable **Desktop site** in the 3-dot menu if a form button looks cramped).
2. Sign in with **GitHub**.
3. Tap **Add new site** → **Import an existing project** → **Deploy with GitHub**.
4. Choose your **SpeakMate AI** repository.
5. Netlify automatically reads `netlify.toml`:
   - **Build command:** leave empty
   - **Publish directory:** `website`
   - **Functions directory:** `netlify/functions`
6. Before tapping **Deploy**, tap **Add environment variables**.

### Step 4: Add Server-Side Environment Variables in Netlify
Add these exact keys under **Site configuration → Environment variables**:

| Key | Value | Secret? |
| --- | --- | --- |
| `FAMGATEWAY_API_KEY` | Your FamGateway API key | **Yes** |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Paste the full Firebase service account JSON (single line or raw JSON; base64 also supported) | **Yes** |
| `ALLOWED_ORIGINS` | `https://gen-lang-client-0077075850.web.app,https://gen-lang-client-0077075850.firebaseapp.com` | No |
| `PUBLIC_BACKEND_BASE_URL` | Leave blank for deploy 1, then set to `https://<your-site>.netlify.app` | No |
| `FAMGATEWAY_WEBHOOK_URL` | Leave blank for deploy 1, then set to `https://<your-site>.netlify.app/famgatewayWebhook` | No |

> Optional defaults already built in:
> - `FIRESTORE_DATABASE_ID` = `ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a`
> - `PRIMARY_ADMIN_EMAIL` = `ishanmukherjee60@gmail.com`

Tap **Deploy site** and wait ~1–2 minutes until status shows **Published**.

### Step 5: Verify the Live Health Endpoint
1. Copy your Netlify site URL (e.g., `https://speakmate-payments.netlify.app`).
2. Open `https://<your-site>.netlify.app/health` in Chrome on Android.
3. Confirm you see:
   ```json
   {"ok":true,"platform":"netlify","configured":true}
   ```
   - If `"configured": false`, double-check `FAMGATEWAY_API_KEY` and `FIREBASE_SERVICE_ACCOUNT_JSON` in Netlify and trigger **Deploys → Trigger deploy → Clear cache and deploy site**.

### Step 6: Set Final HTTPS URLs & FamGateway Webhook
1. In Netlify **Environment variables**, add/update:
   - `PUBLIC_BACKEND_BASE_URL` = `https://<your-site>.netlify.app` (no trailing slash)
   - `FAMGATEWAY_WEBHOOK_URL` = `https://<your-site>.netlify.app/famgatewayWebhook`
   - `ALLOWED_ORIGINS` = `https://gen-lang-client-0077075850.web.app,https://gen-lang-client-0077075850.firebaseapp.com,https://<your-site>.netlify.app`
2. Trigger a redeploy in Netlify so the updated variables take effect.
3. Open your **FamGateway dashboard** in Chrome on Android and set the **Webhook URL** to:
   ```
   https://<your-site>.netlify.app/famgatewayWebhook
   ```

### Step 7: Point Android & Web Admin to Your Live Netlify URL
Once live testing passes:
1. **Android app (`com.aistudio.speakmate.kqzmxp`)**:
   - In **AI Studio → Secrets panel**, set `PAYMENT_BACKEND_URL` to:
     `https://<your-site>.netlify.app`
   - Rebuild the APK/AAB. (`FamGatewayApiClient.kt` reads `BuildConfig.PAYMENT_BACKEND_URL` automatically and never embeds secrets.)
2. **Web Admin (`website/admin.js`, line 11)**:
   - Update `FUNCTIONS_BASE_URL` to `"https://<your-site>.netlify.app"`.
   - `website/firebase.json` CSP already allows `https://*.netlify.app`.

### Step 8: Live Smoke Test Before Retiring `/functions`
1. Sign in with Google on SpeakMate AI.
2. Open **Premium** and start a test UPI order (verifies `/createFamOrder`).
3. Confirm pending state does **not** grant Premium.
4. Complete a small real payment (or FamGateway test webhook) and verify:
   - Webhook hits `https://<your-site>.netlify.app/famgatewayWebhook` with HTTP `200`.
   - Firestore `payment_orders`, `payment_transactions`, `subscriptions`, and `users` update correctly.
   - Re-submitting the same order returns `already_processed`.
   - Premium remains active after force-closing and reopening SpeakMate AI.
5. Check Netlify **Logs → Functions → `api`** for any errors.
6. Only **after** live checks pass, consider disabling the old backend.
