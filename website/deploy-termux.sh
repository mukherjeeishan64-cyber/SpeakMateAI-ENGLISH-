#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

PROJECT_ID="gen-lang-client-0077075850"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

echo "============================================"
echo "  SpeakMate AI — Termux Hosting Deploy"
echo "============================================"
echo ""

# 1. Verify required website, SEO & hosting files exist
for req in index.html styles.css app.js admin.js i18n.js default-data.js firebase-config.js firebase.json .firebaserc 404.html sw.js manifest.webmanifest sitemap.xml robots.txt app-update.json; do
  if [ ! -f "$req" ]; then
    echo "ERROR: Missing required file: $req"
    exit 1
  fi
done

# 2. Ensure Node.js and npm are available
if ! command -v node >/dev/null 2>&1 || ! command -v npm >/dev/null 2>&1; then
  echo "Installing Node.js (LTS) in Termux..."
  if command -v pkg >/dev/null 2>&1; then
    pkg update -y && pkg install -y nodejs-lts
  else
    echo "ERROR: Node.js/npm not found. Install Node.js first."
    exit 1
  fi
fi

# 3. Ensure Firebase CLI is installed
if ! command -v firebase >/dev/null 2>&1; then
  echo "Installing Firebase CLI..."
  npm install -g firebase-tools
fi

# 4. Run local SEO & syntax checks before deploying
echo "Running website SEO and syntax checks..."
node --test seo.test.js

# 5. Sign in to Firebase using mobile-friendly --no-localhost flow if not logged in
echo ""
if ! firebase projects:list >/dev/null 2>&1; then
  echo "Signing in to Firebase (Termux mobile mode)..."
  echo "Open the link printed below in Chrome, sign in, copy the code, and paste it here."
  firebase login --no-localhost
fi

# 6. Select verified Firebase project
echo ""
echo "Using Firebase project: $PROJECT_ID"
firebase use "$PROJECT_ID"

# 7. Deploy strictly Firebase Hosting only (does not touch Firestore, Storage, Functions, or Worker)
echo ""
echo "Deploying static website to Firebase Hosting only..."
firebase deploy --only hosting --project "$PROJECT_ID"

echo ""
echo "============================================"
echo "  HOSTING DEPLOYMENT COMPLETE!"
echo "  Live URL: https://${PROJECT_ID}.web.app"
echo "  Alt URL:  https://${PROJECT_ID}.firebaseapp.com"
echo "============================================"
