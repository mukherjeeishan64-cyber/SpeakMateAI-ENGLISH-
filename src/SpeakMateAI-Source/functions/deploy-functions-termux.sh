#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

PROJECT_ID="gen-lang-client-0077075850"
REGION="asia-south1"
ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

echo "=============================================="
echo "  SpeakMate AI — Termux Backend Deploy"
echo "=============================================="
echo ""
echo "NOTE: No Firebase Secret Manager is used — this reads FAMGATEWAY_API_KEY"
echo "      from a local server-side functions/.env file (gitignored)."
echo "      Firebase Cloud Functions still requires the Blaze plan on Firebase."
echo "      If staying on Spark (free), deploy functions/server.js to a Node.js"
echo "      host that provides server-side environment variables instead."
echo ""

if ! command -v node >/dev/null 2>&1 || ! command -v npm >/dev/null 2>&1; then
  pkg update -y && pkg install -y nodejs-lts
fi

if ! command -v firebase >/dev/null 2>&1; then
  npm install -g firebase-tools
fi

echo "Installing Cloud Functions dependencies..."
(cd functions && npm install --omit=dev)

if [ ! -f functions/.env ]; then
  echo ""
  echo "Creating functions/.env (strictly server-side, never commit to Git)."
  printf "Enter your real FamGateway Default Merchant API Key: "
  read -rs FG_KEY
  echo ""
  if [ -z "$FG_KEY" ]; then
    echo "ERROR: FAMGATEWAY_API_KEY cannot be empty."
    exit 1
  fi
  umask 077
  cat > functions/.env <<EOF
FAMGATEWAY_API_KEY=${FG_KEY}
EOF
  unset FG_KEY
fi

echo ""
if ! firebase projects:list >/dev/null 2>&1; then
  echo "Signing in to Firebase (Termux mode)..."
  firebase login --no-localhost
fi

firebase use "$PROJECT_ID"

echo ""
echo "Deploying Cloud Functions (2nd Gen) & Firestore Security Rules..."
firebase deploy --only functions,firestore:rules

echo ""
echo "=============================================="
echo "  BACKEND DEPLOYMENT COMPLETE!"
echo "  Webhook URL to paste into FamGateway Dashboard:"
echo "  https://${REGION}-${PROJECT_ID}.cloudfunctions.net/famgatewayWebhook"
echo "=============================================="
