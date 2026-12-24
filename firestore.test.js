const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-speakmate-rules";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const STAFF_UID = "staff_uid_1";
const STAFF_AI_UID = "staff_ai_uid";
const ADMIN_UID = "admin_uid_1";
const ADMIN_EMAIL = "ishanmukherjee60@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, overrides = {}) {
  const now = new Date(Date.now() - 10000);
  return {
    userId: uid,
    username: "Alice",
    nativeLanguage: "Bengali",
    cefrLevel: "B1",
    xp: 0,
    streakDays: 1,
    lessonsCompletedCount: 0,
    speakingMinutes: 0,
    dailyGoalMinutes: 15,
    placementCompleted: false,
    onboardingDone: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validLessonProgress(lessonId = "lesson_1", overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    lessonId,
    category: "Beginner English",
    cefrLevel: "A1",
    completed: true,
    score: 92,
    feedback: "Great pronunciation!",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validSavedWord(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    word: "Eloquent",
    bengaliMeaning: "বাগ্মী / সাবলীল",
    englishDefinition: "Fluent or persuasive in speaking or writing.",
    exampleSentence: "She gave an eloquent speech at the conference.",
    category: "Public Speaking",
    cefrLevel: "B2",
    favorite: true,
    masteryLevel: 2,
    repetitions: 1,
    nextReviewEpochDay: 20450,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validTutorSession(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    mode: "TUTOR",
    scenario: "Job Interview",
    difficulty: "INTERMEDIATE",
    title: "Practice Interview",
    transcriptSummary: "Q: Tell me about yourself. A: I am an engineer.",
    messageCount: 6,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validFluencyReport(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    topic: "My Favorite Book",
    transcript: "I enjoy reading science fiction books every evening.",
    durationSeconds: 45,
    wordsPerMinute: 118,
    fillerWordCount: 1,
    overallScore: 84,
    fluencyScore: 82,
    grammarScore: 86,
    vocabularyScore: 84,
    confidenceScore: 83,
    strengths: ["Clear structure"],
    weaknesses: ["Minor hesitation"],
    correctedSentences: ["I enjoy reading science fiction every evening."],
    recommendations: ["Practice linking words."],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validGeneratedLesson(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    title: "Travel Basics",
    cefrLevel: "A2",
    goal: "Travel",
    topic: "Airport",
    durationMinutes: 10,
    introduction: "Intro",
    grammarSummary: "Present simple",
    vocabulary: ["boarding pass"],
    dialogueLines: ["Where is gate 4?"],
    exercises: ["Ask for directions"],
    speakingTask: "Practice checking in",
    completed: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validTestResult(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    testType: "GRAMMAR",
    title: "Grammar Check",
    score: 85,
    correctCount: 17,
    totalCount: 20,
    timeTakenSeconds: 180,
    recommendedLevel: "B1",
    summary: "Strong tense control",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAppConfig(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    maintenanceMode: false,
    maintenanceMessage: "Scheduled update",
    tutorEnabled: true,
    fluencyXRayEnabled: true,
    lessonGeneratorEnabled: true,
    aiTeacherEnabled: true,
    aiVoiceEnabled: true,
    leaderboardEnabled: true,
    courseEnabled: true,
    grammarEnabled: true,
    vocabularyEnabled: true,
    readingLabEnabled: true,
    assessmentsEnabled: true,
    subscriptionsEnabled: true,
    defaultCoachStyle: "IELTS",
    forceFastAiMode: true,
    globalBannerText: "Welcome to SpeakMate AI",
    defaultReminderHour: 19,
    updatedAt: now,
    ...overrides,
  };
}

function validWebsiteConfig(updatedBy, overrides = {}) {
  return {
    appName: "SpeakMate AI",
    versionName: "1.0.0",
    versionCode: 1,
    apkDownloadUrl: "https://example.com/app.apk",
    logoUrl: "assets/logo.png",
    supportEmail: "support@speakmate.app",
    updatedBy,
    updatedAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

async function seedSubscription(uid, data) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("subscriptions").doc(uid).set(data);
  });
}

async function seedActiveSubscription(uid, tier = "PREMIUM_MONTHLY") {
  await seedSubscription(uid, {
    userId: uid,
    tier,
    active: true,
    expiresAt: new Date(Date.now() + 7 * 24 * 60 * 60 * 1000),
  });
}

async function seedExpiredSubscription(uid, tier = "PREMIUM_WEEKLY") {
  await seedSubscription(uid, {
    userId: uid,
    tier,
    active: true,
    expiresAt: new Date(Date.now() - 60 * 1000),
  });
}

function primaryAdminDb(email = ADMIN_EMAIL) {
  return testEnv
    .authenticatedContext(ADMIN_UID, { email, email_verified: true })
    .firestore();
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot access protected data and can only read public plans and website_config/main", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("subscription_plans").doc("yearly").set({
      planId: "yearly",
      name: "Yearly Premium",
      priceInr: 799,
      durationDays: 365,
      dailyAiLimit: 300,
      active: true,
    });
    await db.collection("website_config").doc("main").set(validWebsiteConfig(ADMIN_UID));
    await db.collection("website_config").doc("other").set({ secret: true });
    await db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").set(validLessonProgress("l1"));
    await db.collection("users").doc(ALICE_UID).collection("saved_words").doc("w1").set(validSavedWord());
    await db.collection("users").doc(ALICE_UID).collection("tutor_sessions").doc("t1").set(validTutorSession());
    await db.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("f1").set(validFluencyReport());
    await db.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("g1").set(validGeneratedLesson());
    await db.collection("users").doc(ALICE_UID).collection("test_results").doc("r1").set(validTestResult());
  });

  await assertSucceeds(unauthDb.collection("subscription_plans").doc("yearly").get());
  await assertSucceeds(unauthDb.collection("subscription_plans").get());
  await assertSucceeds(unauthDb.collection("website_config").doc("main").get());
  await assertFails(unauthDb.collection("website_config").doc("other").get());

  for (const p of [
    unauthDb.collection("users").doc(ALICE_UID).get(),
    unauthDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").get(),
    unauthDb.collection("users").doc(ALICE_UID).collection("saved_words").doc("w1").get(),
    unauthDb.collection("users").doc(ALICE_UID).collection("tutor_sessions").doc("t1").get(),
    unauthDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("f1").get(),
    unauthDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("g1").get(),
    unauthDb.collection("users").doc(ALICE_UID).collection("test_results").doc("r1").get(),
    unauthDb.collection("admins").doc(STAFF_UID).get(),
    unauthDb.collection("announcements").doc("a1").get(),
    unauthDb.collection("app_config").doc("settings").get(),
    unauthDb.collection("leaderboard").doc(ALICE_UID).get(),
    unauthDb.collection("reported_problems").doc("rep_1").get(),
    unauthDb.collection("custom_lessons").doc("pub_1").get(),
    unauthDb.collection("custom_vocabulary").doc("v_1").get(),
    unauthDb.collection("custom_grammar").doc("g_1").get(),
    unauthDb.collection("subscriptions").doc(ALICE_UID).get(),
    unauthDb.collection("payment_orders").doc("fg_1").get(),
    unauthDb.collection("payment_transactions").doc("utr_1").get(),
    unauthDb.collection("payment_security_events").doc("ev_1").get(),
    unauthDb.collection("trial_claims").doc(ALICE_UID).get(),
    unauthDb.collection("pending_trial_locks").doc(ALICE_UID).get(),
    unauthDb.collection("pending_plan_locks").doc("lock_1").get(),
    unauthDb.collection("ai_daily_usage").doc(`${ALICE_UID}_2026-12-22`).get(),
    unauthDb.collection("ai_usage_reservations").doc("res_1").get(),
    unauthDb.collection("gamification_events").doc("ev_1").get(),
  ]) {
    await assertFails(p);
  }

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { createdAt: now, updatedAt: now })));
  await assertFails(unauthDb.collection("subscription_plans").doc("yearly").update({ priceInr: 1 }));
  await assertFails(unauthDb.collection("subscriptions").doc(ALICE_UID).set({ active: true }));
  await assertFails(unauthDb.collection("gamification_events").doc("x").set({ xp: 9999 }));
});

test("Users cannot self-grant Premium, escalate roles, seed fake XP, or bypass admin checks via forged claims or unverified email", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const forgedAdminDb = testEnv
    .authenticatedContext("attacker_1", {
      admin: true,
      role: "ADMIN",
      email: "attacker@example.com",
      email_verified: true,
    })
    .firestore();
  const unverifiedPrimaryDb = testEnv
    .authenticatedContext("attacker_2", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const missingVerifiedPrimaryDb = testEnv
    .authenticatedContext("attacker_3", {
      email: ADMIN_EMAIL,
    })
    .firestore();
  const adminDb = primaryAdminDb("IshanMukherjee60@gmail.com");
  const now = new Date(Date.now() - 1000);

  // Create-time entitlement, role, and gamification tampering denied
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { premiumActive: true })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { subscriptionTier: "PREMIUM_YEARLY" })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { subscriptionExpiresAt: new Date(Date.now() + 86400000) })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { role: "ADMIN" })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { role: "STAFF" })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { xp: 500 })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { streakDays: 99 })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { lessonsCompletedCount: 10 })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { speakingMinutes: 60 })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { placementCompleted: true })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { learningGoals: ["Valid", 12345] })));
  await assertFails(aliceDb.collection("users").doc("bad.id").set(validProfile("bad.id")));

  // Valid create allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      validProfile(ALICE_UID, { premiumActive: false, subscriptionTier: "NONE", role: "USER" })
    )
  );
  await assertSucceeds(adminDb.collection("users").doc(ADMIN_UID).set(validProfile(ADMIN_UID, { role: "ADMIN" })));

  // Update-time entitlement, role, and list element tampering denied
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ premiumActive: true, updatedAt: now }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ subscriptionTier: "PREMIUM_MONTHLY", updatedAt: now }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ role: "ADMIN", updatedAt: now }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ accountSuspended: true, updatedAt: now }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ isAdmin: true, updatedAt: now }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ learningGoals: ["Speaking", 999], updatedAt: now }));

  for (const untrustedDb of [forgedAdminDb, unverifiedPrimaryDb, missingVerifiedPrimaryDb]) {
    await assertFails(untrustedDb.collection("users").get());
    await assertFails(untrustedDb.collection("admins").doc("attacker_x").set({ userId: "attacker_x", role: "STAFF" }));
    await assertFails(untrustedDb.collection("app_config").doc("settings").set(validAppConfig()));
    await assertFails(untrustedDb.collection("website_config").doc("main").set(validWebsiteConfig("attacker")));
    await assertFails(untrustedDb.collection("subscriptions").doc(ALICE_UID).set({ active: true }));
  }
});

test("Active subscriber cannot manipulate gamification or leaderboard directly; full-element list validation enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = primaryAdminDb();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await seedActiveSubscription(ALICE_UID, "PREMIUM_MONTHLY");

  // Active subscriber CANNOT mutate authoritative gamification fields directly
  for (const patch of [
    { xp: 999, updatedAt: now },
    { streakDays: 50, updatedAt: now },
    { lastActiveDate: "2026-12-22", updatedAt: now },
    { lessonsCompletedCount: 25, updatedAt: now },
    { speakingMinutes: 120, updatedAt: now },
    { placementCompleted: true, updatedAt: now },
  ]) {
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).update(patch));
  }

  // Nobody (neither active subscriber nor Primary Admin) can create/update leaderboard directly from client
  for (const db of [aliceDb, adminDb]) {
    await assertFails(
      db.collection("leaderboard").doc(ALICE_UID).set({
        userId: ALICE_UID,
        username: "Alice",
        cefrLevel: "B1",
        xp: 99999,
        streakDays: 365,
        updatedAt: now,
      })
    );
  }

  // Active non-suspended subscriber CAN save/update/delete learning records and validate list elements thoroughly
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("lesson_1").set(validLessonProgress("lesson_1")));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("lesson_1").update({ score: 95, updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("saved_words").doc("word_1").set(validSavedWord()));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tutor_sessions").doc("tut_1").set(validTutorSession()));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("rep_1").set(validFluencyReport()));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("gen_1").set(validGeneratedLesson()));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("test_results").doc("res_1").set(validTestResult()));

  // Non-string element at index 1 MUST fail full-element validation
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("rep_bad").set(validFluencyReport({ strengths: ["Good", 42] })));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("gen_bad").set(validGeneratedLesson({ vocabulary: ["word", false] })));
  await assertFails(adminDb.collection("custom_lessons").doc("bad_list").set({
    title: "Bad List",
    category: "Basics",
    cefrLevel: "A1",
    introduction: "Intro",
    explanation: "Body",
    examples: ["Valid", { bad: true }],
    published: true,
    createdAt: now,
    updatedAt: now,
  }));

  // Active non-suspended subscriber CAN delete own history item
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("saved_words").doc("word_1").delete());

  // Safe profile settings remain editable
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    username: "Alice Updated",
    reminderHour: 21,
    leaderboardOptIn: true,
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("Suspended accounts with active subscriptions are blocked from learning writes, deletes, and paid content while preserving account/support/Primary Admin", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = primaryAdminDb();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await seedActiveSubscription(ALICE_UID, "PREMIUM_YEARLY");

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").set(validLessonProgress("l1"));
    await db.collection("users").doc(ALICE_UID).collection("saved_words").doc("w1").set(validSavedWord());
    await db.collection("custom_lessons").doc("pub_1").set({
      title: "Published Lesson",
      category: "Basics",
      cefrLevel: "A1",
      introduction: "Intro",
      explanation: "Body",
      examples: ["Hi"],
      published: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("custom_vocabulary").doc("v_1").set({
      word: "Brave",
      bengaliMeaning: "সাহসী",
      englishDefinition: "Showing courage",
      exampleSentence: "Be brave.",
      category: "Core",
      cefrLevel: "A2",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("custom_grammar").doc("g_1").set({
      title: "Articles",
      explanation: "Use a/an/the",
      bengaliExplanation: "a/an/the ব্যবহার",
      examples: ["a book"],
      createdAt: now,
      updatedAt: now,
    });
  });

  // Primary Admin suspends Alice (active subscription remains)
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).update({
    accountSuspended: true,
    suspensionReason: "Abuse detected",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Suspended user keeps read-only history, billing, settings, and support report submission
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").get());
  await assertSucceeds(aliceDb.collection("subscriptions").doc(ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    reminderEnabled: true,
    updatedAt: new Date(Date.now() - 400),
  }));
  await assertSucceeds(aliceDb.collection("reported_problems").doc("rep_appeal").set({
    userId: ALICE_UID,
    category: "Account",
    description: "Requesting suspension review please.",
    status: "OPEN",
    createdAt: new Date(Date.now() - 400),
    updatedAt: new Date(Date.now() - 400),
  }));

  // Suspended user CANNOT unsuspend self, write/delete learning history, or read paid custom content
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ accountSuspended: false, updatedAt: new Date(Date.now() - 300) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l2").set(validLessonProgress("l2")));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").delete());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("saved_words").doc("w1").delete());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("tutor_sessions").doc("t1").set(validTutorSession()));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("f1").set(validFluencyReport()));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("g1").set(validGeneratedLesson()));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("test_results").doc("r1").set(validTestResult()));
  await assertFails(aliceDb.collection("custom_lessons").doc("pub_1").get());
  await assertFails(aliceDb.collection("custom_vocabulary").doc("v_1").get());
  await assertFails(aliceDb.collection("custom_grammar").doc("g_1").get());

  // Primary Admin is NOT blocked from moderation/support operations and can unsuspend Alice
  await assertSucceeds(adminDb.collection("custom_lessons").doc("pub_1").get());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).update({
    accountSuspended: false,
    suspensionReason: "",
    updatedAt: new Date(Date.now() - 200),
  }));
  // Once unsuspended, Alice can learn again
  await assertSucceeds(aliceDb.collection("custom_lessons").doc("pub_1").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l2").set(validLessonProgress("l2")));
});

test("Expired, inactive, and missing-expiry subscribers keep read-only history but cannot mutate or delete learning history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = primaryAdminDb();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").set(validLessonProgress("l1"));
    await db.collection("users").doc(ALICE_UID).collection("saved_words").doc("w1").set(validSavedWord());
    await db.collection("users").doc(ALICE_UID).collection("tutor_sessions").doc("t1").set(validTutorSession());
    await db.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("f1").set(validFluencyReport());
    await db.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("g1").set(validGeneratedLesson());
    await db.collection("users").doc(ALICE_UID).collection("test_results").doc("r1").set(validTestResult());
    await db.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "Alice",
      cefrLevel: "B1",
      xp: 100,
      streakDays: 2,
      updatedAt: now,
    });
  });

  const nonActiveStates = [
    { userId: ALICE_UID, tier: "PREMIUM_WEEKLY", active: true, expiresAt: new Date(Date.now() - 60 * 1000) },
    { userId: ALICE_UID, tier: "PREMIUM_MONTHLY", active: false, expiresAt: new Date(Date.now() + 86400000) },
    { userId: ALICE_UID, tier: "FREE", active: true, expiresAt: new Date(Date.now() + 86400000) },
    { userId: ALICE_UID, tier: "PREMIUM_YEARLY", active: true }, // missing expiresAt -> fail closed
  ];

  for (const state of nonActiveStates) {
    await seedSubscription(ALICE_UID, state);
    // Read-only history preserved
    await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").get());
    await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("saved_words").doc("w1").get());
    await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tutor_sessions").doc("t1").get());
    await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("f1").get());
    await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("g1").get());
    await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("test_results").doc("r1").get());

    // Direct deletion of learning history BLOCKED while expired/inactive/missing-expiry
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").delete());
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("saved_words").doc("w1").delete());
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("tutor_sessions").doc("t1").delete());
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("f1").delete());
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("g1").delete());
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("test_results").doc("r1").delete());

    // New writes blocked
    await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l2").set(validLessonProgress("l2")));
  }

  // Privacy opt-out on leaderboard and account profile delete remain permitted; Primary Admin can delete history for moderation
  await assertSucceeds(aliceDb.collection("leaderboard").doc(ALICE_UID).delete());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("f1").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("Custom content, Staff boundaries, problem reports, app_config, and server-only collections enforce strict separation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const staffAiDb = testEnv.authenticatedContext(STAFF_AI_UID).firestore();
  const adminDb = primaryAdminDb();
  const now = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(STAFF_UID).set({ userId: STAFF_UID, role: "STAFF", aiAccessAuthorized: false });
    await db.collection("admins").doc(STAFF_AI_UID).set({ userId: STAFF_AI_UID, role: "STAFF", aiAccessAuthorized: true });
    await db.collection("custom_lessons").doc("pub_1").set({
      title: "Published",
      category: "Basics",
      cefrLevel: "A1",
      introduction: "Intro",
      explanation: "Body",
      examples: ["Hi"],
      published: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("custom_lessons").doc("draft_1").set({
      title: "Draft",
      category: "Basics",
      cefrLevel: "A1",
      introduction: "Intro",
      explanation: "Body",
      examples: ["Draft"],
      published: false,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("subscription_plans").doc("monthly").set({
      planId: "monthly",
      name: "Monthly Premium",
      priceInr: 99,
      durationDays: 30,
      dailyAiLimit: 250,
      active: true,
    });
    await db.collection("subscriptions").doc(ALICE_UID).set({ userId: ALICE_UID, tier: "PREMIUM_MONTHLY", active: true });
    await db.collection("payment_orders").doc("fg_1").set({ orderId: "fg_1", uid: ALICE_UID, amountInr: 99, status: "PAID" });
    await db.collection("payment_transactions").doc("utr_1").set({ transactionId: "utr_1", uid: ALICE_UID, orderId: "fg_1", amountInr: 99, status: "PAID" });
    await db.collection("payment_security_events").doc("ev_1").set({ type: "DUPLICATE_UTR_BLOCKED" });
    await db.collection("trial_claims").doc(ALICE_UID).set({ uid: ALICE_UID, orderId: "fg_trial_1" });
    await db.collection("pending_trial_locks").doc(ALICE_UID).set({ uid: ALICE_UID });
    await db.collection("pending_plan_locks").doc(`${ALICE_UID}_monthly`).set({ uid: ALICE_UID });
    await db.collection("ai_daily_usage").doc(`${ALICE_UID}_2026-12-22`).set({ count: 3 });
    await db.collection("ai_usage_reservations").doc("res_1").set({ reservationId: "res_1" });
    await db.collection("gamification_events").doc("gev_1").set({ uid: ALICE_UID, xpAwarded: 35 });
  });

  // Custom lessons unpublished draft hidden from subscribers; visible to aiAccessAuthorized staff (read-only)
  await seedActiveSubscription(ALICE_UID);
  await assertSucceeds(aliceDb.collection("custom_lessons").doc("pub_1").get());
  await assertSucceeds(aliceDb.collection("custom_lessons").where("published", "==", true).get());
  await assertFails(aliceDb.collection("custom_lessons").doc("draft_1").get());
  await assertFails(aliceDb.collection("custom_lessons").get());
  await assertSucceeds(staffAiDb.collection("custom_lessons").doc("draft_1").get());
  await assertFails(staffAiDb.collection("custom_lessons").doc("draft_1").delete());
  await assertFails(staffDb.collection("custom_lessons").doc("pub_1").get());
  await assertFails(staffDb.collection("admins").doc(STAFF_UID).update({ aiAccessAuthorized: true }));
  await assertFails(adminDb.collection("admins").doc(STAFF_UID).update({ aiAccessAuthorized: "yes" }));

  // app_config rejects obsolete fields
  await assertSucceeds(adminDb.collection("app_config").doc("settings").set(validAppConfig()));
  await assertFails(adminDb.collection("app_config").doc("settings").update({ freeTierEnabled: true, updatedAt: now }));
  await assertFails(staffDb.collection("app_config").doc("settings").set(validAppConfig()));

  // Server-only collections lock out everyone including Primary Admin where applicable
  for (const [col, id] of [
    ["pending_trial_locks", ALICE_UID],
    ["pending_plan_locks", `${ALICE_UID}_monthly`],
    ["ai_daily_usage", `${ALICE_UID}_2026-12-22`],
    ["ai_usage_reservations", "res_1"],
    ["gamification_events", "gev_1"],
  ]) {
    for (const db of [aliceDb, staffDb, adminDb]) {
      await assertFails(db.collection(col).doc(id).get());
      await assertFails(db.collection(col).doc(id).update({ tampered: true }));
      await assertFails(db.collection(col).doc(id).delete());
    }
  }

  for (const db of [aliceDb, staffDb, adminDb]) {
    await assertFails(db.collection("subscription_plans").doc("monthly").update({ priceInr: 1 }));
    await assertFails(db.collection("subscriptions").doc(ALICE_UID).update({ active: true }));
    await assertFails(db.collection("payment_orders").doc("fg_1").update({ status: "REFUNDED" }));
    await assertFails(db.collection("payment_transactions").doc("utr_1").update({ status: "REFUNDED" }));
    await assertFails(db.collection("trial_claims").doc(ALICE_UID).delete());
  }

  // Owner & Staff support reads preserved
  await assertSucceeds(aliceDb.collection("payment_orders").where("uid", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("payment_orders").doc("fg_1").get());
  await assertSucceeds(staffDb.collection("payment_orders").get());
  await assertSucceeds(staffDb.collection("payment_security_events").get());
  await assertSucceeds(staffDb.collection("trial_claims").get());
});

test("Maximum-capacity Firestore lists succeed while over-limit, over-length, and final-index invalid elements fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = primaryAdminDb();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      validProfile(ALICE_UID, { learningGoals: Array.from({ length: 10 }, (_, i) => `Goal ${i}`) })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      learningGoals: Array.from({ length: 11 }, (_, i) => `Goal ${i}`),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      learningGoals: [...Array.from({ length: 9 }, (_, i) => `Goal ${i}`), 99],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await seedActiveSubscription(ALICE_UID, "PREMIUM_YEARLY");

  // Full 10/10/15/10 fluency_reports lists succeed under the 1,000-expression limit
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("max_rep").set(
      validFluencyReport({
        strengths: Array.from({ length: 10 }, (_, i) => `S${i}`),
        weaknesses: Array.from({ length: 10 }, (_, i) => `W${i}`),
        correctedSentences: Array.from({ length: 15 }, (_, i) => `C${i}`),
        recommendations: Array.from({ length: 10 }, (_, i) => `R${i}`),
      })
    )
  );
  // Final-index invalid type, over-length element, and over-count fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("bad_last").set(
      validFluencyReport({
        strengths: [...Array.from({ length: 9 }, (_, i) => `S${i}`), false],
      })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("bad_len").set(
      validFluencyReport({
        strengths: [...Array.from({ length: 9 }, (_, i) => `S${i}`), "x".repeat(301)],
      })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("fluency_reports").doc("bad_cnt").set(
      validFluencyReport({
        correctedSentences: Array.from({ length: 16 }, (_, i) => `C${i}`),
      })
    )
  );

  // Full 20/20/20 generated_lessons lists succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("max_gen").set(
      validGeneratedLesson({
        vocabulary: Array.from({ length: 20 }, (_, i) => `V${i}`),
        dialogueLines: Array.from({ length: 20 }, (_, i) => `D${i}`),
        exercises: Array.from({ length: 20 }, (_, i) => `E${i}`),
      })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("bad_gen_last").set(
      validGeneratedLesson({
        exercises: [...Array.from({ length: 19 }, (_, i) => `E${i}`), 123],
      })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("generated_lessons").doc("bad_gen_cnt").set(
      validGeneratedLesson({
        vocabulary: Array.from({ length: 21 }, (_, i) => `V${i}`),
      })
    )
  );

  // Full 20 examples on custom_lessons succeed; 21 fails
  await assertSucceeds(
    adminDb.collection("custom_lessons").doc("max_custom").set({
      title: "Max Examples",
      category: "Basics",
      cefrLevel: "A1",
      introduction: "Intro",
      explanation: "Body",
      examples: Array.from({ length: 20 }, (_, i) => `Ex ${i}`),
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("custom_lessons").doc("bad_custom_cnt").set({
      title: "Too Many",
      category: "Basics",
      cefrLevel: "A1",
      introduction: "Intro",
      explanation: "Body",
      examples: Array.from({ length: 21 }, (_, i) => `Ex ${i}`),
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Spark plans collection allows public read and Primary Admin publish/unpublish/delete while blocking non-admins and staff", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = primaryAdminDb();
  const now = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(STAFF_UID).set({
      userId: STAFF_UID,
      role: "STAFF",
      aiAccessAuthorized: false,
    });
  });

  const monthlyPlan = {
    planId: "monthly",
    name: "Monthly Premium",
    tier: "PREMIUM_MONTHLY",
    priceInr: 99,
    durationDays: 30,
    badge: "Most Popular",
    description: "Full access for 30 days.",
    features: ["120+ lessons", "AI Tutor", "Fluency X-Ray"],
    fairUseDailyAiLimit: 250,
    sortOrder: 3,
    isTrial: false,
    published: true,
    active: true,
    createdAt: now,
    updatedAt: now,
  };

  // Non-admin & staff cannot create plans
  await assertFails(unauthDb.collection("plans").doc("monthly").set(monthlyPlan));
  await assertFails(aliceDb.collection("plans").doc("monthly").set(monthlyPlan));
  await assertFails(staffDb.collection("plans").doc("monthly").set(monthlyPlan));

  // Primary Admin can create, read, unpublish ALL plans, re-publish, and delete directly on Spark
  await assertSucceeds(adminDb.collection("plans").doc("monthly").set(monthlyPlan));
  await assertSucceeds(unauthDb.collection("plans").doc("monthly").get());
  await assertSucceeds(aliceDb.collection("plans").get());

  // Non-admin & staff cannot modify or delete plans
  await assertFails(aliceDb.collection("plans").doc("monthly").update({ priceInr: 1, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(staffDb.collection("plans").doc("monthly").update({ published: false, active: false, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.collection("plans").doc("monthly").delete());

  // Primary Admin CAN unpublish the last/only plan (triggers "Plans Temporarily Unavailable")
  await assertSucceeds(
    adminDb.collection("plans").doc("monthly").update({
      published: false,
      active: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Primary Admin CAN delete the plan
  await assertSucceeds(adminDb.collection("plans").doc("monthly").delete());

  // Invalid plan payload rejected even for Primary Admin
  await assertFails(
    adminDb.collection("plans").doc("bad_plan").set({
      ...monthlyPlan,
      planId: "bad_plan",
      priceInr: 0,
    })
  );
});

test("Spark user_subscriptions gates learning access, blocks user self-activation, and prevents resetting trialUsed", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = primaryAdminDb();
  const now = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000);
  const past = new Date(Date.now() - 60 * 1000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(STAFF_UID).set({
      userId: STAFF_UID,
      role: "STAFF",
      aiAccessAuthorized: false,
    });
  });

  const activeTrialSub = {
    userId: ALICE_UID,
    planId: "trial_1day",
    planName: "One-Day Trial",
    tier: "TRIAL_1DAY",
    status: "active",
    startDate: now,
    endDate: future,
    trialUsed: true,
    updatedAt: now,
  };

  // Unauthenticated, owner, other user, and staff CANNOT self-write active subscription
  await assertFails(unauthDb.collection("user_subscriptions").doc(ALICE_UID).set(activeTrialSub));
  await assertFails(aliceDb.collection("user_subscriptions").doc(ALICE_UID).set(activeTrialSub));
  await assertFails(bobDb.collection("user_subscriptions").doc(ALICE_UID).set(activeTrialSub));
  await assertFails(staffDb.collection("user_subscriptions").doc(ALICE_UID).set(activeTrialSub));

  // Without active user_subscriptions, Alice cannot write learning progress
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").set(validLessonProgress("l1")));

  // Primary Admin (or trusted server Admin SDK) writes active trial record with trialUsed = true
  await assertSucceeds(adminDb.collection("user_subscriptions").doc(ALICE_UID).set(activeTrialSub));

  // Owner & staff can read; other users & unauthenticated cannot; owner cannot list all
  await assertSucceeds(aliceDb.collection("user_subscriptions").doc(ALICE_UID).get());
  await assertSucceeds(staffDb.collection("user_subscriptions").get());
  await assertFails(aliceDb.collection("user_subscriptions").get());
  await assertFails(bobDb.collection("user_subscriptions").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("user_subscriptions").doc(ALICE_UID).get());

  // Active user_subscriptions unlocks learning writes
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").set(validLessonProgress("l1")));

  // trialUsed CANNOT be reset from true back to false even by Primary Admin
  await assertFails(
    adminDb.collection("user_subscriptions").doc(ALICE_UID).update({
      trialUsed: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Expired user_subscriptions blocks new learning writes
  await assertSucceeds(
    adminDb.collection("user_subscriptions").doc(ALICE_UID).update({
      status: "expired",
      endDate: past,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l2").set(validLessonProgress("l2")));
  // Read-only history remains accessible
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("l1").get());
});
