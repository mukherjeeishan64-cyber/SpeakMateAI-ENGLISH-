# SpeakMate AI — Native Android AI English Learning App

SpeakMate AI is a native Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, **Firebase (Auth, Firestore, App Check, Firebase AI Logic / Gemini)**, **Room Offline Cache**, **Google Play Billing**, **Google AdMob**, and native Android **SpeechRecognizer / TextToSpeech / Notification** APIs.

## Core Modules
- **Onboarding & Placement**: Animated splash, feature onboarding, Google Sign-In (`CredentialManager`), profile setup with Photo Picker, and 10-question CEFR (A1–C2) placement check.
- **AI English Speaking Tutor**: Real-time voice dialogue (`SpeechRecognizer` + `TextToSpeech`), Beginner/Intermediate/Advanced modes, 10 real-life scenarios, structured mistake breakdown (intended/original/corrected/why/Bengali explanation/natural alternative/repeat), and conversation history.
- **60-Second Fluency X-Ray**: Live 60s speaking capture measuring pace (WPM), filler words, and Gemini-powered fluency/grammar/vocabulary/confidence scoring.
- **120-Lesson Complete Course**: 10 categories (A1–C2), progressive lesson unlocking, interactive MCQ checks, speaking tasks, and Room offline downloads.
- **Grammar Master (16 Topics)**: English & Bengali explanations, interactive drills, MCQs, and AI Grammar Assistant.
- **Vocabulary Builder**: Phonetics, Bengali meanings, synonyms/antonyms, flashcards, spaced repetition review queue, and quizzes.
- **Reading & Listening Lab**: A1–C1 stories with TTS speed control, tap-to-translate lookup, and comprehension questions.
- **AI Lesson Generator & AI Teacher**: Personalized Gemini lesson creation and streaming Q&A with Bengali support.
- **Subscriptions, Ads & Admin**: Google Play Billing subscriptions, optional AdMob banner/rewarded ads (disabled during active speaking sessions & for Premium users), and Firestore-secured Admin Console.

## Building & Exporting APK / AAB
- **Debug / Testing APK** (`src/SpeakMateAI.apk`):
  ```bash
  ./gradlew assembleDebug
  cp app/build/outputs/apk/debug/app-debug.apk src/SpeakMateAI.apk
  ```
- **Google Play Store Release AAB** (`src/SpeakMateAI.aab`):
  Set your Play upload keystore environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) matching `app/build.gradle.kts`, then run:
  ```bash
  ./gradlew bundleRelease
  cp app/build/outputs/bundle/release/app-release.aab src/SpeakMateAI.aab
  ```

## Play Console & Firebase Notes
- **Authentication**: Configured for Google Sign-In via Jetpack `CredentialManager`. To enable Email/Password sign-in, Firebase Storage photo uploads, or FCM push delivery in production, enable those providers in Firebase Console and link your production SHA-1/SHA-256 certificates.
- **Play Billing**: Create subscription products `speakmate_premium_monthly` and `speakmate_premium_yearly` in Google Play Console before publishing.
- **AdMob**: Replace the test AdMob App ID and unit IDs in `app/src/main/res/values/strings.xml` with your production AdMob IDs prior to Play Store release.
