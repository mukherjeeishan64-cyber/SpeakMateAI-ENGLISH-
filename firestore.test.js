const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_EMAIL = "ishanmukherjee60@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated users cannot read or write user profiles or subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "Alice",
      nativeLanguage: "Bengali",
      cefrLevel: "A2",
      xp: 0,
      streakDays: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("announcements").get());
});

test("Owner can create and partially update their profile; cross-user access and invalid updates fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "Alice",
      nativeLanguage: "Bengali",
      cefrLevel: "B1",
      xp: 120,
      streakDays: 3,
      dailyGoalMinutes: 15,
      placementCompleted: true,
      onboardingDone: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      xp: 150,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user read or write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      xp: 9999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can manage lesson_progress, saved_words, fluency_reports, and generated_lessons", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("lesson_progress").doc("lesson_1").set({
      lessonId: "lesson_1",
      category: "Beginner English",
      cefrLevel: "A1",
      completed: true,
      score: 92,
      feedback: "Great pronunciation!",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_words").doc("word_eloquent").set({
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
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_words").get()
  );
});

test("Problem reports allow owner creation/querying while admin manages announcements and reports", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_1", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("reported_problems").doc("rep_1").set({
      userId: ALICE_UID,
      category: "Audio",
      description: "Speech recognizer paused unexpectedly.",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("reported_problems").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("reported_problems").get());

  // Non-admin cannot create announcements
  await assertFails(
    aliceDb.collection("announcements").doc("ann_1").set({
      title: "Fake",
      message: "Unauthorized",
      priority: "INFO",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified admin can create announcements and resolve reports
  await assertSucceeds(
    adminDb.collection("announcements").doc("ann_1").set({
      title: "Weekly Challenge",
      message: "Complete 3 Fluency X-Rays this week!",
      priority: "CHALLENGE",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("reported_problems").doc("rep_1").update({
      status: "RESOLVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin can manage app_config controls, suspend users, and manage admins; regular users are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_1", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "Alice",
      nativeLanguage: "Bengali",
      cefrLevel: "A2",
      xp: 40,
      streakDays: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user cannot update app_config or suspend themselves
  await assertFails(
    aliceDb.collection("app_config").doc("settings").set({
      freeDailyAiLimit: 99,
      freeDailyLessonGeneratorLimit: 20,
      adsEnabledForFree: false,
      monthlyPriceDisplay: "$0",
      yearlyPriceDisplay: "$0",
      maintenanceMode: true,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountSuspended: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can update full app_config controls and suspend/unsuspend users
  await assertSucceeds(
    adminDb.collection("app_config").doc("settings").set({
      freeDailyAiLimit: 12,
      freeDailyLessonGeneratorLimit: 4,
      adsEnabledForFree: false,
      monthlyPriceDisplay: "$7.99/month",
      yearlyPriceDisplay: "$59.99/year",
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
      globalBannerText: "Welcome to SpeakMate AI 4.0",
      defaultReminderHour: 19,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      accountSuspended: true,
      suspensionReason: "Spam activity",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Even Primary Admin cannot directly alter locked entitlement fields from client SDK
  await assertFails(
    adminDb.collection("users").doc(ALICE_UID).update({
      premiumActive: true,
      subscriptionTier: "PREMIUM_YEARLY",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Suspended owner cannot clear their own suspension flag
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountSuspended: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Primary Admin can promote a user as Staff
  await assertSucceeds(
    adminDb.collection("admins").doc(ALICE_UID).set({
      userId: ALICE_UID,
      label: "Moderator Alice",
      role: "STAFF",
      grantedBy: "admin_uid_1",
      createdAt: now,
    })
  );
});

test("Staff can moderate regular learners & reports, but CANNOT touch Primary Admin, Staff, /admins, or /app_config", async () => {
  const adminUid = "admin_uid_1";
  const staffUid = "staff_uid_1";
  const otherStaffUid = "staff_uid_2";
  const adminDb = testEnv
    .authenticatedContext(adminUid, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const staffDb = testEnv.authenticatedContext(staffUid).firestore();
  const otherStaffDb = testEnv.authenticatedContext(otherStaffUid).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Create Primary Admin profile, Staff profile, Other Staff profile, and regular learner Bob profile
  await assertSucceeds(
    adminDb.collection("users").doc(adminUid).set({
      userId: adminUid,
      username: "Owner Admin",
      nativeLanguage: "Bengali",
      cefrLevel: "C2",
      xp: 9000,
      streakDays: 30,
      role: "ADMIN",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    staffDb.collection("users").doc(staffUid).set({
      userId: staffUid,
      username: "Staff One",
      nativeLanguage: "Bengali",
      cefrLevel: "B2",
      xp: 500,
      streakDays: 5,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    otherStaffDb.collection("users").doc(otherStaffUid).set({
      userId: otherStaffUid,
      username: "Staff Two",
      nativeLanguage: "English",
      cefrLevel: "C1",
      xp: 600,
      streakDays: 7,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      username: "Bob Learner",
      nativeLanguage: "Bengali",
      cefrLevel: "A2",
      xp: 100,
      streakDays: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Primary Admin promotes staffUid and otherStaffUid as Staff
  await assertSucceeds(
    adminDb.collection("admins").doc(staffUid).set({
      userId: staffUid,
      label: "Staff One",
      role: "STAFF",
      grantedBy: adminUid,
      createdAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("admins").doc(otherStaffUid).set({
      userId: otherStaffUid,
      label: "Staff Two",
      role: "STAFF",
      grantedBy: adminUid,
      createdAt: now,
    })
  );

  // Staff CAN moderate regular learner Bob (ban/unban) and create announcements
  await assertSucceeds(
    staffDb.collection("users").doc(BOB_UID).update({
      accountSuspended: true,
      suspensionReason: "Reviewed by staff",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Staff CANNOT grant Premium directly from the client SDK
  await assertFails(
    staffDb.collection("users").doc(BOB_UID).update({
      premiumActive: true,
      subscriptionTier: "PREMIUM_MONTHLY",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    staffDb.collection("announcements").doc("staff_ann").set({
      title: "Study Tip",
      message: "Practice 10 minutes today!",
      priority: "INFO",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Staff CANNOT modify, suspend, change subscription, or delete Primary Admin
  await assertFails(
    staffDb.collection("users").doc(adminUid).update({
      accountSuspended: true,
      suspensionReason: "Unauthorized",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    staffDb.collection("users").doc(adminUid).update({
      xp: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(staffDb.collection("users").doc(adminUid).delete());

  // Staff CANNOT modify or delete another Staff member
  await assertFails(
    staffDb.collection("users").doc(otherStaffUid).update({
      accountSuspended: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(staffDb.collection("users").doc(otherStaffUid).delete());

  // Staff CANNOT promote anyone as Staff, dispromote Staff, or escalate Bob's role
  await assertFails(
    staffDb.collection("admins").doc(BOB_UID).set({
      userId: BOB_UID,
      label: "Illegal",
      role: "STAFF",
      grantedBy: staffUid,
      createdAt: now,
    })
  );
  await assertFails(staffDb.collection("admins").doc(otherStaffUid).delete());
  await assertFails(
    staffDb.collection("users").doc(BOB_UID).update({
      role: "STAFF",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Staff CANNOT edit /app_config
  await assertFails(
    staffDb.collection("app_config").doc("settings").set({
      freeDailyAiLimit: 99,
      freeDailyLessonGeneratorLimit: 20,
      adsEnabledForFree: false,
      monthlyPriceDisplay: "$0",
      yearlyPriceDisplay: "$0",
      maintenanceMode: true,
      updatedAt: now,
    })
  );
});

test("Subscription & FamGateway payment collections block all client writes and enforce owner/admin reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_1", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  // Seed using security-rules-disabled admin helper context
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("subscription_plans").doc("monthly").set({
      planId: "monthly",
      name: "Monthly Premium",
      priceInr: 99,
      active: true,
    });
    await db.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      tier: "PREMIUM_MONTHLY",
      active: true,
    });
    await db.collection("payment_orders").doc("fg_1").set({
      orderId: "fg_1",
      uid: ALICE_UID,
      amountInr: 99,
      status: "PAID",
    });
    await db.collection("payment_transactions").doc("utr_1").set({
      transactionId: "utr_1",
      uid: ALICE_UID,
      orderId: "fg_1",
      amountInr: 99,
      status: "PAID",
    });
    await db.collection("payment_security_events").doc("ev_1").set({
      type: "DUPLICATE_UTR_BLOCKED",
      orderId: "fg_2",
    });
  });

  // Public can read plans, nobody can write plans from client
  await assertSucceeds(bobDb.collection("subscription_plans").doc("monthly").get());
  await assertFails(adminDb.collection("subscription_plans").doc("monthly").update({ priceInr: 1 }));

  // Owner & Admin can read own subscription/order/txn; Bob cannot
  await assertSucceeds(aliceDb.collection("subscriptions").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("subscriptions").doc(ALICE_UID).get());
  await assertSucceeds(adminDb.collection("subscriptions").get());
  await assertSucceeds(aliceDb.collection("payment_orders").doc("fg_1").get());
  await assertFails(bobDb.collection("payment_orders").doc("fg_1").get());
  await assertSucceeds(aliceDb.collection("payment_transactions").doc("utr_1").get());
  await assertFails(bobDb.collection("payment_transactions").doc("utr_1").get());

  // Security events are admin-read only
  await assertFails(aliceDb.collection("payment_security_events").get());
  await assertSucceeds(adminDb.collection("payment_security_events").get());

  // All client writes to payment/subscription collections fail (even admin)
  await assertFails(aliceDb.collection("subscriptions").doc(ALICE_UID).update({ active: true }));
  await assertFails(adminDb.collection("payment_orders").doc("fg_1").update({ status: "PAID" }));
  await assertFails(adminDb.collection("payment_transactions").doc("utr_1").update({ status: "PAID" }));
  await assertFails(adminDb.collection("payment_security_events").doc("ev_1").delete());
});
