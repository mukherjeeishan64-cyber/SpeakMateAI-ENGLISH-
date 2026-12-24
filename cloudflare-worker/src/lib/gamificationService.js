import {
  resolveEffectiveSubscription,
  safeString
} from "./core.js";

const SAFE_ID_RE = /^[a-zA-Z0-9_\-]{1,128}$/;
const MAX_XP = 10_000_000;
const MAX_STREAK = 36_500;
const DAILY_TURN_AWARD_CAP = 200;
const LEARNING_SUBCOLLECTIONS = [
  "lesson_progress",
  "saved_words",
  "tutor_sessions",
  "fluency_reports",
  "generated_lessons",
  "test_results"
];

export const ALLOWED_EVENT_TYPES = new Set([
  "LESSON_COMPLETED",
  "FLUENCY_XRAY",
  "GENERATED_LESSON_COMPLETED",
  "ASSESSMENT_COMPLETED",
  "AI_TUTOR_TURN",
  "AI_VOICE_CALL_TURN",
  "AI_ANIMATED_TUTOR_TURN",
  "AI_TEACHER_QA",
  "VOCAB_REVIEW",
  "ONBOARDING_PLACEMENT"
]);

function utcDateKey(nowMs = Date.now()) {
  return new Date(nowMs).toISOString().slice(0, 10);
}

function applyCors(req, res, getAllowedOrigins) {
  const origin = String(req.headers?.origin || "").trim();
  const allowed = getAllowedOrigins ? getAllowedOrigins() : new Set();
  res.set("Vary", "Origin");
  res.set("Access-Control-Allow-Methods", "POST, OPTIONS");
  res.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
  if (origin && allowed.has(origin)) {
    res.set("Access-Control-Allow-Origin", origin);
  }
}

export function createGamificationService({
  db,
  auth,
  serverTimestamp,
  isTimestamp = () => false,
  nowMs = () => Date.now(),
  getAllowedOrigins = () => new Set(),
  primaryAdminEmail = "ishanmukherjee60@gmail.com"
}) {
  async function requireAuth(req) {
    const header = String(req.headers?.authorization || "");
    if (!header.startsWith("Bearer ")) {
      const err = new Error("Authentication required.");
      err.status = 401;
      throw err;
    }
    const token = header.slice("Bearer ".length).trim();
    if (!token) {
      const err = new Error("Empty bearer token.");
      err.status = 401;
      throw err;
    }
    try {
      return await auth.verifyIdToken(token, true);
    } catch {
      const err = new Error("Your session has expired. Please sign in again.");
      err.status = 401;
      throw err;
    }
  }

  function isPrimaryAdmin(decoded) {
    if (!decoded) return false;
    return (
      decoded.email_verified === true &&
      typeof decoded.email === "string" &&
      decoded.email.trim().toLowerCase() === primaryAdminEmail.trim().toLowerCase()
    );
  }

  async function isAuthorizedAdmin(decoded) {
    if (!decoded) return false;
    if (isPrimaryAdmin(decoded)) return true;
    const adminDoc = await db.collection("admins").doc(decoded.uid).get();
    return adminDoc.exists && adminDoc.data()?.aiAccessAuthorized === true;
  }

  async function assertCanLearnOrAdmin(decoded, userData) {
    if (isPrimaryAdmin(decoded)) return true;
    if (userData?.accountSuspended === true) {
      const err = new Error("Your account has been suspended. Please contact support.");
      err.status = 403;
      throw err;
    }
    if (await isAuthorizedAdmin(decoded)) return true;
    const now = nowMs();
    const [subSnap, userSubSnap] = await Promise.all([
      db.collection("subscriptions").doc(decoded.uid).get(),
      db.collection("user_subscriptions").doc(decoded.uid).get()
    ]);
    const effective = resolveEffectiveSubscription({
      subData: subSnap.exists ? subSnap.data() : null,
      userSubData: userSubSnap.exists ? userSubSnap.data() : null,
      isTimestamp,
      nowMs: now
    });
    if (!effective.exists) {
      const err = new Error("An active One-Day Trial or Premium plan is required.");
      err.status = 403;
      throw err;
    }
    if (!effective.active) {
      const err = new Error(
        effective.expiresAtMs && effective.expiresAtMs <= now
          ? "Your subscription has expired. Please renew your plan to continue."
          : "An active One-Day Trial or Premium plan is required."
      );
      err.status = 403;
      throw err;
    }
    return true;
  }

  function handleError(res, err, context) {
    const status = Number.isInteger(err?.status) ? err.status : 500;
    if (status >= 500) {
      console.error(`Gamification error (${context})`, { message: err?.message });
    }
    res.status(status).json({
      ok: false,
      error: status >= 500 ? "Unable to process request right now." : (err?.message || "Request failed.")
    });
  }

  async function handleRecordGamificationActivity(req, res) {
    applyCors(req, res, getAllowedOrigins);
    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return;
    }
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }

    try {
      const decoded = await requireAuth(req);
      const uid = decoded.uid;
      const body = req.body && typeof req.body === "object" ? req.body : {};
      const eventType = String(body.eventType || "").trim().toUpperCase();
      const rawEntityId = String(body.entityId || "").trim();

      if (!ALLOWED_EVENT_TYPES.has(eventType)) {
        res.status(400).json({ ok: false, error: "Unsupported activity eventType." });
        return;
      }
      if (!SAFE_ID_RE.test(rawEntityId)) {
        res.status(400).json({ ok: false, error: "Valid entityId is required." });
        return;
      }

      const now = nowMs();
      const todayUtc = utcDateKey(now);
      const userRef = db.collection("users").doc(uid);
      const userPreSnap = await userRef.get();
      if (!userPreSnap.exists) {
        res.status(404).json({ ok: false, error: "User profile not found." });
        return;
      }
      await assertCanLearnOrAdmin(decoded, userPreSnap.data());

      const result = await db.runTransaction(async (tx) => {
        const userSnap = await tx.get(userRef);
        if (!userSnap.exists) {
          const err = new Error("User profile not found.");
          err.status = 404;
          throw err;
        }
        const user = userSnap.data() || {};
        if (!isPrimaryAdmin(decoded) && user.accountSuspended === true) {
          const err = new Error("Your account has been suspended. Please contact support.");
          err.status = 403;
          throw err;
        }

        let xpDelta = 0;
        let speakingDelta = 0;
        let lessonsDelta = 0;
        let markPlacement = false;
        let eventDocId = "";
        let dailyCapRef = null;
        let dailyCapCount = 0;
        let extraMarkerRef = null;

        if (eventType === "LESSON_COMPLETED") {
          const docRef = userRef.collection("lesson_progress").doc(rawEntityId);
          const snap = await tx.get(docRef);
          if (!snap.exists || snap.data()?.completed !== true) {
            const err = new Error("Completed lesson record not found.");
            err.status = 400;
            throw err;
          }
          xpDelta = 35;
          eventDocId = `lesson_${uid}_${rawEntityId}_${todayUtc}`;
          const firstRef = db.collection("gamification_events").doc(`lesson_first_${uid}_${rawEntityId}`);
          const firstSnap = await tx.get(firstRef);
          if (!firstSnap.exists) {
            lessonsDelta = 1;
            extraMarkerRef = firstRef;
          }
        } else if (eventType === "FLUENCY_XRAY") {
          const docRef = userRef.collection("fluency_reports").doc(rawEntityId);
          const snap = await tx.get(docRef);
          if (!snap.exists) {
            const err = new Error("Fluency report record not found.");
            err.status = 400;
            throw err;
          }
          xpDelta = 50;
          speakingDelta = 1;
          eventDocId = `fluency_${uid}_${rawEntityId}`;
        } else if (eventType === "GENERATED_LESSON_COMPLETED") {
          const docRef = userRef.collection("generated_lessons").doc(rawEntityId);
          const snap = await tx.get(docRef);
          if (!snap.exists || snap.data()?.completed !== true) {
            const err = new Error("Completed generated lesson not found.");
            err.status = 400;
            throw err;
          }
          xpDelta = 40;
          eventDocId = `genlesson_${uid}_${rawEntityId}`;
        } else if (eventType === "ASSESSMENT_COMPLETED") {
          const docRef = userRef.collection("test_results").doc(rawEntityId);
          const snap = await tx.get(docRef);
          if (!snap.exists) {
            const err = new Error("Assessment result record not found.");
            err.status = 400;
            throw err;
          }
          const scoreRaw = Number(snap.data()?.score);
          const safeScore = Number.isFinite(scoreRaw) ? Math.max(0, Math.min(100, Math.floor(scoreRaw))) : 0;
          xpDelta = Math.max(15, Math.floor(safeScore / 2));
          if (String(snap.data()?.testType || "").toUpperCase() === "PLACEMENT") {
            markPlacement = true;
          }
          eventDocId = `assessment_${uid}_${rawEntityId}`;
        } else if (eventType === "VOCAB_REVIEW") {
          const docRef = userRef.collection("saved_words").doc(rawEntityId);
          const snap = await tx.get(docRef);
          if (!snap.exists) {
            const err = new Error("Saved word record not found.");
            err.status = 400;
            throw err;
          }
          xpDelta = 10;
          eventDocId = `vocab_${uid}_${rawEntityId}_${todayUtc}`;
          dailyCapRef = db.collection("gamification_events").doc(`daily_cap_${uid}_${todayUtc}`);
        } else if (eventType === "ONBOARDING_PLACEMENT") {
          markPlacement = true;
          eventDocId = `placement_${uid}`;
        } else if (
          eventType === "AI_TUTOR_TURN" ||
          eventType === "AI_VOICE_CALL_TURN" ||
          eventType === "AI_ANIMATED_TUTOR_TURN"
        ) {
          xpDelta = 15;
          speakingDelta = 1;
          eventDocId = `turn_${uid}_${rawEntityId}`;
          dailyCapRef = db.collection("gamification_events").doc(`daily_cap_${uid}_${todayUtc}`);
        } else if (eventType === "AI_TEACHER_QA") {
          xpDelta = 10;
          eventDocId = `teacher_${uid}_${rawEntityId}`;
          dailyCapRef = db.collection("gamification_events").doc(`daily_cap_${uid}_${todayUtc}`);
        }

        const eventRef = db.collection("gamification_events").doc(eventDocId);
        const existingEvent = await tx.get(eventRef);
        if (existingEvent.exists) {
          return {
            duplicate: true,
            xpAwarded: 0,
            xp: Number(user.xp) || 0,
            streakDays: Number(user.streakDays) || 1,
            lessonsCompletedCount: Number(user.lessonsCompletedCount) || 0,
            speakingMinutes: Number(user.speakingMinutes) || 0,
            placementCompleted: user.placementCompleted === true
          };
        }

        if (dailyCapRef) {
          const capSnap = await tx.get(dailyCapRef);
          dailyCapCount = capSnap.exists ? Math.max(0, Math.floor(Number(capSnap.data()?.count) || 0)) : 0;
          if (dailyCapCount >= DAILY_TURN_AWARD_CAP) {
            return {
              duplicate: false,
              capped: true,
              xpAwarded: 0,
              xp: Number(user.xp) || 0,
              streakDays: Number(user.streakDays) || 1,
              lessonsCompletedCount: Number(user.lessonsCompletedCount) || 0,
              speakingMinutes: Number(user.speakingMinutes) || 0,
              placementCompleted: user.placementCompleted === true
            };
          }
        }

        const currentXp = Math.max(0, Math.floor(Number(user.xp) || 0));
        const currentStreak = Math.max(0, Math.floor(Number(user.streakDays) || 1));
        const lastDate = String(user.lastActiveDate || "").trim();
        const currentLessons = Math.max(0, Math.floor(Number(user.lessonsCompletedCount) || 0));
        const currentSpeaking = Math.max(0, Math.floor(Number(user.speakingMinutes) || 0));

        const nextXp = Math.min(MAX_XP, currentXp + xpDelta);
        const nextStreak =
          xpDelta === 0 && !markPlacement
            ? currentStreak
            : lastDate === todayUtc
              ? currentStreak
              : !lastDate
                ? 1
                : Math.min(MAX_STREAK, currentStreak + 1);
        const nextLessons = currentLessons + lessonsDelta;
        const nextSpeaking = currentSpeaking + speakingDelta;
        const nextPlacement = user.placementCompleted === true || markPlacement;

        const profilePatch = {
          xp: nextXp,
          streakDays: nextStreak,
          lastActiveDate: xpDelta > 0 ? todayUtc : lastDate || todayUtc,
          lessonsCompletedCount: nextLessons,
          speakingMinutes: nextSpeaking,
          placementCompleted: nextPlacement,
          updatedAt: serverTimestamp()
        };

        tx.update(userRef, profilePatch);
        tx.set(eventRef, {
          uid,
          eventType,
          entityId: rawEntityId,
          xpAwarded: xpDelta,
          dateUtc: todayUtc,
          createdAt: serverTimestamp()
        });
        if (extraMarkerRef) {
          tx.set(extraMarkerRef, {
            uid,
            eventType: "LESSON_FIRST_CREDIT",
            entityId: rawEntityId,
            createdAt: serverTimestamp()
          });
        }
        if (dailyCapRef) {
          tx.set(
            dailyCapRef,
            {
              uid,
              dateUtc: todayUtc,
              count: dailyCapCount + 1,
              updatedAt: serverTimestamp()
            },
            { merge: true }
          );
        }

        if (user.leaderboardOptIn === true && xpDelta > 0) {
          tx.set(db.collection("leaderboard").doc(uid), {
            userId: uid,
            username: safeString(user.username || "Learner", 40) || "Learner",
            cefrLevel: ["A1", "A2", "B1", "B2", "C1", "C2"].includes(user.cefrLevel)
              ? user.cefrLevel
              : "A1",
            xp: nextXp,
            streakDays: nextStreak,
            updatedAt: serverTimestamp()
          });
        }

        return {
          duplicate: false,
          xpAwarded: xpDelta,
          xp: nextXp,
          streakDays: nextStreak,
          lessonsCompletedCount: nextLessons,
          speakingMinutes: nextSpeaking,
          placementCompleted: nextPlacement
        };
      });

      res.status(200).json({ ok: true, ...result });
    } catch (err) {
      handleError(res, err, "recordActivity");
    }
  }

  async function handleSyncLeaderboard(req, res) {
    applyCors(req, res, getAllowedOrigins);
    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return;
    }
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }

    try {
      const decoded = await requireAuth(req);
      const uid = decoded.uid;
      const userSnap = await db.collection("users").doc(uid).get();
      if (!userSnap.exists) {
        res.status(404).json({ ok: false, error: "User profile not found." });
        return;
      }
      const user = userSnap.data() || {};
      const lbRef = db.collection("leaderboard").doc(uid);

      if (user.leaderboardOptIn !== true) {
        await lbRef.delete();
        res.status(200).json({ ok: true, optedIn: false });
        return;
      }

      if (!isPrimaryAdmin(decoded) && user.accountSuspended === true) {
        res.status(403).json({ ok: false, error: "Your account has been suspended. Please contact support." });
        return;
      }

      await assertCanLearnOrAdmin(decoded, user);

      const safeXp = Math.max(0, Math.min(MAX_XP, Math.floor(Number(user.xp) || 0)));
      const safeStreak = Math.max(0, Math.min(MAX_STREAK, Math.floor(Number(user.streakDays) || 0)));
      await lbRef.set({
        userId: uid,
        username: safeString(user.username || "Learner", 40) || "Learner",
        cefrLevel: ["A1", "A2", "B1", "B2", "C1", "C2"].includes(user.cefrLevel)
          ? user.cefrLevel
          : "A1",
        xp: safeXp,
        streakDays: safeStreak,
        updatedAt: serverTimestamp()
      });

      res.status(200).json({ ok: true, optedIn: true, xp: safeXp, streakDays: safeStreak });
    } catch (err) {
      handleError(res, err, "syncLeaderboard");
    }
  }

  /**
   * Deletes user profile and all learning subcollections using chunked batch commits
   * to stay well under Cloudflare Workers' 50-subrequest limit.
   * Intentionally preserves trial_claims, subscriptions, user_subscriptions,
   * payment_orders, payment_transactions, payment_security_events,
   * ai_daily_usage, ai_usage_reservations, and gamification_events.
   */
  async function handleDeleteMyAccount(req, res) {
    applyCors(req, res, getAllowedOrigins);
    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return;
    }
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method not allowed." });
      return;
    }

    try {
      const decoded = await requireAuth(req);
      const uid = decoded.uid;
      const userRef = db.collection("users").doc(uid);

      const snaps = await Promise.all(
        LEARNING_SUBCOLLECTIONS.map((sub) => userRef.collection(sub).get())
      );

      const batch = db.batch();
      let deletedCount = 0;
      for (const snap of snaps) {
        if (!snap.empty) {
          for (const doc of snap.docs) {
            batch.delete(doc.ref);
            deletedCount += 1;
          }
        }
      }
      batch.delete(db.collection("leaderboard").doc(uid));
      batch.delete(userRef);
      await batch.commit();

      res.status(200).json({ ok: true, deleted: true, deletedLearningRecords: deletedCount });
    } catch (err) {
      handleError(res, err, "deleteMyAccount");
    }
  }

  return {
    handleRecordGamificationActivity,
    handleSyncLeaderboard,
    handleDeleteMyAccount
  };
}
