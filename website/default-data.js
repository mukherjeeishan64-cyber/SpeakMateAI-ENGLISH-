/**
 * SpeakMate AI — Initial Public Catalog Defaults
 *
 * Used strictly as initial display data matching the real Android project
 * (`com.aistudio.speakmate.kqzmxp`, v10.0) until live Firestore config is loaded.
 *
 * IMPORTANT: `apkDownloadUrl` intentionally defaults to "" (empty) so the site
 * never fakes a download or points to a placeholder link. Set a real HTTPS APK
 * URL or upload your APK via the secure Admin Dashboard to activate downloads.
 */
export const DEFAULT_SITE_DATA = {
  appName: "SpeakMate AI",
  tagline: "Speak English with confidence. Learn with heart & বাংলা clarity.",
  shortDescription:
    "Your native Android AI English speaking coach featuring a 3D animated tutor with live emotions, realistic voice calls, 60-Second Fluency X-Ray, Bengali language coaching, and 120 structured CEFR lessons.",
  category: "Education & Language Learning",
  packageName: "com.aistudio.speakmate.kqzmxp",
  logoUrl: "assets/logo-192.png",

  versionName: "10.0",
  versionCode: 10,
  fileSize: "23.5 MB",
  releaseDate: "December 17, 2026",
  minAndroid: "Android 7.0 (Nougat, API 24)+",
  targetAndroid: "Android 16 (API 36)",
  sha256Checksum: "",
  apkDownloadUrl: "",
  minimumSupportedVersionCode: 1,
  forceUpdate: false,
  published: false,

  supportEmail: "ishanmukherjee60@gmail.com",
  websiteBrand: "SpeakMate AI Official",
  developerName: "SpeakMate AI Team",
  copyrightHolder: "SpeakMate AI",

  whatsNew: [
    "Emerald-styled 3D Animated AI Tutor with drifting studio bokeh lights and live facial emotions (Warm, Cheerful, Curious, Empathetic, Proud).",
    "Humanistic daily-life conversation across all AI tutors with empathetic responses and natural follow-up questions.",
    "Dedicated Learn বাংলা mode, bilingual English + Bengali voice output, and an EN / বাংলা microphone toggle.",
    "Tap-to-hear Bengali pronunciation button (শুনুন) on coaching explanations across tutors and voice calls."
  ],

  versionHistory: [
    {
      version: "10.0",
      date: "December 17, 2026",
      size: "23.5 MB",
      notes: "Upgraded 3D AI Tutor attire with emerald jewel tone and studio shoulder lighting; verified APK signing and alignment."
    },
    {
      version: "9.0",
      date: "December 17, 2026",
      size: "23.5 MB",
      notes: "Added humanistic emotion system, Learn বাংলা mode, bilingual TTS playback, and live emotion expressions."
    },
    {
      version: "8.0",
      date: "December 15, 2026",
      size: "23.1 MB",
      notes: "Introduced realistic HD AI Voice Call experience with low-latency streaming replies and speed controls."
    }
  ],

  features: [
    {
      icon: "sparkles",
      title: "3D Animated AI Tutor",
      description: "Practice face-to-face with Clara, Aria, Leo, or Zara featuring real-time lip sync, eye blinks, bokeh studio lighting, and live emotional expressions."
    },
    {
      icon: "phone",
      title: "Realistic HD Voice Call",
      description: "Hands-free phone-style English conversations with instant reply streaming, tap-to-interrupt mic, live captions, and 0.8x slow replay."
    },
    {
      icon: "globe",
      title: "বাংলা Language & Voice Bridge",
      description: "Learn English and natural daily Bengali replies side by side with bilingual TTS playback, an EN / বাংলা mic toggle, and tap-to-hear explanations."
    },
    {
      icon: "activity",
      title: "60-Second Fluency X-Ray",
      description: "Record a one-minute speech and get instant analysis covering speaking pace (WPM), filler words, grammar accuracy, vocabulary, and confidence."
    },
    {
      icon: "book",
      title: "120-Lesson CEFR Course",
      description: "Progressive A1 to C2 curriculum spanning 10 practical categories with interactive checks, speaking tasks, and Room-powered offline lesson saving."
    },
    {
      icon: "layers",
      title: "Grammar Master & AI Helper",
      description: "16 structured grammar topics with clear English and Bengali notes, interactive practice drills, MCQs, and on-demand AI explanations."
    },
    {
      icon: "bookmark",
      title: "Smart Vocabulary Builder",
      description: "Phonetics, Bengali meanings, synonyms, antonyms, flashcards, quizzes, and spaced-repetition review scheduling that sticks."
    },
    {
      icon: "headphones",
      title: "Reading & Listening Lab",
      description: "Graded A1–C1 stories with adjustable Text-to-Speech speed, tap-to-translate lookup, and comprehension quizzes."
    }
  ],

  screenshots: [
    {
      id: "shot-tutor-3d",
      type: "mockup-3d-tutor",
      title: "3D Animated AI Tutor",
      caption: "Clara with emerald attire, live emotion badge, bilingual EN/বাংলা mic toggle & instant replies",
      imageUrl: "assets/hero-wave.jpg"
    },
    {
      id: "shot-voice-call",
      type: "mockup-voice-call",
      title: "Realistic HD Voice Call",
      caption: "Hands-free calling UI with Sia, live transcript pills, slow replay & Bengali micro-coaching",
      imageUrl: "assets/caller-sia.jpg"
    },
    {
      id: "shot-fluency-xray",
      type: "mockup-xray",
      title: "60-Second Fluency X-Ray",
      caption: "Real-time WPM pacing, filler word radar, and personalized fluency scoring",
      imageUrl: "assets/fluency-xray.jpg"
    },
    {
      id: "shot-bilingual-course",
      type: "mockup-course",
      title: "Bilingual Course & Stories",
      caption: "120 structured A1–C2 lessons, Bengali coaching notes, and offline downloads",
      imageUrl: "assets/onboarding-art.jpg"
    }
  ],

  faqs: [
    {
      id: "faq-download",
      question: "How do I download the SpeakMate AI APK?",
      answer: "Tap the Download APK button at the top of this page or in the Download section. Downloads start immediately from the verified HTTPS URL published by the SpeakMate AI administrator."
    },
    {
      id: "faq-install",
      question: "How do I install the APK on my Android phone?",
      answer: "After the download finishes, open your Downloads folder or notification bar and tap SpeakMateAI.apk. If Android prompts you, enable \"Allow from this source\" for your browser, then tap Install and open the app."
    },
    {
      id: "faq-free",
      question: "Is SpeakMate AI free to use?",
      answer: "Yes. SpeakMate AI includes free daily AI speaking turns, core lessons, Grammar Master, Vocabulary Builder, and Reading Lab. Optional Premium subscriptions unlock expanded AI limits and an ad-free experience via Google Play Billing."
    },
    {
      id: "faq-update",
      question: "How do I update to a newer version?",
      answer: "Return to this official page, check the latest version badge, download the newest APK release, and install it directly over your existing app—your cloud-synced progress and Google account remain intact."
    },
    {
      id: "faq-safe",
      question: "Is the official APK safe to install?",
      answer: "Only download SpeakMate AI from this official website. Always verify the package name (com.aistudio.speakmate.kqzmxp) and, when provided in the Download section, compare the published SHA-256 checksum."
    },
    {
      id: "faq-versions",
      question: "Which Android versions are supported?",
      answer: "SpeakMate AI supports Android 7.0 (Nougat, API 24) through Android 16 (API 36). A microphone is required for voice conversations and Fluency X-Ray; text mode works without microphone access."
    }
  ],

  aboutOverview:
    "SpeakMate AI is built natively for Android with Kotlin and Jetpack Compose to make real spoken English practice feel natural, supportive, and genuinely enjoyable—especially for Bengali-speaking learners building everyday confidence.",
  aboutMission:
    "To replace robotic textbook drills with warm, empathetic AI conversations that meet learners where they are, celebrate small wins, and explain subtle English phrasing clearly in both English and বাংলা.",
  aboutBenefits: [
    "Judgment-free speaking practice whenever you have five spare minutes.",
    "Natural bilingual coaching that connects everyday English with বাংলা clarity.",
    "Real on-device speech recognition, TTS speed controls, and offline lesson saving.",
    "Transparent package details, honest release notes, and zero inflated statistics."
  ],

  legal: {
    privacyPolicy:
      "SpeakMate AI respects your privacy. Account sign-in uses Google Sign-In via Firebase Authentication. Learning progress, saved words, and session summaries are stored in Firebase Firestore under strict per-user access rules. Microphone audio is used only when you actively tap the mic for speech recognition or Fluency X-Ray practice. We never sell your personal information. For data requests or account deletion, email our official support address listed in the Contact section.",
    termsConditions:
      "By downloading or using SpeakMate AI (com.aistudio.speakmate.kqzmxp), you agree to use the application for lawful, personal educational purposes. AI-generated speaking tips and language coaching are provided to assist practice and may occasionally contain inaccuracies. Do not redistribute modified copies of the official APK. Terms may be updated when new versions are released.",
    refundPolicy:
      "Free tiers carry no charges. Optional Premium subscriptions purchased through Google Play Billing are billed and managed directly by Google Play. You may cancel anytime inside Google Play → Payments & subscriptions. Refund requests follow Google Play's standard refund policy; if you need billing assistance, contact our support email with your order reference."
  }
};
