# SpeakMate AI — FamGateway Backend

Portable Node.js 20 backend for FamGateway UPI subscriptions, order creation, authoritative payment verification, HMAC-SHA256 webhooks, expiry management, and Admin plan/refund APIs.

## Files Included

- `server.js` — Standalone HTTP server (`npm start`) for any Node.js 20 host (no Firebase Secret Manager or Blaze plan required).
- `handlers.js` — Shared payment, webhook, subscription, and admin handlers reading `process.env.FAMGATEWAY_API_KEY` strictly on the server.
- `index.js` — Firebase Cloud Functions (2nd Gen) wrapper reusing `handlers.js` (uses `process.env.FAMGATEWAY_API_KEY` from local `functions/.env`; requires Firebase Blaze plan).
- `core.js` — Pure validation, HMAC-SHA256 verification, paise-exact amount check, renewal stacking, and last-active-plan guard helpers.
- `core.test.js` — Automated Node.js unit tests (`npm test`).
- `package.json` — Dependencies (`firebase-admin`, `firebase-functions`) and scripts.
- `.env.example` — Environment variable template (never commit `.env`).
- `deploy-functions-termux.sh` — Android Termux deployment helper for Firebase Cloud Functions + Firestore rules.

## Security Rules Enforced

- `FAMGATEWAY_API_KEY` is read **only** from `process.env` on the server (never APK, frontend JS, Firestore, or Git).
- `POST /famgatewayWebhook` verifies `X-FamGateway-Signature` using timing-safe HMAC-SHA256 over the exact raw POST body bytes.
- Every fulfilled order validates exact INR amount in integer paise, enforces unique UTR replay protection (`payment_transactions/utr_<sanitized>`), and runs inside an atomic idempotent Firestore transaction.
- At least ONE Premium subscription plan must always remain active (enforced transactionally in `adminManagePlan`).

## Option 1: Standalone Node.js Hosting (No Firebase Blaze Plan)

1. Install dependencies:
   ```bash
   cd functions
   npm install --omit=dev
   ```
2. Set server-side environment variables in your host's dashboard (do NOT commit `.env`):
   - `FAMGATEWAY_API_KEY` — Your real FamGateway Default Merchant API Key
   - `FIREBASE_SERVICE_ACCOUNT_JSON` — Firebase Admin service account JSON (raw or base64)
   - `PUBLIC_BACKEND_BASE_URL` — Public HTTPS URL of your hosted server (e.g. `https://your-backend.example.com`)
   - `ALLOWED_ORIGINS` — Allowed web origins (defaults to `gen-lang-client-0077075850.web.app` and `.firebaseapp.com`)
3. Run tests and start:
   ```bash
   npm test
   npm start
   ```
4. Set your FamGateway webhook URL to:
   `https://<your-backend-host>/famgatewayWebhook`
5. Update `FUNCTIONS_BASE_URL` in the Android app (`FamGatewayApiClient.kt`) and Web Admin (`website/admin.js`) to your new HTTPS backend URL.

## Option 2: Firebase Cloud Functions (Requires Blaze Plan)

From Android Termux in the project root:
```bash
bash functions/deploy-functions-termux.sh
```
The script prompts for `FAMGATEWAY_API_KEY` into a gitignored `functions/.env` file and deploys Cloud Functions + `firestore.rules` without Firebase Secret Manager.
