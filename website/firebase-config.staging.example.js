/**
 * SpeakMate AI — Isolated Staging Firebase Web Configuration (Template)
 *
 * Copy values from your dedicated "SpeakMate AI Staging" Firebase project:
 * Firebase Console -> Project Settings -> General -> Your apps -> Web app (</>)
 *
 * NEVER paste production project IDs (`gen-lang-client-0077075850`) or server secrets here.
 */
export const FIREBASE_CONFIG = {
  apiKey: "",
  authDomain: "<your-staging-project-id>.firebaseapp.com",
  projectId: "<your-staging-project-id>",
  storageBucket: "<your-staging-project-id>.firebasestorage.app",
  messagingSenderId: "",
  appId: ""
};

/**
 * Dedicated staging Firestore database ID (use "(default)" unless you created a named staging DB).
 */
export const FIRESTORE_DATABASE_ID = "(default)";

export const SITE_CONFIG_COLLECTION = "website_config";
export const SITE_CONFIG_DOC_ID = "main";
export const PRIMARY_ADMIN_EMAIL = "ishanmukherjee60@gmail.com";
