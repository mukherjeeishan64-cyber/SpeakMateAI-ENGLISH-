#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

PROJECT_ID="gen-lang-client-0077075850"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

echo "============================================"
echo "  SpeakMate AI — Termux Firebase Deploy"
echo "============================================"
echo ""

# 1. Verify required website & hosting files exist
for req in index.html styles.css app.js admin.js default-data.js firebase-config.js firebase.json .firebaserc storage.rules 404.html sw.js manifest.webmanifest; do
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

# 4. Optional: populate Firebase Web App apiKey and appId safely
if grep -q 'apiKey: ""' firebase-config.js || grep -q 'appId: ""' firebase-config.js; then
  echo ""
  echo "Optional: Fill Firebase Web App config for the Admin Dashboard."
  echo "(Get values from Firebase Console -> Project Settings -> Your apps -> Web app)"
  echo "Press Enter to skip and still deploy the public website."
  read -r -p "Firebase Web apiKey: " WEB_API_KEY || true
  read -r -p "Firebase Web appId:  " WEB_APP_ID || true

  if [ -n "${WEB_API_KEY:-}" ] && [ -n "${WEB_APP_ID:-}" ]; then
    WEB_API_KEY="$WEB_API_KEY" WEB_APP_ID="$WEB_APP_ID" node -e '
      const fs = require("fs");
      let src = fs.readFileSync("firebase-config.js", "utf8");
      const keyJson = JSON.stringify(process.env.WEB_API_KEY.trim());
      const appIdJson = JSON.stringify(process.env.WEB_APP_ID.trim());
      src = src.replace(/apiKey:\s*"[^"]*"/, `apiKey: ${keyJson}`);
      src = src.replace(/appId:\s*"[^"]*"/, `appId: ${appIdJson}`);
      fs.writeFileSync("firebase-config.js", src, "utf8");
    '
    echo "Updated website/firebase-config.js."
  else
    echo "Skipping config update (public site works; on *.web.app it also checks /__/firebase/init.json)."
  fi
fi

# 5. Sign in to Firebase using mobile-friendly --no-localhost flow
echo ""
if ! firebase projects:list >/dev/null 2>&1; then
  echo "Signing in to Firebase (Termux mobile mode)..."
  echo "Open the link printed below in Chrome, sign in, copy the code, and paste it here."
  firebase login --no-localhost
fi

# 6. Select project
echo ""
echo "Using Firebase project: $PROJECT_ID"
firebase use "$PROJECT_ID"

# 7. Deploy Hosting (and Storage rules if Storage is enabled)
echo ""
echo "Deploying website to Firebase Hosting..."
if firebase deploy --only hosting,storage; then
  echo ""
  echo "============================================"
  echo "  DEPLOYMENT COMPLETE!"
  echo "  Live URL: https://${PROJECT_ID}.web.app"
  echo "  Alt URL:  https://${PROJECT_ID}.firebaseapp.com"
  echo "============================================"
else
  echo ""
  echo "If Storage isn't enabled yet in Firebase Console, trying Hosting-only deploy..."
  firebase deploy --only hosting
  echo ""
  echo "============================================"
  echo "  HOSTING DEPLOYMENT COMPLETE!"
  echo "  Live URL: https://${PROJECT_ID}.web.app"
  echo "  Alt URL:  https://${PROJECT_ID}.firebaseapp.com"
  echo "============================================"
  echo "Note: Enable Storage in Firebase Console later, then run:"
  echo "  firebase deploy --only storage"
fi
