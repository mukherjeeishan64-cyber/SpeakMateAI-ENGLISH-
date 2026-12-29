/**
 * SpeakMate AI — Website Localization (English, Bengali / বাংলা, Hindi / हिन्दी)
 *
 * Pure ES module with zero external dependencies.
 * Persists user preference in localStorage ("speakmate_lang") and restores it
 * automatically on subsequent visits.
 */

export const SUPPORTED_LANGS = ["en", "bn", "hi"];
export const LANG_STORAGE_KEY = "speakmate_lang";

export const LANG_LABELS = {
  en: { code: "en", short: "EN", native: "English", aria: "Switch language to English" },
  bn: { code: "bn", short: "বাংলা", native: "বাংলা", aria: "ভাষা বাংলায় পরিবর্তন করুন" },
  hi: { code: "hi", short: "हिन्दी", native: "हिन्दी", aria: "भाषा हिन्दी में बदलें" }
};

export const TRANSLATIONS = {
  en: {
    metaTitle: "{appName} — AI English Speaking Tutor for Android (v{version})",
    metaDescription:
      "SpeakMate AI (SpeakMateAI) is an AI English speaking tutor for Android with 3D tutors, HD voice calls, Bengali & Hindi coaching, Fluency X-Ray & 120 CEFR lessons.",
    skipToContent: "Skip to content",
    brandBadge: "Android",
    langSwitcherLabel: "Language",

    navDownload: "Download",
    navFeatures: "Features",
    navScreenshots: "Screenshots",
    navAbout: "About",
    navFaq: "FAQ",
    navTrust: "Trust",
    navDownloadApk: "Download APK",
    navAboutApp: "About App",
    navPrivacySupport: "Privacy & Support",
    navAdminDashboard: "Admin Dashboard",
    toggleThemeTitle: "Toggle dark or light theme",
    openAdminTitle: "Open Administrator Dashboard",
    openMenuLabel: "Open navigation menu",

    heroReleasePill: "Official Release",
    heroCategoryDefault: "Education & Language Learning",
    heroTitleLine2: "AI English Speaking Tutor",
    heroTagline: "Speak English with confidence. Learn with heart, বাংলা & हिन्दी clarity.",
    heroDesc:
      "SpeakMate AI is your native Android AI English speaking tutor featuring 3D animated tutors with live emotions, realistic HD voice calls, 60-Second Fluency X-Ray, Bengali & Hindi language coaching, and 120 structured CEFR lessons.",
    heroBtnDownload: "Download APK",
    heroBtnExplore: "Explore Features",

    metaVersion: "Version",
    metaSize: "APK Size",
    metaAndroid: "Android",
    metaReleased: "Released",

    phoneBadgeTop: "Live Emotion AI",
    phoneBadgeBottom: "বাংলা & हिन्दी Support",
    phoneHudTutor: "Clara • 3D Tutor",
    phoneHudLive: "● Instant",
    phoneEmotion: "💛 Warm & Caring",
    phoneSwitch: "↻ Switch",
    phoneUserMsg: "Today I feel a little nervous about speaking English.",
    phoneAiMsg: "😊 I totally understand — that's completely normal! You're doing wonderfully just by showing up today.",
    phoneTipText: "চিন্তা নেই, আপনি দারুণ করছেন!",
    phoneTipPlay: "🔊 Listen",
    phoneMicPill: "🎙️ Mic: EN • বাংলা • हिन्दी",

    dlEyebrow: "Official Android Package",
    dlTitlePre: "Download ",
    dlTitleGrad: "Latest Release",
    dlSub:
      "Verified package information, release history, checksum slot, subscription overview, and installation guide — direct from the official administrator.",
    dlLatestVersion: "Latest Version",
    dlFileSize: "File Size",
    dlReleaseDate: "Release Date",
    dlCompatibility: "Compatibility",
    dlChecksumTitle: "SHA-256 Integrity Checksum",
    dlChecksumEmpty:
      "Not published yet — will appear automatically once the administrator uploads the verified APK.",
    dlStatusReady: "Verified HTTPS release ready: v{version} ({size}). Tap Download Latest APK to begin.",
    dlStatusMissing:
      "APK download URL is not yet configured. Sign in to the Admin Dashboard to upload the real APK or enter its verified HTTPS link.",
    dlProgressPrep: "Preparing download...",
    dlProgressConnect: "Connecting to verified download host...",
    dlProgressChunk: "Downloading {received} / {total} MB",
    dlProgressStream: "Downloading {received} MB...",
    dlProgressSaved: "Saved {fileName}",
    dlProgressBrowserLabel: "Opened verified APK link in your browser download manager.",
    dlProgressBrowserBadge: "Browser",
    dlBtnMain: "Download Latest APK",
    dlWhatsNewTitle: "What's New in ",
    dlHistoryTitle: "Version History",
    dlPlansNoteTitle: "Prepaid UPI Plans (No Auto-Debit)",
    dlPlansNoteBody:
      "Try ₹1 for 1 day (one-time for new accounts), Weekly ₹49, Monthly ₹99, or Yearly ₹799 via FamGateway UPI — server-verified inside the app.",

    step1Title: "Download the APK",
    step1Desc: "Tap Download Latest APK above to save the verified Android installer directly to your phone.",
    step2Title: "Allow Browser Install",
    step2Desc: "If prompted by Android, enable Allow from this source in your browser settings for this official file.",
    step3Title: "Install & Open",
    step3Desc: "Open SpeakMateAI.apk from your Downloads notification, tap Install, then launch the app.",
    step4Title: "Sign In & Speak",
    step4Desc: "Sign in securely with Google to sync your progress, choose EN / বাংলা / हिन्दी, and start speaking.",

    featuresEyebrow: "Built for Fluency",
    featuresTitlePre: "Everything You Need to ",
    featuresTitleGrad: "Speak Naturally",
    featuresSub:
      "Combining real-time AI conversation, Bengali & Hindi voice clarity, structured lessons, and speech diagnostics inside one native Android app.",

    shotsEyebrow: "Inside the App",
    shotsTitlePre: "Explore ",
    shotsTitleGrad: "SpeakMate AI",
    shotsTitlePost: " Screens",
    shotsSub:
      "Swipe horizontally on mobile or tap any card to open full-screen preview. Administrators can upload live device screenshots anytime.",
    shotsEmpty:
      "No screenshots added yet. Administrators can upload live app screenshots from the Admin Dashboard.",
    shotScreenTag: "Screen {num}",
    lightboxTitleDefault: "Screenshot Preview",
    lightboxPrev: "← Previous",
    lightboxNext: "Next →",
    lightboxCloseLabel: "Close preview",
    galleryPrevLabel: "Previous screenshot",
    galleryNextLabel: "Next screenshot",

    aboutEyebrow: "About the App",
    aboutTitlePre: "Designed for ",
    aboutTitleGrad: "Real Daily Life",
    aboutSub: "Human-centered speaking practice without intimidation, inflated promises, or cluttered distractions.",
    aboutOverviewTitle: "Application Overview",
    aboutMissionTitle: "Mission & Purpose",
    aboutWhyTitle: "Why Download SpeakMate AI?",

    faqEyebrow: "Helpful Answers",
    faqTitlePre: "Frequently Asked ",
    faqTitleGrad: "Questions",
    faqSub: "Clear, honest details about downloading, installing, subscriptions, and safely using SpeakMate AI.",

    trustEyebrow: "Trust & Transparency",
    trustTitlePre: "Clear Policies & ",
    trustTitleGrad: "Official Support",
    trustSub:
      "No fake security badges or invented download counters — just straightforward policies and real developer contact info.",
    tabPrivacy: "Privacy Policy",
    tabTerms: "Terms & Conditions",
    tabRefund: "Refund & Cancellation",
    tabContact: "Contact & Support",
    contactTitle: "Contact & Official Support",
    contactBody:
      "Need help installing {appName}, reporting an issue, or requesting account/data support? Reach out directly using our official developer contact details below.",
    contactEmailLabel: "Support Email",
    contactPackageLabel: "Official Package ID",
    contactDeveloperLabel: "Developer",

    footerDesc:
      "Official Android application download hub for SpeakMate AI — native speaking fluency with English, বাংলা & हिन्दी support.",
    footerNavTitle: "Quick Navigation",
    footerLegalTitle: "Legal",
    footerSupportTitle: "Official Support",
    footerHome: "Home",
    footerAdmin: "Admin Console",
    footerPackagePrefix: "Package: ",
    footerSupportInfo: "Support Information",
    footerCopyright: "© {year} {holder}. All rights reserved.",
    footerOfficial: "Official Website • {brand}",

    toastNoUrl: "No verified APK download URL has been published yet. Please configure it in the Admin Dashboard.",
    toastDownloadDone: "Download completed: {fileName}. Tap the file on Android to install.",
    toastDownloadHandoff: "Download handed off to your browser. Check your Downloads notification for progress.",

    whatsNew: [
      "Full English, Bengali (বাংলা), and Hindi (हिन्दी) language switching with saved preference.",
      "Emerald-styled 3D Animated AI Tutor with live facial emotions (Warm, Cheerful, Curious, Empathetic, Proud).",
      "Humanistic daily-life conversation across all AI tutors with English, বাংলা & हिन्दी explanations.",
      "Tap-to-hear pronunciation playback on coaching explanations across tutors and voice calls."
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
        title: "বাংলা & हिन्दी Language Bridge",
        description: "Learn English with natural Bengali and Hindi explanations, bilingual TTS playback, and instant language switching across the app."
      },
      {
        icon: "activity",
        title: "60-Second Fluency X-Ray",
        description: "Record a one-minute speech and get instant analysis covering speaking pace (WPM), filler words, grammar accuracy, vocabulary, and confidence."
      },
      {
        icon: "book",
        title: "120-Lesson CEFR Course",
        description: "Progressive A1 to C2 curriculum spanning 10 practical categories with interactive checks, speaking tasks, and offline lesson saving."
      },
      {
        icon: "layers",
        title: "Grammar Master & AI Helper",
        description: "16 structured grammar topics with clear English, Bengali & Hindi notes, interactive practice drills, MCQs, and on-demand AI explanations."
      },
      {
        icon: "bookmark",
        title: "Smart Vocabulary Builder",
        description: "Phonetics, native-language meanings, synonyms, antonyms, flashcards, quizzes, and spaced-repetition review scheduling that sticks."
      },
      {
        icon: "headphones",
        title: "Reading & Listening Lab",
        description: "Graded A1–C1 stories with adjustable Text-to-Speech speed, tap-to-translate lookup, and comprehension quizzes."
      }
    ],
    faqs: [
      {
        question: "How do I download the SpeakMate AI APK?",
        answer: "Tap the Download APK button at the top of this page or in the Download section. Downloads start directly from the verified HTTPS URL published by the SpeakMate AI administrator."
      },
      {
        question: "How do I install the APK on my Android phone?",
        answer: "After downloading SpeakMateAI.apk, open it from your browser Downloads notification or file manager. If Android asks, enable \"Allow from this source\" for your browser, tap Install, and sign in with Google."
      },
      {
        question: "Which languages does SpeakMate AI support?",
        answer: "SpeakMate AI supports English, Bengali (বাংলা), and Hindi (हिन्दी) across the app interface, website, and AI tutor explanations. Your chosen language preference is saved automatically."
      },
      {
        question: "Is SpeakMate AI free, and how do subscription plans work?",
        answer: "Yes. SpeakMate AI includes free daily AI speaking turns, core CEFR lessons, Grammar Master, Vocabulary Builder, and Reading Lab. Optional prepaid UPI passes via FamGateway include a one-time ₹1 / 1-day trial for new accounts, Weekly ₹49, Monthly ₹99, and Yearly ₹799 with server-side verification and no auto-debit."
      },
      {
        question: "How do I update to a newer version of SpeakMate AI?",
        answer: "SpeakMate AI includes a built-in Automatic Update Checker that notifies you when a newer published release is available and verifies package and signing certificates before launching Android's installer. You can also download the latest APK anytime from this official website while keeping your cloud-synced progress intact."
      },
      {
        question: "Is the official SpeakMate AI APK safe to install?",
        answer: "Only install SpeakMate AI downloaded from this official website (https://gen-lang-client-0077075850.web.app/). Always verify the official package ID (com.aistudio.speakmate.kqzmxp) and compare the published SHA-256 checksum in the Download section when available."
      },
      {
        question: "Which Android versions and permissions are required?",
        answer: "SpeakMate AI supports Android 7.0 (Nougat, API 24) through Android 16 (API 36). Microphone access is used only when you actively speak in AI Tutor, Voice Call, or Fluency X-Ray modes; reading, grammar, vocabulary, and text chat work without microphone access."
      },
      {
        question: "How are my voice recordings and account data handled?",
        answer: "Account sign-in uses Google Sign-In via Firebase Authentication, and learning progress is stored under per-user Firebase Firestore security rules. Voice input is activated only when you tap the microphone, and we never sell personal data. You can email ishanmukherjee60@gmail.com for account or data deletion requests."
      }
    ],
    aboutOverview:
      "SpeakMate AI is built natively for Android with Kotlin and Jetpack Compose to make real spoken English practice feel natural, supportive, and genuinely enjoyable—especially for Bengali and Hindi speaking learners building everyday confidence.",
    aboutMission:
      "To replace robotic textbook drills with warm, empathetic AI conversations that meet learners where they are, celebrate small wins, and explain subtle English phrasing clearly in English, বাংলা, and हिन्दी.",
    aboutBenefits: [
      "Judgment-free speaking practice whenever you have five spare minutes.",
      "Natural multilingual coaching that connects everyday English with বাংলা & हिन्दी clarity.",
      "Real on-device speech recognition, TTS speed controls, and offline lesson saving.",
      "Transparent package details, honest release notes, and zero inflated statistics."
    ]
  },

  bn: {
    metaTitle: "{appName} — অফিসিয়াল অ্যান্ড্রয়েড অ্যাপ ডাউনলোড (v{version})",
    metaDescription:
      "অফিসিয়াল SpeakMate AI অ্যান্ড্রয়েড অ্যাপ ডাউনলোড করুন। 3D অ্যানিমেটেড AI টিউটর, HD ভয়েস কল, বাংলা ও হিন্দি কোচিং, Fluency X-Ray এবং ১২০টি CEFR লেসন দিয়ে ইংরেজি বলার অনুশীলন করুন।",
    skipToContent: "মূল কন্টেন্টে যান",
    brandBadge: "অ্যান্ড্রয়েড",
    langSwitcherLabel: "ভাষা",

    navDownload: "ডাউনলোড",
    navFeatures: "ফিচারসমূহ",
    navScreenshots: "স্ক্রিনশট",
    navAbout: "অ্যাপ সম্পর্কে",
    navFaq: "প্রশ্নোত্তর",
    navTrust: "নিরাপত্তা",
    navDownloadApk: "APK ডাউনলোড",
    navAboutApp: "অ্যাপ পরিচিতি",
    navPrivacySupport: "গোপনীয়তা ও সাপোর্ট",
    navAdminDashboard: "অ্যাডমিন ড্যাশবোর্ড",
    toggleThemeTitle: "ডার্ক বা লাইট থিম পরিবর্তন করুন",
    openAdminTitle: "অ্যাডমিনিস্ট্রেটর ড্যাশবোর্ড খুলুন",
    openMenuLabel: "নেভিগেশন মেনু খুলুন",

    heroReleasePill: "অফিসিয়াল রিলিজ",
    heroCategoryDefault: "শিক্ষা ও ভাষা শেখা",
    heroTitleLine2: "আত্মবিশ্বাসের সাথে ইংরেজি বলুন।",
    heroTagline: "সহজ বাংলা ও হিন্দি ব্যাখ্যার সাথে সাবলীল ইংরেজি শিখুন।",
    heroDesc:
      "3D অ্যানিমেটেড AI টিউটর, বাস্তবসম্মত ভয়েস কল, ৬০-সেকেন্ড Fluency X-Ray, বাংলা ও হিন্দি কোচিং এবং ১২০টি কাঠামোবদ্ধ CEFR লেসনসহ আপনার নেটিভ অ্যান্ড্রয়েড ইংলিশ কোচ।",
    heroBtnDownload: "APK ডাউনলোড করুন",
    heroBtnExplore: "ফিচার দেখুন",

    metaVersion: "ভার্সন",
    metaSize: "APK সাইজ",
    metaAndroid: "অ্যান্ড্রয়েড",
    metaReleased: "প্রকাশের তারিখ",

    phoneBadgeTop: "লাইভ ইমোশন AI",
    phoneBadgeBottom: "বাংলা ও हिन्दी সহায়তা",
    phoneHudTutor: "Clara • 3D টিউটর",
    phoneHudLive: "● তাৎক্ষণিক",
    phoneEmotion: "💛 আন্তরিক ও যত্নশীল",
    phoneSwitch: "↻ পরিবর্তন",
    phoneUserMsg: "আজ ইংরেজি বলতে আমার একটু নার্ভাস লাগছে।",
    phoneAiMsg: "😊 আমি একদম বুঝতে পারছি — এটা খুবই স্বাভাবিক! আজ অনুশীলন শুরু করেই আপনি দারুণ কাজ করছেন।",
    phoneTipText: "চিন্তা নেই, আপনি দারুণ করছেন!",
    phoneTipPlay: "🔊 শুনুন",
    phoneMicPill: "🎙️ মাইক: EN • বাংলা • हिन्दी",

    dlEyebrow: "অফিসিয়াল অ্যান্ড্রয়েড প্যাকেজ",
    dlTitlePre: "ডাউনলোড করুন ",
    dlTitleGrad: "সর্বশেষ রিলিজ",
    dlSub:
      "যাচাইকৃত প্যাকেজ তথ্য, ভার্সন ইতিহাস, চেকসাম, সাবস্ক্রিপশন তথ্য এবং ইনস্টলেশন গাইড — সরাসরি অফিসিয়াল অ্যাডমিন থেকে।",
    dlLatestVersion: "সর্বশেষ ভার্সন",
    dlFileSize: "ফাইল সাইজ",
    dlReleaseDate: "প্রকাশের তারিখ",
    dlCompatibility: "সামঞ্জস্যতা",
    dlChecksumTitle: "SHA-256 নিরাপত্তা চেকসাম",
    dlChecksumEmpty:
      "এখনো প্রকাশিত হয়নি — অ্যাডমিন যাচাইকৃত APK আপলোড করলে এখানে স্বয়ংক্রিয়ভাবে দেখা যাবে।",
    dlStatusReady: "যাচাইকৃত HTTPS রিলিজ প্রস্তুত: v{version} ({size})। শুরু করতে ডাউনলোড বোতামে ট্যাপ করুন।",
    dlStatusMissing:
      "APK ডাউনলোড URL এখনো সেট করা হয়নি। অ্যাডমিন ড্যাশবোর্ডে সাইন ইন করে আসল APK আপলোড করুন বা যাচাইকৃত HTTPS লিংক দিন।",
    dlProgressPrep: "ডাউনলোড প্রস্তুত হচ্ছে...",
    dlProgressConnect: "যাচাইকৃত ডাউনলোড সার্ভারে সংযুক্ত হচ্ছে...",
    dlProgressChunk: "ডাউনলোড হচ্ছে {received} / {total} MB",
    dlProgressStream: "ডাউনলোড হচ্ছে {received} MB...",
    dlProgressSaved: "সংরক্ষিত: {fileName}",
    dlProgressBrowserLabel: "আপনার ব্রাউজারের ডাউনলোড ম্যানেজারে যাচাইকৃত APK লিংক খোলা হয়েছে।",
    dlProgressBrowserBadge: "ব্রাউজার",
    dlBtnMain: "সর্বশেষ APK ডাউনলোড করুন",
    dlWhatsNewTitle: "নতুন যা থাকছে: ",
    dlHistoryTitle: "ভার্সন ইতিহাস",
    dlPlansNoteTitle: "প্রিপেইড UPI প্ল্যান (অটো-ডেবিট নেই)",
    dlPlansNoteBody:
      "নতুন অ্যাকাউন্টের জন্য ₹১-এ ১ দিন ট্রায়াল (এককালীন), সাপ্তাহিক ₹৪৯, মাসিক ₹৯৯, বা বার্ষিক ₹৭৯৯ — অ্যাপের ভিতর সার্ভার-যাচাইকৃত FamGateway UPI।",

    step1Title: "APK ডাউনলোড করুন",
    step1Desc: "উপরের ডাউনলোড বোতামে ট্যাপ করে যাচাইকৃত অ্যান্ড্রয়েড ইনস্টলার ফোনে সেভ করুন।",
    step2Title: "ব্রাউজার ইনস্টল অনুমতি দিন",
    step2Desc: "অ্যান্ড্রয়েড চাইলে ব্রাউজার সেটিংস থেকে এই অফিসিয়াল ফাইলের জন্য Allow from this source চালু করুন।",
    step3Title: "ইনস্টল করে খুলুন",
    step3Desc: "ডাউনলোড নোটিফিকেশন থেকে SpeakMateAI.apk খুলে Install-এ ট্যাপ করুন, তারপর অ্যাপ চালু করুন।",
    step4Title: "সাইন ইন করে বলুন",
    step4Desc: "Google দিয়ে নিরাপদে সাইন ইন করুন, EN / বাংলা / हिन्दी বেছে নিন এবং বলা শুরু করুন।",

    featuresEyebrow: "ফ্লুয়েন্সির জন্য নির্মিত",
    featuresTitlePre: "স্বাভাবিকভাবে কথা বলার জন্য ",
    featuresTitleGrad: "সবকিছু এক অ্যাপে",
    featuresSub:
      "রিয়েল-টাইম AI কথোপকথন, বাংলা ও হিন্দি ভয়েস সহায়তা, কাঠামোবদ্ধ লেসন এবং স্পিচ বিশ্লেষণ — একটি নেটিভ অ্যান্ড্রয়েড অ্যাপে।",

    shotsEyebrow: "অ্যাপের ভিতরে",
    shotsTitlePre: "দেখুন ",
    shotsTitleGrad: "SpeakMate AI",
    shotsTitlePost: " স্ক্রিনসমূহ",
    shotsSub:
      "মোবাইলে পাশে সোয়াইপ করুন বা বড় করে দেখতে যেকোনো কার্ডে ট্যাপ করুন।",
    shotsEmpty: "এখনো কোনো স্ক্রিনশট যোগ করা হয়নি। অ্যাডমিন ড্যাশবোর্ড থেকে লাইভ স্ক্রিনশট আপলোড করা যাবে।",
    shotScreenTag: "স্ক্রিন {num}",
    lightboxTitleDefault: "স্ক্রিনশট প্রিভিউ",
    lightboxPrev: "← পূর্ববর্তী",
    lightboxNext: "পরবর্তী →",
    lightboxCloseLabel: "প্রিভিউ বন্ধ করুন",
    galleryPrevLabel: "পূর্ববর্তী স্ক্রিনশট",
    galleryNextLabel: "পরবর্তী স্ক্রিনশট",

    aboutEyebrow: "অ্যাপ সম্পর্কে",
    aboutTitlePre: "দৈনন্দিন জীবনের জন্য ",
    aboutTitleGrad: "নির্মিত",
    aboutSub: "ভয় বা জড়তা ছাড়াই মানবিক ও সহজ ইংরেজি বলার অনুশীলন।",
    aboutOverviewTitle: "অ্যাপ্লিকেশন পরিচিতি",
    aboutMissionTitle: "লক্ষ্য ও উদ্দেশ্য",
    aboutWhyTitle: "কেন SpeakMate AI ডাউনলোড করবেন?",

    faqEyebrow: "সহায়ক উত্তর",
    faqTitlePre: "সচরাচর জিজ্ঞাসিত ",
    faqTitleGrad: "প্রশ্নাবলী",
    faqSub: "ডাউনলোড, ইনস্টলেশন, সাবস্ক্রিপশন এবং নিরাপদ ব্যবহারের স্পষ্ট তথ্য।",

    trustEyebrow: "বিশ্বাস ও স্বচ্ছতা",
    trustTitlePre: "স্পষ্ট নীতিমালা ও ",
    trustTitleGrad: "অফিসিয়াল সাপোর্ট",
    trustSub:
      "কোনো ভুয়া ব্যাজ বা বানানো সংখ্যা নয় — শুধুমাত্র স্বচ্ছ নীতিমালা এবং আসল ডেভেলপার যোগাযোগের তথ্য।",
    tabPrivacy: "গোপনীয়তা নীতি",
    tabTerms: "শর্তাবলী",
    tabRefund: "রিফান্ড ও বাতিলকরণ",
    tabContact: "যোগাযোগ ও সাপোর্ট",
    contactTitle: "যোগাযোগ ও অফিসিয়াল সাপোর্ট",
    contactBody:
      "{appName} ইনস্টল, কোনো সমস্যা জানানো বা অ্যাকাউন্ট/ডেটা সংক্রান্ত সহায়তার জন্য নিচের অফিসিয়াল ডেভেলপার তথ্যে যোগাযোগ করুন।",
    contactEmailLabel: "সাপোর্ট ইমেইল",
    contactPackageLabel: "অফিসিয়াল প্যাকেজ আইডি",
    contactDeveloperLabel: "ডেভেলপার",

    footerDesc:
      "SpeakMate AI-এর অফিসিয়াল অ্যান্ড্রয়েড ডাউনলোড হাব — ইংরেজি, বাংলা ও হিন্দি সহায়তাসহ সাবলীল কথোপকথন।",
    footerNavTitle: "দ্রুত নেভিগেশন",
    footerLegalTitle: "আইনি তথ্য",
    footerSupportTitle: "অফিসিয়াল সাপোর্ট",
    footerHome: "হোম",
    footerAdmin: "অ্যাডমিন কনসোল",
    footerPackagePrefix: "প্যাকেজ: ",
    footerSupportInfo: "সাপোর্ট তথ্য",
    footerCopyright: "© {year} {holder}। সর্বস্বত্ব সংরক্ষিত।",
    footerOfficial: "অফিসিয়াল ওয়েবসাইট • {brand}",

    toastNoUrl: "এখনো কোনো যাচাইকৃত APK ডাউনলোড URL প্রকাশিত হয়নি। অ্যাডমিন ড্যাশবোর্ডে এটি সেট করুন।",
    toastDownloadDone: "ডাউনলোড সম্পন্ন: {fileName}। ইনস্টল করতে অ্যান্ড্রয়েডে ফাইলটিতে ট্যাপ করুন।",
    toastDownloadHandoff: "ডাউনলোড আপনার ব্রাউজারে পাঠানো হয়েছে। অগ্রগতির জন্য Downloads নোটিফিকেশন দেখুন।",

    whatsNew: [
      "সংরক্ষিত পছন্দসহ সম্পূর্ণ ইংরেজি, বাংলা ও হিন্দি (हिन्दी) ভাষা পরিবর্তনের সুবিধা।",
      "লাইভ মুখের অভিব্যক্তিসহ এমেরাল্ড-স্টাইলের 3D অ্যানিমেটেড AI টিউটর।",
      "সব AI টিউটরে ইংরেজি, বাংলা ও হিন্দি ব্যাখ্যাসহ মানবিক দৈনন্দিন কথোপকথন।",
      "টিউটর ও ভয়েস কলে ব্যাখ্যার সাথে ট্যাপ-টু-হিয়ার উচ্চারণ প্লেব্যাক।"
    ],
    features: [
      {
        icon: "sparkles",
        title: "3D অ্যানিমেটেড AI টিউটর",
        description: "Clara, Aria, Leo বা Zara-এর সাথে রিয়েল-টাইম লিপ সিঙ্ক, চোখের পলক এবং লাইভ আবেগসহ সামনাসামনি অনুশীলন করুন।"
      },
      {
        icon: "phone",
        title: "বাস্তবসম্মত HD ভয়েস কল",
        description: "তাৎক্ষণিক উত্তর, লাইভ ক্যাপশন, ট্যাপ-টু-ইন্টারাপ্ট মাইক এবং 0.8x ধীর রিপ্লেসহ হ্যান্ডস-ফ্রি ভয়েস কল।"
      },
      {
        icon: "globe",
        title: "বাংলা ও হিন্দি ভাষা সেতু",
        description: "সহজ বাংলা ও হিন্দি ব্যাখ্যা, দ্বিভাষিক ভয়েস এবং এক ট্যাপেই ভাষা পরিবর্তনের সুবিধাসহ ইংরেজি শিখুন।"
      },
      {
        icon: "activity",
        title: "৬০-সেকেন্ড Fluency X-Ray",
        description: "এক মিনিট কথা রেকর্ড করে বলার গতি (WPM), ফিলার শব্দ, গ্রামার ও আত্মবিশ্বাসের তাৎক্ষণিক রিপোর্ট পান।"
      },
      {
        icon: "book",
        title: "১২০-লেসন CEFR কোর্স",
        description: "A1 থেকে C2 পর্যন্ত ১০টি ব্যবহারিক বিভাগে সাজানো লেসন, কুইজ ও অফলাইন সংরক্ষণ সুবিধা।"
      },
      {
        icon: "layers",
        title: "গ্রামার মাস্টার ও AI সহায়ক",
        description: "ইংরেজি, বাংলা ও হিন্দি নোট, অনুশীলন ড্রিল এবং AI ব্যাখ্যাসহ ১৬টি গ্রামার টপিক।"
      },
      {
        icon: "bookmark",
        title: "স্মার্ট শব্দভান্ডার বিল্ডার",
        description: "উচ্চারণ, মাতৃভাষার অর্থ, সমার্থক শব্দ, ফ্ল্যাশকার্ড এবং স্পেসড-রিপিটিশন রিভিউ।"
      },
      {
        icon: "headphones",
        title: "রিডিং ও লিসেনিং ল্যাব",
        description: "TTS গতি নিয়ন্ত্রণ, ট্যাপ-টু-ট্রান্সলেট এবং কুইজসহ গ্রেডেড A1–C1 গল্প।"
      }
    ],
    faqs: [
      {
        question: "SpeakMate AI APK কীভাবে ডাউনলোড করব?",
        answer: "এই পেজের উপরে বা ডাউনলোড সেকশনে থাকা 'APK ডাউনলোড করুন' বোতামে ট্যাপ করুন। অ্যাডমিনের প্রকাশিত যাচাইকৃত HTTPS লিংক থেকে ডাউনলোড শুরু হবে।"
      },
      {
        question: "আমার অ্যান্ড্রয়েড ফোনে APK কীভাবে ইনস্টল করব?",
        answer: "ডাউনলোড শেষ হলে Downloads ফোল্ডার বা নোটিফিকেশন থেকে SpeakMateAI.apk-এ ট্যাপ করুন। প্রয়োজন হলে ব্রাউজারের জন্য \"Allow from this source\" চালু করে Install চাপুন এবং Google দিয়ে সাইন ইন করুন।"
      },
      {
        question: "SpeakMate AI কোন কোন ভাষা সমর্থন করে?",
        answer: "SpeakMate AI অ্যাপ, ওয়েবসাইট এবং AI টিউটরে ইংরেজি, বাংলা এবং হিন্দি (हिन्दी) সমর্থন করে। আপনার নির্বাচিত ভাষা স্বয়ংক্রিয়ভাবে সংরক্ষিত থাকে।"
      },
      {
        question: "SpeakMate AI কি ফ্রি, এবং সাবস্ক্রিপশন প্ল্যান কীভাবে কাজ করে?",
        answer: "হ্যাঁ। এতে প্রতিদিন ফ্রি AI অনুশীলন, মূল CEFR লেসন, গ্রামার মাস্টার, শব্দভান্ডার বিল্ডার এবং রিডিং ল্যাব রয়েছে। ঐচ্ছিক প্রিপেইড UPI পাসে নতুন অ্যাকাউন্টের জন্য ₹১ (১ দিন ট্রায়াল), সাপ্তাহিক ₹৪৯, মাসিক ₹৯৯ এবং বার্ষিক ₹৭৯৯ রয়েছে — কোনো অটো-ডেবিট নেই।"
      },
      {
        question: "নতুন ভার্সনে আপডেট করব কীভাবে?",
        answer: "অ্যাপের ভিতরের স্বয়ংক্রিয় আপডেট চেকার নতুন প্রকাশিত ভার্সন থাকলে জানিয়ে দেয় এবং প্যাকেজ ও সিগনেচার যাচাই করে ইনস্টলার চালু করে। এছাড়া এই অফিসিয়াল ওয়েবসাইট থেকেও যেকোনো সময় নতুন APK ডাউনলোড করে ইনস্টল করতে পারবেন।"
      },
      {
        question: "অফিসিয়াল SpeakMate AI APK কি ইনস্টল করা নিরাপদ?",
        answer: "শুধুমাত্র এই অফিসিয়াল ওয়েবসাইট (https://gen-lang-client-0077075850.web.app/) থেকে APK ডাউনলোড করুন এবং প্যাকেজ আইডি (com.aistudio.speakmate.kqzmxp) ও প্রকাশিত SHA-256 চেকসাম মিলিয়ে নিন।"
      },
      {
        question: "কোন অ্যান্ড্রয়েড ভার্সন ও পারমিশন প্রয়োজন?",
        answer: "SpeakMate AI Android 7.0 (API 24) থেকে Android 16 (API 36) পর্যন্ত চলে। ভয়েস কল, টিউটর ও Fluency X-Ray-এর জন্য মাইক্রোফোন প্রয়োজন; রিডিং, গ্রামার, ভোকাবুলারি ও টেক্সট চ্যাট মাইক ছাড়াই চলে।"
      },
      {
        question: "আমার ভয়েস এবং অ্যাকাউন্ট ডেটা কীভাবে সুরক্ষিত থাকে?",
        answer: "Firebase Authentication-এর মাধ্যমে Google Sign-In এবং প্রতি-ব্যবহারকারী Firebase Firestore নিয়মে শেখার অগ্রগতি সংরক্ষিত থাকে। শুধুমাত্র আপনি মাইক ট্যাপ করলে ভয়েস চালু হয়। ডেটা বা অ্যাকাউন্ট মুছতে ishanmukherjee60@gmail.com-এ ইমেইল করুন।"
      }
    ],
    aboutOverview:
      "SpeakMate AI নেটিভ অ্যান্ড্রয়েডে Kotlin এবং Jetpack Compose দিয়ে তৈরি, যাতে ইংরেজি বলার অনুশীলন সহজ, আন্তরিক এবং আনন্দদায়ক হয় — বিশেষ করে বাংলা ও হিন্দি ভাষী শিক্ষার্থীদের জন্য।",
    aboutMission:
      "রোবটিক বইয়ের মুখস্থ পড়ার বদলে আন্তরিক AI কথোপকথনের মাধ্যমে শিক্ষার্থীদের আত্মবিশ্বাস বাড়ানো এবং ইংরেজি, বাংলা ও হিন্দিতে স্পষ্ট ব্যাখ্যা দেওয়া।",
    aboutBenefits: [
      "প্রতিদিন মাত্র ৫ মিনিট পেলেই জড়তাহীন ইংরেজি বলার অনুশীলন।",
      "বাংলা ও হিন্দি ব্যাখ্যার সাথে দৈনন্দিন ইংরেজি শেখার সহজ পদ্ধতি।",
      "অন-ডিভাইস স্পিচ রিকগনিশন, TTS গতি নিয়ন্ত্রণ ও অফলাইন লেসন সেভ।",
      "স্বচ্ছ প্যাকেজ তথ্য, আসল রিলিজ নোট এবং কোনো অতিরঞ্জিত পরিসংখ্যান নেই।"
    ],
    legal: {
      privacyPolicy:
        "SpeakMate AI আপনার গোপনীয়তাকে সম্মান করে। Firebase Authentication-এর মাধ্যমে Google Sign-In ব্যবহার করা হয়। আপনার শেখার অগ্রগতি ও সেভ করা শব্দ Firebase Firestore-এ সুরক্ষিত থাকে। শুধুমাত্র আপনি মাইক্রোফোন বোতামে ট্যাপ করলেই ভয়েস ব্যবহার হয়। আমরা কখনোই ব্যক্তিগত তথ্য বিক্রি করি না। ডেটা বা অ্যাকাউন্ট ডিলিটের জন্য সাপোর্ট ইমেইলে যোগাযোগ করুন।",
      termsConditions:
        "SpeakMate AI (com.aistudio.speakmate.kqzmxp) ব্যবহার করে আপনি এটি শুধুমাত্র ব্যক্তিগত ও বৈধ শিক্ষামূলক কাজে ব্যবহার করতে সম্মত হচ্ছেন। AI-ভিত্তিক টিপস অনুশীলনের সহায়তার জন্য দেওয়া হয়। অফিসিয়াল APK-এর পরিবর্তিত কপি পুনর্বিতরণ করা যাবে না।",
      refundPolicy:
        "ফ্রি অংশে কোনো চার্জ নেই। প্রিপেইড UPI পাসগুলো (₹১ ট্রায়াল, ₹৪৯ সাপ্তাহিক, ₹৯৯ মাসিক, ₹৭৯৯ বার্ষিক) এককালীন পেমেন্ট — কখনোই অটো-ডেবিট হয় না। বিলিং বা রিফান্ড সহায়তার জন্য আপনার অর্ডার আইডিসহ সাপোর্ট ইমেইলে যোগাযোগ করুন।"
    }
  },

  hi: {
    metaTitle: "{appName} — आधिकारिक Android ऐप डाउनलोड (v{version})",
    metaDescription:
      "आधिकारिक SpeakMate AI Android ऐप डाउनलोड करें। 3D एनिमेटेड AI ट्यूटर, HD वॉइस कॉल, बांग्ला और हिन्दी कोचिंग, Fluency X-Ray और 120 CEFR लेसन के साथ अंग्रेज़ी बोलने का अभ्यास करें।",
    skipToContent: "मुख्य सामग्री पर जाएँ",
    brandBadge: "Android",
    langSwitcherLabel: "भाषा",

    navDownload: "डाउनलोड",
    navFeatures: "फ़ीचर्स",
    navScreenshots: "स्क्रीनशॉट",
    navAbout: "परिचय",
    navFaq: "FAQ",
    navTrust: "सुरक्षा",
    navDownloadApk: "APK डाउनलोड",
    navAboutApp: "ऐप के बारे में",
    navPrivacySupport: "गोपनीयता व सहायता",
    navAdminDashboard: "एडमिन डैशबोर्ड",
    toggleThemeTitle: "डार्क या लाइट थीम बदलें",
    openAdminTitle: "एडमिनिस्ट्रेटर डैशबोर्ड खोलें",
    openMenuLabel: "नेविगेशन मेनू खोलें",

    heroReleasePill: "आधिकारिक रिलीज़",
    heroCategoryDefault: "शिक्षा और भाषा सीखना",
    heroTitleLine2: "आत्मविश्वास से अंग्रेज़ी बोलें।",
    heroTagline: "सरल हिन्दी और বাংলা स्पष्टता के साथ सहज अंग्रेज़ी सीखें।",
    heroDesc:
      "3D एनिमेटेड AI ट्यूटर, वास्तविक HD वॉइस कॉल, 60-सेकंड Fluency X-Ray, हिन्दी और বাংলা कोचिंग तथा 120 CEFR लेसन के साथ आपका नेटिव Android इंग्लिश कोच।",
    heroBtnDownload: "APK डाउनलोड करें",
    heroBtnExplore: "फ़ीचर्स देखें",

    metaVersion: "वर्ज़न",
    metaSize: "APK साइज़",
    metaAndroid: "Android",
    metaReleased: "रिलीज़ तिथि",

    phoneBadgeTop: "लाइव इमोशन AI",
    phoneBadgeBottom: "हिन्दी व বাংলা सहायता",
    phoneHudTutor: "Clara • 3D ट्यूटर",
    phoneHudLive: "● तुरंत",
    phoneEmotion: "💛 सहज और सहायक",
    phoneSwitch: "↻ बदलें",
    phoneUserMsg: "आज मुझे अंग्रेज़ी बोलने में थोड़ी घबराहट हो रही है।",
    phoneAiMsg: "😊 मैं बिल्कुल समझती हूँ — यह सामान्य बात है! आज अभ्यास शुरू करके आप बहुत अच्छा कर रहे हैं।",
    phoneTipText: "चिंता न करें, आप बढ़िया कर रहे हैं!",
    phoneTipPlay: "🔊 सुनें",
    phoneMicPill: "🎙️ माइक: EN • हिन्दी • বাংলা",

    dlEyebrow: "आधिकारिक Android पैकेज",
    dlTitlePre: "डाउनलोड करें ",
    dlTitleGrad: "नवीनतम रिलीज़",
    dlSub:
      "सत्यापित पैकेज जानकारी, वर्ज़न इतिहास, चेकसम, सब्सक्रिप्शन विवरण और इंस्टॉलेशन गाइड — सीधे आधिकारिक एडमिन से।",
    dlLatestVersion: "नवीनतम वर्ज़न",
    dlFileSize: "फ़ाइल साइज़",
    dlReleaseDate: "रिलीज़ तिथि",
    dlCompatibility: "संगतता",
    dlChecksumTitle: "SHA-256 सुरक्षा चेकसम",
    dlChecksumEmpty:
      "अभी प्रकाशित नहीं हुआ — एडमिन द्वारा सत्यापित APK अपलोड करने पर यह अपने-आप दिखाई देगा।",
    dlStatusReady: "सत्यापित HTTPS रिलीज़ तैयार है: v{version} ({size})। शुरू करने के लिए डाउनलोड बटन पर टैप करें।",
    dlStatusMissing:
      "APK डाउनलोड URL अभी कॉन्फ़िगर नहीं है। एडमिन डैशबोर्ड में साइन इन करके असली APK अपलोड करें या सत्यापित HTTPS लिंक दर्ज करें।",
    dlProgressPrep: "डाउनलोड तैयार हो रहा है...",
    dlProgressConnect: "सत्यापित डाउनलोड होस्ट से जुड़ रहा है...",
    dlProgressChunk: "डाउनलोड हो रहा है {received} / {total} MB",
    dlProgressStream: "डाउनलोड हो रहा है {received} MB...",
    dlProgressSaved: "सेव हुआ: {fileName}",
    dlProgressBrowserLabel: "आपके ब्राउज़र डाउनलोड मैनेजर में सत्यापित APK लिंक खोला गया।",
    dlProgressBrowserBadge: "ब्राउज़र",
    dlBtnMain: "नवीनतम APK डाउनलोड करें",
    dlWhatsNewTitle: "नया क्या है: ",
    dlHistoryTitle: "वर्ज़न इतिहास",
    dlPlansNoteTitle: "प्रीपेड UPI प्लान (ऑटो-डेबिट नहीं)",
    dlPlansNoteBody:
      "नए खातों के लिए ₹1 में 1-दिन का ट्रायल (एकबारगी), साप्ताहिक ₹49, मासिक ₹99, या वार्षिक ₹799 — ऐप के अंदर सर्वर-सत्यापित FamGateway UPI।",

    step1Title: "APK डाउनलोड करें",
    step1Desc: "ऊपर दिए गए डाउनलोड बटन पर टैप कर सत्यापित Android इंस्टॉलर अपने फ़ोन में सेव करें।",
    step2Title: "ब्राउज़र इंस्टॉल की अनुमति दें",
    step2Desc: "यदि Android पूछे, तो इस आधिकारिक फ़ाइल के लिए ब्राउज़र सेटिंग में Allow from this source चालू करें।",
    step3Title: "इंस्टॉल कर खोलें",
    step3Desc: "डाउनलोड नोटिफिकेशन से SpeakMateAI.apk खोलें, Install पर टैप करें और ऐप लॉन्च करें।",
    step4Title: "साइन इन कर बोलें",
    step4Desc: "Google से सुरक्षित साइन इन करें, EN / हिन्दी / বাংলা चुनें और अभ्यास शुरू करें।",

    featuresEyebrow: "फ़्लुएंसी के लिए निर्मित",
    featuresTitlePre: "स्वाभाविक बोलने के लिए ",
    featuresTitleGrad: "सब कुछ एक ऐप में",
    featuresSub:
      "रियल-टाइम AI बातचीत, हिन्दी और बांग्ला वॉइस स्पष्टता, संरचित लेसन और स्पीच विश्लेषण — एक ही नेटिव Android ऐप में।",

    shotsEyebrow: "ऐप की झलक",
    shotsTitlePre: "देखें ",
    shotsTitleGrad: "SpeakMate AI",
    shotsTitlePost: " स्क्रीन",
    shotsSub:
      "मोबाइल पर स्वाइप करें या फ़ुल-स्क्रीन प्रीव्यू देखने के लिए किसी भी कार्ड पर टैप करें।",
    shotsEmpty: "अभी कोई स्क्रीनशॉट नहीं जोड़ा गया है। एडमिन डैशबोर्ड से लाइव स्क्रीनशॉट अपलोड किए जा सकते हैं।",
    shotScreenTag: "स्क्रीन {num}",
    lightboxTitleDefault: "स्क्रीनशॉट प्रीव्यू",
    lightboxPrev: "← पिछला",
    lightboxNext: "अगला →",
    lightboxCloseLabel: "प्रीव्यू बंद करें",
    galleryPrevLabel: "पिछला स्क्रीनशॉट",
    galleryNextLabel: "अगला स्क्रीनशॉट",

    aboutEyebrow: "ऐप के बारे में",
    aboutTitlePre: "दैनिक जीवन के लिए ",
    aboutTitleGrad: "डिज़ाइन किया गया",
    aboutSub: "बिना झिझक या दबाव के सहज और वास्तविक अंग्रेज़ी बोलने का अभ्यास।",
    aboutOverviewTitle: "ऐप परिचय",
    aboutMissionTitle: "लक्ष्य और उद्देश्य",
    aboutWhyTitle: "SpeakMate AI क्यों डाउनलोड करें?",

    faqEyebrow: "सहायक उत्तर",
    faqTitlePre: "अक्सर पूछे जाने वाले ",
    faqTitleGrad: "प्रश्न",
    faqSub: "डाउनलोड, इंस्टॉलेशन, सब्सक्रिप्शन और सुरक्षित उपयोग के बारे में स्पष्ट जानकारी।",

    trustEyebrow: "विश्वास और पारदर्शिता",
    trustTitlePre: "स्पष्ट नीतियाँ और ",
    trustTitleGrad: "आधिकारिक सहायता",
    trustSub:
      "कोई नक़ली बैज या बनाए हुए आँकड़े नहीं — केवल सीधी नीतियाँ और वास्तविक डेवलपर संपर्क जानकारी।",
    tabPrivacy: "गोपनीयता नीति",
    tabTerms: "नियम और शर्तें",
    tabRefund: "रिफ़ंड व रद्दीकरण",
    tabContact: "संपर्क और सहायता",
    contactTitle: "संपर्क और आधिकारिक सहायता",
    contactBody:
      "{appName} इंस्टॉल करने, समस्या बताने या खाता/डेटा सहायता के लिए नीचे दिए गए आधिकारिक डेवलपर विवरण पर संपर्क करें।",
    contactEmailLabel: "सपोर्ट ईमेल",
    contactPackageLabel: "आधिकारिक पैकेज आईडी",
    contactDeveloperLabel: "डेवलपर",

    footerDesc:
      "SpeakMate AI का आधिकारिक Android डाउनलोड हब — अंग्रेज़ी, हिन्दी और বাংলা सहायता के साथ सहज बोलने का अभ्यास।",
    footerNavTitle: "त्वरित नेविगेशन",
    footerLegalTitle: "कानूनी",
    footerSupportTitle: "आधिकारिक सहायता",
    footerHome: "होम",
    footerAdmin: "एडमिन कंसोल",
    footerPackagePrefix: "पैकेज: ",
    footerSupportInfo: "सहायता जानकारी",
    footerCopyright: "© {year} {holder}। सर्वाधिकार सुरक्षित।",
    footerOfficial: "आधिकारिक वेबसाइट • {brand}",

    toastNoUrl: "अभी कोई सत्यापित APK डाउनलोड URL प्रकाशित नहीं किया गया है। कृपया इसे एडमिन डैशबोर्ड में कॉन्फ़िगर करें।",
    toastDownloadDone: "डाउनलोड पूरा हुआ: {fileName}। इंस्टॉल करने के लिए Android पर फ़ाइल टैप करें।",
    toastDownloadHandoff: "डाउनलोड आपके ब्राउज़र में शुरू कर दिया गया है। प्रगति के लिए Downloads नोटिफिकेशन देखें।",

    whatsNew: [
      "सहेजी गई पसंद के साथ अंग्रेज़ी, बांग्ला (বাংলা) और हिन्दी भाषा बदलने की पूरी सुविधा।",
      "लाइव चेहरे के भावों के साथ एमरल्ड-स्टाइल 3D एनिमेटेड AI ट्यूटर।",
      "सभी AI ट्यूटर में अंग्रेज़ी, हिन्दी और बांग्ला व्याख्याओं के साथ सहज बातचीत।",
      "ट्यूटर और वॉइस कॉल में उच्चारण सुनने के लिए टैप-टू-हियर ऑडियो।"
    ],
    features: [
      {
        icon: "sparkles",
        title: "3D एनिमेटेड AI ट्यूटर",
        description: "Clara, Aria, Leo या Zara के साथ रियल-टाइम लिप सिंक, पलकों और लाइव भावनाओं के साथ आमने-सामने अभ्यास करें।"
      },
      {
        icon: "phone",
        title: "वास्तविक HD वॉइस कॉल",
        description: "तुरंत उत्तर, लाइव कैप्शन, टैप-टू-इंटरप्ट माइक और 0.8x धीमे रिप्ले के साथ हैंड्स-फ़्री वॉइस कॉल।"
      },
      {
        icon: "globe",
        title: "हिन्दी व বাংলা भाषा सेतु",
        description: "सरल हिन्दी और बांग्ला व्याख्या, द्विभाषी वॉइस और तुरंत भाषा स्विच के साथ अंग्रेज़ी सीखें।"
      },
      {
        icon: "activity",
        title: "60-सेकंड Fluency X-Ray",
        description: "एक मिनट की स्पीच रिकॉर्ड कर बोलने की गति (WPM), फ़िलर शब्दों, व्याकरण और आत्मविश्वास की रिपोर्ट पाएँ।"
      },
      {
        icon: "book",
        title: "120-लेसन CEFR कोर्स",
        description: "A1 से C2 तक 10 व्यावहारिक श्रेणियों में संरचित लेसन, क्विज़ और ऑफ़लाइन सेविंग।"
      },
      {
        icon: "layers",
        title: "ग्रामर मास्टर और AI सहायक",
        description: "अंग्रेज़ी, हिन्दी और बांग्ला नोट्स, अभ्यास ड्रिल और AI व्याख्याओं के साथ 16 व्याकरण विषय।"
      },
      {
        icon: "bookmark",
        title: "स्मार्ट शब्दावली बिल्डर",
        description: "उच्चारण, मातृभाषा अर्थ, पर्यायवाची, फ़्लैशकार्ड और स्पेस्ड-रिपीटिशन रिव्यू।"
      },
      {
        icon: "headphones",
        title: "रीडिंग व लिसनिंग लैब",
        description: "TTS गति नियंत्रण, टैप-टू-ट्रांसलेट और क्विज़ के साथ ग्रेडेड A1–C1 कहानियाँ।"
      }
    ],
    faqs: [
      {
        question: "SpeakMate AI APK कैसे डाउनलोड करें?",
        answer: "इस पेज के ऊपर या डाउनलोड सेक्शन में 'APK डाउनलोड करें' बटन दबाएँ। एडमिन द्वारा प्रकाशित सत्यापित HTTPS लिंक से डाउनलोड शुरू होगा।"
      },
      {
        question: "अपने Android फ़ोन में APK कैसे इंस्टॉल करें?",
        answer: "डाउनलोड पूरा होने के बाद Downloads फ़ोल्डर या नोटिफिकेशन से SpeakMateAI.apk खोलें। ज़रूरत पड़ने पर \"Allow from this source\" चालू करें, Install टैप करें और Google से साइन इन करें।"
      },
      {
        question: "SpeakMate AI कौन सी भाषाएँ सपोर्ट करता है?",
        answer: "SpeakMate AI ऐप, वेबसाइट और AI ट्यूटर में अंग्रेज़ी, बांग्ला (বাংলা) और हिन्दी सपोर्ट करता है। आपकी चुनी हुई भाषा अपने-आप सेव रहती है।"
      },
      {
        question: "क्या SpeakMate AI फ़्री है और सब्सक्रिप्शन प्लान कैसे काम करते हैं?",
        answer: "हाँ। इसमें रोज़ाना फ़्री AI अभ्यास, मुख्य CEFR लेसन, ग्रामर मास्टर, शब्दावली बिल्डर और रीडिंग लैब शामिल हैं। वैकल्पिक प्रीपेड UPI पास में नए खातों के लिए ₹1 (1-दिन ट्रायल), साप्ताहिक ₹49, मासिक ₹99 और वार्षिक ₹799 शामिल हैं — कोई ऑटो-डेबिट नहीं।"
      },
      {
        question: "SpeakMate AI को नए वर्ज़न पर अपडेट कैसे करें?",
        answer: "ऐप में बिल्ट-इन Automatic Update Checker नया प्रकाशित वर्ज़न आने पर सूचना देता है और पैकेज व साइनिंग प्रमाणपत्र सत्यापित कर Android इंस्टॉलर खोलता है। आप कभी भी इस आधिकारिक वेबसाइट से नया APK डाउनलोड कर अपडेट कर सकते हैं।"
      },
      {
        question: "क्या आधिकारिक SpeakMate AI APK इंस्टॉल करना सुरक्षित है?",
        answer: "केवल इस आधिकारिक वेबसाइट (https://gen-lang-client-0077075850.web.app/) से APK डाउनलोड करें और पैकेज आईडी (com.aistudio.speakmate.kqzmxp) व प्रकाशित SHA-256 चेकसम की जाँच करें।"
      },
      {
        question: "कौन से Android वर्ज़न और अनुमतियाँ आवश्यक हैं?",
        answer: "SpeakMate AI Android 7.0 (API 24) से Android 16 (API 36) तक चलता है। वॉइस कॉल, ट्यूटर और Fluency X-Ray के लिए माइक आवश्यक है; रीडिंग, ग्रामर, शब्दावली और टेक्स्ट चैट बिना माइक चलते हैं।"
      },
      {
        question: "मेरी वॉइस रिकॉर्डिंग और खाता डेटा कैसे सुरक्षित रहते हैं?",
        answer: "साइन-इन Firebase Authentication के माध्यम से Google Sign-In उपयोग करता है और प्रगति प्रति-उपयोगकर्ता Firestore सुरक्षा नियमों के तहत सुरक्षित रहती है। माइक केवल आपके टैप करने पर ही चलता है। डेटा हटाने के लिए ishanmukherjee60@gmail.com पर ईमेल करें।"
      }
    ],
    aboutOverview:
      "SpeakMate AI नेटिव Android पर Kotlin और Jetpack Compose से बना है, ताकि अंग्रेज़ी बोलने का अभ्यास सहज, सहायक और आनंददायक बने — ख़ासकर हिन्दी और बांग्ला भाषी शिक्षार्थियों के लिए।",
    aboutMission:
      "रोबोटिक किताबी रटाई की जगह गर्मजोशी भरी AI बातचीत से आत्मविश्वास बढ़ाना और अंग्रेज़ी, हिन्दी व বাংলা में स्पष्ट व्याख्या देना।",
    aboutBenefits: [
      "जब भी 5 मिनट मिलें, बिना झिझक अंग्रेज़ी बोलने का अभ्यास।",
      "हिन्दी और बांग्ला स्पष्टता के साथ रोज़मर्रा की अंग्रेज़ी सीखने का आसान तरीक़ा।",
      "ऑन-डिवाइस स्पीच रिकग्निशन, TTS गति नियंत्रण और ऑफ़लाइन लेसन सेविंग।",
      "पारदर्शी पैकेज विवरण, ईमानदार रिलीज़ नोट्स और कोई बनावटी आँकड़े नहीं।"
    ],
    legal: {
      privacyPolicy:
        "SpeakMate AI आपकी गोपनीयता का सम्मान करता है। साइन-इन Firebase Authentication के माध्यम से Google Sign-In उपयोग करता है। आपकी प्रगति और सहेजे गए शब्द Firebase Firestore में सुरक्षित रहते हैं। माइक्रोफ़ोन केवल तभी उपयोग होता है जब आप स्वयं माइक बटन दबाते हैं। हम आपकी व्यक्तिगत जानकारी कभी नहीं बेचते।",
      termsConditions:
        "SpeakMate AI (com.aistudio.speakmate.kqzmxp) का उपयोग कर आप इसे केवल व्यक्तिगत शैक्षिक उद्देश्य के लिए उपयोग करने की सहमति देते हैं। AI सुझाव अभ्यास सहायता के लिए हैं। आधिकारिक APK की संशोधित प्रति वितरित करना वर्जित है।",
      refundPolicy:
        "फ़्री सुविधाओं का कोई शुल्क नहीं है। प्रीपेड UPI पास (₹1 ट्रायल, ₹49 साप्ताहिक, ₹99 मासिक, ₹799 वार्षिक) एकबारगी भुगतान हैं — कभी ऑटो-डेबिट नहीं होते। बिलिंग या रिफ़ंड सहायता के लिए अपने ऑर्डर आईडी के साथ सपोर्ट ईमेल पर संपर्क करें।"
    }
  }
};

export function normalizeLang(raw) {
  const value = String(raw || "").trim().toLowerCase();
  if (value.startsWith("bn") || value === "bengali" || value === "bangla") return "bn";
  if (value.startsWith("hi") || value === "hindi") return "hi";
  return "en";
}

export function detectInitialLanguage() {
  try {
    const saved = localStorage.getItem(LANG_STORAGE_KEY);
    if (saved && SUPPORTED_LANGS.includes(saved)) return saved;
  } catch {
    // Ignore storage access errors
  }
  if (typeof navigator !== "undefined") {
    const navLang = navigator.language || (Array.isArray(navigator.languages) ? navigator.languages[0] : "");
    return normalizeLang(navLang);
  }
  return "en";
}

export function saveLanguage(lang) {
  const normalized = normalizeLang(lang);
  try {
    localStorage.setItem(LANG_STORAGE_KEY, normalized);
  } catch {
    // Ignore storage access errors
  }
  return normalized;
}

export function getLocalePack(lang) {
  return TRANSLATIONS[normalizeLang(lang)] || TRANSLATIONS.en;
}

export function t(lang, key, vars = {}) {
  const pack = getLocalePack(lang);
  let text = pack[key] ?? TRANSLATIONS.en[key] ?? key;
  if (typeof text === "string") {
    for (const [k, v] of Object.entries(vars)) {
      text = text.replaceAll(`{${k}}`, String(v));
    }
  }
  return text;
}
