package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.core.FirestoreUsageMonitor
import com.example.data.local.FirestoreCacheManager
import com.example.data.model.AccessRole
import com.example.data.model.AdminAccount
import com.example.data.model.Announcement
import com.example.data.model.AppConfig
import com.example.data.model.CustomGrammar
import com.example.data.model.CustomLesson
import com.example.data.model.CustomVocabulary
import com.example.data.model.FluencyReport
import com.example.data.model.GeneratedLesson
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LessonProgress
import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentTransaction
import com.example.data.model.ReportedProblem
import com.example.data.model.SavedWord
import com.example.data.model.SubscriptionPlan
import com.example.data.model.TestResult
import com.example.data.model.TutorSession
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PagedResult<T>(
    val items: List<T>,
    val lastCursor: DocumentSnapshot?,
    val hasMore: Boolean
)

class SpeakMateRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    val cache: FirestoreCacheManager = FirestoreCacheManager()
) {
    constructor(context: Context) : this(
        db = configureFirestoreInstance(context.applicationContext),
        auth = Firebase.auth,
        cache = FirestoreCacheManager.getInstance(context.applicationContext)
    )

    companion object {
        private const val FIRESTORE_CACHE_SIZE_BYTES = 40L * 1024L * 1024L // 40 MB cap
        private const val MAX_BATCH_DELETE_OPS = 450

        @Volatile
        private var cacheConfigured = false

        private fun configureFirestoreInstance(appContext: Context): FirebaseFirestore {
            val instance = FirebaseFirestore.getInstance(
                appContext.getString(R.string.firestore_database_id)
            )
            if (!cacheConfigured) {
                synchronized(this) {
                    if (!cacheConfigured) {
                        runCatching {
                            val settings = FirebaseFirestoreSettings.Builder()
                                .setLocalCacheSettings(
                                    PersistentCacheSettings.newBuilder()
                                        .setSizeBytes(FIRESTORE_CACHE_SIZE_BYTES)
                                        .build()
                                )
                                .build()
                            instance.firestoreSettings = settings
                        }
                        cacheConfigured = true
                    }
                }
            }
            return instance
        }
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun todayIsoDate(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    private fun <T> Flow<T>.wrapFirestoreFlow(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- User Profile ---
    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        FirestoreUsageMonitor.recordListenerAttach("profile", path)
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("profile", path, 1)
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("profile", path, 1)
                    }
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.also { cache.setLastKnownProfile(userId, it) }
                    } else null
                }
                .wrapFirestoreFlow(OperationType.GET, path, userId)
        )
    }

    suspend fun ensureUserProfileExists(
        defaultUsername: String,
        photoUri: String = ""
    ): Result<UserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            // Reuse in-memory session profile when already hydrated to avoid an extra startup read.
            cache.getLastKnownProfile(uid)?.let { cached ->
                FirestoreUsageMonitor.recordCacheHit("startup", path, 1)
                return Result.success(cached)
            }
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            FirestoreUsageMonitor.recordRead("startup", path, 1)
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = uid, username = defaultUsername.ifBlank { "Learner" })
                cache.setLastKnownProfile(uid, existing)
                Result.success(existing)
            } else {
                val rawName = defaultUsername.trim().take(40)
                val cleanName = if (rawName.length >= 2) rawName else "SpeakMate Learner"
                val today = todayIsoDate()
                val initialRole = if (isPrimaryAdminUser()) "ADMIN" else "USER"
                val payload = mapOf(
                    "userId" to uid,
                    "username" to cleanName,
                    "nativeLanguage" to "Bengali",
                    "learningGoals" to listOf("Fluent Speaking", "Daily Conversation"),
                    "dailyGoalMinutes" to 15L,
                    "cefrLevel" to "A1",
                    "photoUri" to photoUri.take(1000),
                    "xp" to 0L,
                    "streakDays" to 1L,
                    "lastActiveDate" to today,
                    "lessonsCompletedCount" to 0L,
                    "speakingMinutes" to 0L,
                    "placementCompleted" to false,
                    "leaderboardOptIn" to false,
                    "premiumActive" to false,
                    "subscriptionTier" to "FREE",
                    "preferredVoiceName" to "",
                    "speechSpeed" to 1.0,
                    "reminderEnabled" to false,
                    "reminderHour" to 20L,
                    "reminderMinute" to 0L,
                    "onboardingDone" to false,
                    "role" to initialRole,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                FirestoreUsageMonitor.recordWrite("startup", path, 1)
                val created = UserProfile(
                    id = uid,
                    userId = uid,
                    username = cleanName,
                    photoUri = photoUri,
                    lastActiveDate = today,
                    role = initialRole
                )
                cache.setLastKnownProfile(uid, created)
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileFields(
        fields: Map<String, Any?>,
        knownCurrent: UserProfile? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val baseline = knownCurrent ?: cache.getLastKnownProfile(uid)
            val changed = FirestoreCacheManager.filterChangedProfileFields(fields, baseline)
            if (changed.isEmpty()) {
                FirestoreUsageMonitor.recordSkippedNoopWrite("profile", path)
                return Result.success(Unit)
            }
            val sanitized = changed.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(uid).update(sanitized).await()
            FirestoreUsageMonitor.recordWrite("profile", path, 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun awardXpAndActivity(
        xpDelta: Long,
        extraSpeakingMinutes: Long = 0L,
        knownProfile: UserProfile? = null,
        extraIncrementFields: Map<String, Long> = emptyMap()
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val ref = db.collection("users").document(uid)
            val today = todayIsoDate()
            val profile = knownProfile ?: cache.getLastKnownProfile(uid)
            val lastDate: String
            val currentStreak: Long
            val optIn: Boolean
            val baseXp: Long
            val username: String
            val cefr: String

            if (profile != null) {
                FirestoreUsageMonitor.recordCacheHit("xp", path, 1)
                lastDate = profile.lastActiveDate
                currentStreak = profile.streakDays
                optIn = profile.leaderboardOptIn
                baseXp = profile.xp
                username = profile.username.ifBlank { "Learner" }
                cefr = profile.cefrLevel.ifBlank { "A1" }
            } else {
                val snap = ref.get().await()
                FirestoreUsageMonitor.recordRead("xp", path, 1)
                lastDate = snap.getString("lastActiveDate") ?: ""
                currentStreak = snap.getLong("streakDays") ?: 1L
                optIn = snap.getBoolean("leaderboardOptIn") ?: false
                baseXp = snap.getLong("xp") ?: 0L
                username = snap.getString("username") ?: "Learner"
                cefr = snap.getString("cefrLevel") ?: "A1"
            }

            val newStreak = when {
                lastDate == today -> currentStreak
                lastDate.isBlank() -> 1L
                else -> currentStreak + 1L
            }
            val safeXpDelta = xpDelta.coerceAtLeast(0L)
            val updates = mutableMapOf<String, Any>(
                "xp" to FieldValue.increment(safeXpDelta),
                "streakDays" to newStreak,
                "lastActiveDate" to today,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (extraSpeakingMinutes > 0) {
                updates["speakingMinutes"] = FieldValue.increment(extraSpeakingMinutes)
            }
            extraIncrementFields.forEach { (field, delta) ->
                if (delta > 0L) updates[field] = FieldValue.increment(delta)
            }
            ref.update(updates).await()
            FirestoreUsageMonitor.recordWrite("xp", path, 1)

            // Keep cached profile diff-baseline synchronized without extra reads
            profile?.let {
                cache.setLastKnownProfile(
                    uid,
                    it.copy(
                        xp = it.xp + safeXpDelta,
                        streakDays = newStreak,
                        lastActiveDate = today,
                        speakingMinutes = it.speakingMinutes + extraSpeakingMinutes.coerceAtLeast(0L),
                        lessonsCompletedCount = it.lessonsCompletedCount + (extraIncrementFields["lessonsCompletedCount"] ?: 0L)
                    )
                )
            }

            if (optIn) {
                syncLeaderboardEntry(uid, username, cefr, baseXp + safeXpDelta, newStreak)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncLeaderboardEntry(
        uid: String,
        username: String,
        cefrLevel: String,
        xp: Long,
        streakDays: Long
    ): Result<Unit> {
        val path = "leaderboard/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid)
            val cleanName = username.take(40).ifBlank { "Learner" }
            val cleanXp = xp.coerceAtLeast(0L)
            val cleanStreak = streakDays.coerceAtLeast(0L)
            val snapshot = FirestoreCacheManager.LeaderboardSnapshot(
                username = cleanName,
                cefrLevel = cefrLevel,
                xp = cleanXp,
                streakDays = cleanStreak
            )
            if (!cache.shouldWriteLeaderboard(uid, snapshot)) {
                FirestoreUsageMonitor.recordSkippedNoopWrite("leaderboard", path)
                return Result.success(Unit)
            }
            db.collection("leaderboard").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "username" to cleanName,
                    "cefrLevel" to cefrLevel,
                    "xp" to cleanXp,
                    "streakDays" to cleanStreak,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.markLeaderboardWritten(uid, snapshot)
            FirestoreUsageMonitor.recordWrite("leaderboard", path, 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeLeaderboardEntry(uid: String): Result<Unit> {
        val path = "leaderboard/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid)
            db.collection("leaderboard").document(uid).delete().await()
            cache.clearLeaderboardWritten(uid)
            FirestoreUsageMonitor.recordDelete("leaderboard", path, 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeLeaderboard(userId: String): Flow<List<LeaderboardEntry>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("leaderboard", "leaderboard")
        emitAll(
            db.collection("leaderboard")
                .orderBy("xp", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("leaderboard", "leaderboard", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("leaderboard", "leaderboard", snap.size())
                    }
                    snap.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, "leaderboard", userId)
        )
    }

    // --- Lesson Progress ---
    fun observeLessonProgress(userId: String): Flow<List<LessonProgress>> = flow {
        val path = "users/$userId/lesson_progress"
        FirestoreUsageMonitor.recordListenerAttach("course", path)
        emitAll(
            db.collection("users").document(userId).collection("lesson_progress")
                .limit(200)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("course", path, snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("course", path, snap.size())
                    }
                    snap.toObjects(
                        LessonProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, path, userId)
        )
    }

    suspend fun saveLessonProgress(
        lessonId: String,
        category: String,
        cefrLevel: String,
        score: Int,
        feedback: String,
        knownAlreadyCompleted: Boolean? = null,
        knownProfile: UserProfile? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safeId = lessonId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
            path = "users/$uid/lesson_progress/$safeId"
            val docRef = db.collection("users").document(uid)
                .collection("lesson_progress").document(safeId)
            val exists = knownAlreadyCompleted ?: run {
                val snap = docRef.get().await()
                FirestoreUsageMonitor.recordRead("course", path, 1)
                snap.exists()
            }
            if (exists) {
                docRef.update(
                    mapOf(
                        "completed" to true,
                        "score" to score.coerceIn(0, 100).toLong(),
                        "feedback" to feedback.take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                FirestoreUsageMonitor.recordWrite("course", path, 1)
                awardXpAndActivity(xpDelta = 35L, knownProfile = knownProfile)
            } else {
                docRef.set(
                    mapOf(
                        "lessonId" to safeId,
                        "category" to category.take(60),
                        "cefrLevel" to cefrLevel,
                        "completed" to true,
                        "score" to score.coerceIn(0, 100).toLong(),
                        "feedback" to feedback.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                FirestoreUsageMonitor.recordWrite("course", path, 1)
                // Combined single user profile update instead of 2 separate writes
                awardXpAndActivity(
                    xpDelta = 35L,
                    knownProfile = knownProfile,
                    extraIncrementFields = mapOf("lessonsCompletedCount" to 1L)
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Saved Vocabulary & Spaced Repetition ---
    fun observeSavedWords(userId: String): Flow<List<SavedWord>> = flow {
        val path = "users/$userId/saved_words"
        FirestoreUsageMonitor.recordListenerAttach("vocabulary", path)
        emitAll(
            db.collection("users").document(userId).collection("saved_words")
                .limit(300)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("vocabulary", path, snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("vocabulary", path, snap.size())
                    }
                    snap.toObjects(
                        SavedWord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, path, userId)
        )
    }

    suspend fun saveOrToggleWord(
        word: SavedWord,
        knownExisting: SavedWord? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safeId = word.word.lowercase(Locale.US)
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(80)
                .ifBlank { "word_${System.currentTimeMillis()}" }
            path = "users/$uid/saved_words/$safeId"
            // Skip no-op writes if exact state is already saved
            if (knownExisting != null &&
                knownExisting.favorite == word.favorite &&
                knownExisting.masteryLevel == word.masteryLevel.coerceIn(0L, 10L) &&
                knownExisting.repetitions == word.repetitions.coerceIn(0L, 1000L) &&
                knownExisting.nextReviewEpochDay == word.nextReviewEpochDay.coerceAtLeast(0L)
            ) {
                FirestoreUsageMonitor.recordSkippedNoopWrite("vocabulary", path)
                return Result.success(Unit)
            }
            val docRef = db.collection("users").document(uid)
                .collection("saved_words").document(safeId)
            val exists = if (knownExisting != null) {
                true
            } else {
                val snap = docRef.get().await()
                FirestoreUsageMonitor.recordRead("vocabulary", path, 1)
                snap.exists()
            }
            if (exists) {
                docRef.update(
                    mapOf(
                        "favorite" to word.favorite,
                        "masteryLevel" to word.masteryLevel.coerceIn(0L, 10L),
                        "repetitions" to word.repetitions.coerceIn(0L, 1000L),
                        "nextReviewEpochDay" to word.nextReviewEpochDay.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "word" to word.word.take(80),
                        "bengaliMeaning" to word.bengaliMeaning.take(200).ifBlank { "অর্থ দেখুন" },
                        "englishDefinition" to word.englishDefinition.take(400).ifBlank { "English vocabulary word" },
                        "exampleSentence" to word.exampleSentence.take(400).ifBlank { word.word },
                        "category" to word.category.take(60).ifBlank { "General" },
                        "cefrLevel" to word.cefrLevel,
                        "favorite" to word.favorite,
                        "masteryLevel" to word.masteryLevel.coerceIn(0L, 10L),
                        "repetitions" to word.repetitions.coerceIn(0L, 1000L),
                        "nextReviewEpochDay" to word.nextReviewEpochDay.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            FirestoreUsageMonitor.recordWrite("vocabulary", path, 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Tutor Sessions ---
    fun observeTutorSessions(userId: String): Flow<List<TutorSession>> = flow {
        val path = "users/$userId/tutor_sessions"
        FirestoreUsageMonitor.recordListenerAttach("tutor", path)
        emitAll(
            db.collection("users").document(userId).collection("tutor_sessions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("tutor", path, snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("tutor", path, snap.size())
                    }
                    snap.toObjects(
                        TutorSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, path, userId)
        )
    }

    suspend fun saveTutorSession(session: TutorSession): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val isNewGenerated = session.id.isBlank()
            val docRef = if (!isNewGenerated) {
                db.collection("users").document(uid).collection("tutor_sessions").document(session.id)
            } else {
                db.collection("users").document(uid).collection("tutor_sessions").document()
            }
            path = docRef.path
            val summaryHash = (session.transcriptSummary + "|" + session.messageCount).hashCode()
            if (!isNewGenerated && !cache.shouldPersistTutorSession(docRef.id, summaryHash)) {
                FirestoreUsageMonitor.recordSkippedNoopWrite("tutor", path)
                return Result.success(docRef.id)
            }
            // Skip existence read for brand-new generated IDs and sessions already persisted this session
            val exists = when {
                isNewGenerated -> false
                cache.isKnownExistingTutorSession(docRef.id) -> true
                else -> {
                    val snap = docRef.get().await()
                    FirestoreUsageMonitor.recordRead("tutor", path, 1)
                    snap.exists()
                }
            }
            if (exists) {
                docRef.update(
                    mapOf(
                        "title" to session.title.take(120).ifBlank { session.scenario },
                        "transcriptSummary" to session.transcriptSummary.take(8000),
                        "messageCount" to session.messageCount.coerceIn(0L, 500L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "mode" to session.mode,
                        "scenario" to session.scenario.take(80),
                        "difficulty" to session.difficulty,
                        "title" to session.title.take(120).ifBlank { session.scenario },
                        "transcriptSummary" to session.transcriptSummary.take(8000),
                        "messageCount" to session.messageCount.coerceIn(0L, 500L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            cache.markTutorSessionPersisted(docRef.id, summaryHash)
            FirestoreUsageMonitor.recordWrite("tutor", path, 1)
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Fluency X-Ray Reports ---
    fun observeFluencyReports(userId: String): Flow<List<FluencyReport>> =
        db.collection("users").document(userId).collection("fluency_reports")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FluencyReport::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .wrapFirestoreFlow(OperationType.LIST, "users/$userId/fluency_reports", userId)

    suspend fun saveFluencyReport(report: FluencyReport): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("fluency_reports").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "topic" to report.topic.take(160),
                    "transcript" to report.transcript.take(8000),
                    "durationSeconds" to report.durationSeconds.coerceIn(1L, 120L),
                    "wordsPerMinute" to report.wordsPerMinute.coerceIn(0L, 400L),
                    "fillerWordCount" to report.fillerWordCount.coerceIn(0L, 500L),
                    "overallScore" to report.overallScore.coerceIn(0L, 100L),
                    "fluencyScore" to report.fluencyScore.coerceIn(0L, 100L),
                    "grammarScore" to report.grammarScore.coerceIn(0L, 100L),
                    "vocabularyScore" to report.vocabularyScore.coerceIn(0L, 100L),
                    "confidenceScore" to report.confidenceScore.coerceIn(0L, 100L),
                    "strengths" to report.strengths.take(10),
                    "weaknesses" to report.weaknesses.take(10),
                    "correctedSentences" to report.correctedSentences.take(15),
                    "recommendations" to report.recommendations.take(10),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            awardXpAndActivity(xpDelta = 50L, extraSpeakingMinutes = 1L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Generated AI Lessons ---
    fun observeGeneratedLessons(userId: String): Flow<List<GeneratedLesson>> = flow {
        val path = "users/$userId/generated_lessons"
        FirestoreUsageMonitor.recordListenerAttach("lesson_gen", path)
        emitAll(
            db.collection("users").document(userId).collection("generated_lessons")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("lesson_gen", path, snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("lesson_gen", path, snap.size())
                    }
                    snap.toObjects(
                        GeneratedLesson::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, path, userId)
        )
    }

    suspend fun saveGeneratedLesson(lesson: GeneratedLesson): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("generated_lessons").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "title" to lesson.title.take(140).ifBlank { lesson.topic },
                    "cefrLevel" to lesson.cefrLevel,
                    "goal" to lesson.goal.take(160).ifBlank { "Fluency" },
                    "topic" to lesson.topic.take(160),
                    "durationMinutes" to lesson.durationMinutes.coerceIn(5L, 60L),
                    "introduction" to lesson.introduction.take(1500),
                    "grammarSummary" to lesson.grammarSummary.take(2000),
                    "vocabulary" to lesson.vocabulary.take(20),
                    "dialogueLines" to lesson.dialogueLines.take(20),
                    "exercises" to lesson.exercises.take(20),
                    "speakingTask" to lesson.speakingTask.take(1000),
                    "completed" to lesson.completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markGeneratedLessonCompleted(lessonId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/generated_lessons/$lessonId"
            db.collection("users").document(uid)
                .collection("generated_lessons").document(lessonId)
                .update(
                    mapOf(
                        "completed" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            awardXpAndActivity(xpDelta = 40L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Test Results ---
    fun observeTestResults(userId: String): Flow<List<TestResult>> =
        db.collection("users").document(userId).collection("test_results")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(40)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    TestResult::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .wrapFirestoreFlow(OperationType.LIST, "users/$userId/test_results", userId)

    suspend fun saveTestResult(result: TestResult): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("test_results").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "testType" to result.testType,
                    "title" to result.title.take(140),
                    "score" to result.score.coerceIn(0L, 100L),
                    "correctCount" to result.correctCount.coerceIn(0L, 200L),
                    "totalCount" to result.totalCount.coerceIn(1L, 200L),
                    "timeTakenSeconds" to result.timeTakenSeconds.coerceIn(0L, 7200L),
                    "recommendedLevel" to result.recommendedLevel,
                    "summary" to result.summary.take(600),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            awardXpAndActivity(xpDelta = (result.score / 2L).coerceAtLeast(15L))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Announcements & Custom Content (TTL-cached one-shot reads) ---
    suspend fun fetchAnnouncements(forceRefresh: Boolean = false): Result<List<Announcement>> {
        if (!forceRefresh) {
            cache.loadFreshAnnouncements()?.let {
                FirestoreUsageMonitor.recordCacheHit("dashboard", "announcements", it.size.coerceAtLeast(1))
                return Result.success(it)
            }
        }
        return try {
            val snap = db.collection("announcements")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .get()
                .await()
            FirestoreUsageMonitor.recordRead("dashboard", "announcements", snap.size())
            val items = snap.toObjects(
                Announcement::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            cache.saveAnnouncements(items)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cache.getFresh<List<Announcement>>(FirestoreCacheManager.KEY_ANNOUNCEMENTS)?.let {
                return Result.success(it)
            }
            handleFirestoreError(e, OperationType.LIST, "announcements")
            Result.failure(e)
        }
    }

    suspend fun fetchCustomLessons(forceRefresh: Boolean = false): Result<List<CustomLesson>> {
        if (!forceRefresh) {
            cache.loadFreshCustomLessons()?.let {
                FirestoreUsageMonitor.recordCacheHit("course", "custom_lessons", it.size.coerceAtLeast(1))
                return Result.success(it)
            }
        }
        return try {
            val snap = db.collection("custom_lessons")
                .limit(100)
                .get()
                .await()
            FirestoreUsageMonitor.recordRead("course", "custom_lessons", snap.size())
            val items = snap.toObjects(
                CustomLesson::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            cache.saveCustomLessons(items)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "custom_lessons")
            Result.failure(e)
        }
    }

    suspend fun fetchCustomVocabulary(forceRefresh: Boolean = false): Result<List<CustomVocabulary>> {
        if (!forceRefresh) {
            cache.loadFreshCustomVocabulary()?.let {
                FirestoreUsageMonitor.recordCacheHit("vocabulary", "custom_vocabulary", it.size.coerceAtLeast(1))
                return Result.success(it)
            }
        }
        return try {
            val snap = db.collection("custom_vocabulary")
                .limit(200)
                .get()
                .await()
            FirestoreUsageMonitor.recordRead("vocabulary", "custom_vocabulary", snap.size())
            val items = snap.toObjects(
                CustomVocabulary::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            cache.saveCustomVocabulary(items)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "custom_vocabulary")
            Result.failure(e)
        }
    }

    suspend fun fetchCustomGrammar(forceRefresh: Boolean = false): Result<List<CustomGrammar>> {
        if (!forceRefresh) {
            cache.loadFreshCustomGrammar()?.let {
                FirestoreUsageMonitor.recordCacheHit("grammar", "custom_grammar", it.size.coerceAtLeast(1))
                return Result.success(it)
            }
        }
        return try {
            val snap = db.collection("custom_grammar")
                .limit(100)
                .get()
                .await()
            FirestoreUsageMonitor.recordRead("grammar", "custom_grammar", snap.size())
            val items = snap.toObjects(
                CustomGrammar::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            cache.saveCustomGrammar(items)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "custom_grammar")
            Result.failure(e)
        }
    }

    suspend fun fetchAppConfig(forceRefresh: Boolean = false): Result<AppConfig?> {
        if (!forceRefresh) {
            cache.loadFreshAppConfig()?.let {
                FirestoreUsageMonitor.recordCacheHit("startup", "app_config/settings", 1)
                return Result.success(it)
            }
        }
        return try {
            val snap = db.collection("app_config").document("settings")
                .get()
                .await()
            FirestoreUsageMonitor.recordRead("startup", "app_config/settings", 1)
            val cfg = if (snap.exists()) {
                snap.toObject(
                    AppConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else null
            if (cfg != null) cache.saveAppConfig(cfg)
            Result.success(cfg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "app_config/settings")
            Result.failure(e)
        }
    }

    fun observeAnnouncements(userId: String): Flow<List<Announcement>> =
        db.collection("announcements")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    Announcement::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .wrapFirestoreFlow(OperationType.LIST, "announcements", userId)

    fun observeCustomLessons(userId: String): Flow<List<CustomLesson>> =
        db.collection("custom_lessons")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CustomLesson::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .wrapFirestoreFlow(OperationType.LIST, "custom_lessons", userId)

    fun observeCustomVocabulary(userId: String): Flow<List<CustomVocabulary>> =
        db.collection("custom_vocabulary")
            .limit(200)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CustomVocabulary::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .wrapFirestoreFlow(OperationType.LIST, "custom_vocabulary", userId)

    fun observeCustomGrammar(userId: String): Flow<List<CustomGrammar>> =
        db.collection("custom_grammar")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CustomGrammar::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .wrapFirestoreFlow(OperationType.LIST, "custom_grammar", userId)

    fun observeAppConfig(userId: String): Flow<AppConfig?> =
        db.collection("app_config").document("settings")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(
                        AppConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else null
            }
            .wrapFirestoreFlow(OperationType.GET, "app_config/settings", userId)

    suspend fun submitProblemReport(category: String, description: String): Result<Unit> {
        var path = "reported_problems"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("reported_problems").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "category" to category.take(60),
                    "description" to description.trim().take(1500),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Admin & Staff Operations (enforced server-side by firestore.rules) ---
    fun isPrimaryAdminUser(): Boolean {
        val email = auth.currentUser?.email?.trim()?.lowercase(Locale.US)
        val verified = auth.currentUser?.isEmailVerified == true
        return verified && email == "ishanmukherjee60@gmail.com"
    }

    suspend fun checkUserAccessRole(userId: String, forceRefresh: Boolean = false): AccessRole {
        if (!forceRefresh) {
            cache.getCachedAccessRole(userId)?.let {
                FirestoreUsageMonitor.recordCacheHit("startup", "admins", 1)
                return it
            }
        }
        return try {
            val user = auth.currentUser
            if (user != null && (user.email.isNullOrBlank() || !user.isEmailVerified)) {
                runCatching { user.reload().await() }
            }
            if (isPrimaryAdminUser()) {
                val cachedProfile = cache.getLastKnownProfile(userId)
                if (cachedProfile == null || cachedProfile.role != "ADMIN") {
                    runCatching {
                        val ref = db.collection("users").document(userId)
                        val snap = ref.get().await()
                        FirestoreUsageMonitor.recordRead("startup", "users/$userId", 1)
                        if (snap.exists() && snap.getString("role") != "ADMIN") {
                            ref.update(
                                mapOf(
                                    "role" to "ADMIN",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            FirestoreUsageMonitor.recordWrite("startup", "users/$userId", 1)
                        }
                    }
                }
                return AccessRole.ADMIN.also { cache.setCachedAccessRole(userId, it) }
            }
            val isStaffMember = db.collection("admins").document(userId).get().await().also {
                FirestoreUsageMonitor.recordRead("startup", "admins/$userId", 1)
            }.exists()
            val role = if (isStaffMember) AccessRole.STAFF else AccessRole.USER
            cache.setCachedAccessRole(userId, role)
            role
        } catch (_: Exception) {
            AccessRole.USER
        }
    }

    suspend fun checkIsAdmin(userId: String): Boolean = checkUserAccessRole(userId).canAccessPanel

    private suspend fun assertCanModerateTarget(targetUid: String) {
        val callerUid = requireUserId()
        if (isPrimaryAdminUser()) return
        if (targetUid == callerUid) {
            throw SecurityException("Staff cannot modify their own elevated access.")
        }
        val isTargetInStaffRegistry = runCatching {
            val snap = db.collection("admins").document(targetUid).get().await()
            FirestoreUsageMonitor.recordRead("admin", "admins/$targetUid", 1)
            snap.exists()
        }.getOrDefault(true)
        val targetUserRole = runCatching {
            val snap = db.collection("users").document(targetUid).get().await()
            FirestoreUsageMonitor.recordRead("admin", "users/$targetUid", 1)
            snap.getString("role")?.uppercase(Locale.US)
        }.getOrNull()
        if (isTargetInStaffRegistry || (targetUserRole != null && targetUserRole != "USER")) {
            throw SecurityException("Staff cannot modify Primary Admin or other Staff accounts.")
        }
    }

    fun observeAllUsersForAdmin(adminUid: String, pageSize: Long = 100L): Flow<List<UserProfile>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("admin", "users")
        emitAll(
            db.collection("users")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(pageSize.coerceIn(1L, 200L))
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("admin", "users", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("admin", "users", snap.size())
                    }
                    snap.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, "users", adminUid)
        )
    }

    suspend fun fetchUsersPageForAdmin(
        pageSize: Long = 50L,
        startAfter: DocumentSnapshot? = null
    ): Result<PagedResult<UserProfile>> = try {
        requireUserId()
        var query: Query = db.collection("users")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(pageSize.coerceIn(1L, 100L))
        if (startAfter != null) query = query.startAfter(startAfter)
        val snap = query.get().await()
        FirestoreUsageMonitor.recordRead("admin", "users", snap.size())
        val items = snap.toObjects(
            UserProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        Result.success(
            PagedResult(
                items = items,
                lastCursor = snap.documents.lastOrNull(),
                hasMore = snap.size() >= pageSize.toInt()
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "users")
        Result.failure(e)
    }

    fun observeAllReportedProblemsForAdmin(adminUid: String): Flow<List<ReportedProblem>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("admin", "reported_problems")
        emitAll(
            db.collection("reported_problems")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("admin", "reported_problems", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("admin", "reported_problems", snap.size())
                    }
                    snap.toObjects(
                        ReportedProblem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, "reported_problems", adminUid)
        )
    }

    fun observeAdminsForAdmin(adminUid: String): Flow<List<AdminAccount>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("admin", "admins")
        emitAll(
            db.collection("admins")
                .limit(50)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("admin", "admins", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("admin", "admins", snap.size())
                    }
                    snap.toObjects(
                        AdminAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, "admins", adminUid)
        )
    }

    suspend fun adminUpdateUserProfile(
        targetUid: String,
        premiumActive: Boolean,
        subscriptionTier: String,
        cefrLevel: String,
        xp: Long,
        streakDays: Long,
        accountSuspended: Boolean,
        suspensionReason: String,
        knownCurrent: UserProfile? = null
    ): Result<Unit> {
        val docRef = db.collection("users").document(targetUid)
        val validTier = subscriptionTier.uppercase().takeIf {
            it in setOf("FREE", "PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY")
        } ?: if (premiumActive) "PREMIUM_MONTHLY" else "FREE"
        val validCefr = cefrLevel.uppercase().takeIf {
            it in setOf("A1", "A2", "B1", "B2", "C1", "C2")
        } ?: "A1"
        val safeXp = xp.coerceIn(0L, 10_000_000L)
        val safeStreak = streakDays.coerceIn(0L, 36_500L)
        val safeReason = if (accountSuspended) suspensionReason.trim().take(300) else ""
        return try {
            requireUserId()
            assertCanModerateTarget(targetUid)
            val nonEntitlementChanged = knownCurrent == null ||
                knownCurrent.cefrLevel != validCefr ||
                knownCurrent.xp != safeXp ||
                knownCurrent.streakDays != safeStreak ||
                knownCurrent.accountSuspended != accountSuspended ||
                knownCurrent.suspensionReason != safeReason
            if (nonEntitlementChanged) {
                docRef.update(
                    mapOf(
                        "cefrLevel" to validCefr,
                        "xp" to safeXp,
                        "streakDays" to safeStreak,
                        "accountSuspended" to accountSuspended,
                        "suspensionReason" to safeReason,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                FirestoreUsageMonitor.recordWrite("admin", docRef.path, 1)
            } else {
                FirestoreUsageMonitor.recordSkippedNoopWrite("admin", docRef.path)
            }
            // Entitlement fields are locked to backend-only writes via Cloud Functions
            val curActive: Boolean
            val curTier: String
            if (knownCurrent != null) {
                curActive = knownCurrent.premiumActive
                curTier = knownCurrent.subscriptionTier
            } else {
                val currentSnap = docRef.get().await()
                FirestoreUsageMonitor.recordRead("admin", docRef.path, 1)
                curActive = currentSnap.getBoolean("premiumActive") ?: false
                curTier = currentSnap.getString("subscriptionTier") ?: "FREE"
            }
            val nextActive = validTier != "FREE" && premiumActive
            val nextTier = if (nextActive) validTier else "FREE"
            if (curActive != nextActive || curTier != nextTier) {
                val res = FamGatewayApiClient.adminUpdateUserSubscription(targetUid, nextTier)
                if (res.isFailure) return res
                cache.invalidateSubscriptionState(targetUid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSubscriptionStatus(
        targetUid: String,
        tier: String,
        durationDays: Int = 0
    ): Result<Unit> {
        val validTier = tier.uppercase().takeIf {
            it in setOf("FREE", "PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY")
        } ?: "FREE"
        return try {
            requireUserId()
            assertCanModerateTarget(targetUid)
            FamGatewayApiClient.adminUpdateUserSubscription(targetUid, validTier, durationDays)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun adminSetUserBanStatus(
        targetUid: String,
        banned: Boolean,
        reason: String
    ): Result<Unit> {
        val docRef = db.collection("users").document(targetUid)
        val cleanReason = if (banned) {
            reason.trim().take(300).ifBlank { "Banned by administrator" }
        } else {
            ""
        }
        return try {
            requireUserId()
            assertCanModerateTarget(targetUid)
            docRef.update(
                mapOf(
                    "accountSuspended" to banned,
                    "suspensionReason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminResetUserProgress(targetUid: String): Result<Unit> {
        val docRef = db.collection("users").document(targetUid)
        return try {
            requireUserId()
            assertCanModerateTarget(targetUid)
            docRef.update(
                mapOf(
                    "xp" to 0L,
                    "streakDays" to 1L,
                    "lessonsCompletedCount" to 0L,
                    "speakingMinutes" to 0L,
                    "placementCompleted" to false,
                    "onboardingDone" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching { db.collection("leaderboard").document(targetUid).delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteUserAccount(targetUid: String): Result<Unit> {
        val userRef = db.collection("users").document(targetUid)
        return try {
            requireUserId()
            assertCanModerateTarget(targetUid)
            val subCollections = listOf(
                "lesson_progress",
                "saved_words",
                "tutor_sessions",
                "fluency_reports",
                "generated_lessons",
                "test_results"
            )
            for (sub in subCollections) {
                deleteSubCollectionBatched(userRef, sub)
            }
            runCatching { db.collection("leaderboard").document(targetUid).delete().await() }
            if (isPrimaryAdminUser()) {
                runCatching { db.collection("admins").document(targetUid).delete().await() }
            }
            userRef.delete().await()
            FirestoreUsageMonitor.recordDelete("admin", userRef.path, 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminPromoteAsStaff(targetUid: String, label: String): Result<Unit> {
        if (!isPrimaryAdminUser()) {
            return Result.failure(SecurityException("Only Primary Admin can promote users as Staff."))
        }
        val cleanUid = targetUid.trim()
        if (!cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
            return Result.failure(IllegalArgumentException("Learner not found. Please pick a learner from the list or enter their exact name."))
        }
        val docRef = db.collection("admins").document(cleanUid)
        return try {
            val granterUid = requireUserId()
            if (cleanUid == granterUid) {
                return Result.failure(IllegalArgumentException("Primary Admin already owns full system privileges."))
            }
            docRef.set(
                mapOf(
                    "userId" to cleanUid,
                    "label" to label.trim().take(80).ifBlank { "Staff" },
                    "role" to "STAFF",
                    "grantedBy" to granterUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                val userRef = db.collection("users").document(cleanUid)
                if (userRef.get().await().exists()) {
                    userRef.update(
                        mapOf(
                            "role" to "STAFF",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDispromoteStaff(targetUid: String): Result<Unit> {
        if (!isPrimaryAdminUser()) {
            return Result.failure(SecurityException("Only Primary Admin can dispromote Staff."))
        }
        val docRef = db.collection("admins").document(targetUid)
        return try {
            val granterUid = requireUserId()
            if (targetUid == granterUid) {
                return Result.failure(IllegalArgumentException("Primary Admin cannot be dispromoted."))
            }
            docRef.delete().await()
            runCatching {
                val userRef = db.collection("users").document(targetUid)
                if (userRef.get().await().exists()) {
                    userRef.update(
                        mapOf(
                            "role" to "USER",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminPublishAnnouncement(title: String, message: String, priority: String): Result<Unit> {
        val docRef = db.collection("announcements").document()
        return try {
            requireUserId()
            docRef.set(
                mapOf(
                    "title" to title.trim().take(120),
                    "message" to message.trim().take(1000),
                    "priority" to priority,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.invalidate(FirestoreCacheManager.KEY_ANNOUNCEMENTS)
            FirestoreUsageMonitor.recordWrite("admin", "announcements", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminToggleAnnouncementActive(announcementId: String, active: Boolean): Result<Unit> {
        val docRef = db.collection("announcements").document(announcementId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.invalidate(FirestoreCacheManager.KEY_ANNOUNCEMENTS)
            FirestoreUsageMonitor.recordWrite("admin", "announcements", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteAnnouncement(announcementId: String): Result<Unit> {
        val docRef = db.collection("announcements").document(announcementId)
        return try {
            requireUserId()
            docRef.delete().await()
            cache.invalidate(FirestoreCacheManager.KEY_ANNOUNCEMENTS)
            FirestoreUsageMonitor.recordDelete("admin", "announcements", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminPublishCustomLesson(lesson: CustomLesson): Result<Unit> {
        val docRef = db.collection("custom_lessons").document()
        return try {
            requireUserId()
            val safeTitle = lesson.title.trim().take(140).ifBlank { "Custom Lesson" }
            docRef.set(
                mapOf(
                    "title" to safeTitle,
                    "category" to lesson.category.trim().take(60).ifBlank { "Spoken English" },
                    "cefrLevel" to lesson.cefrLevel.takeIf { it in setOf("A1", "A2", "B1", "B2", "C1", "C2") }.orEmpty().ifBlank { "B1" },
                    "introduction" to lesson.introduction.trim().take(1500).ifBlank { safeTitle },
                    "explanation" to lesson.explanation.trim().take(3000).ifBlank { safeTitle },
                    "examples" to lesson.examples.take(20),
                    "published" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.invalidate(FirestoreCacheManager.KEY_CUSTOM_LESSONS)
            FirestoreUsageMonitor.recordWrite("admin", "custom_lessons", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminToggleCustomLessonPublished(lessonId: String, published: Boolean): Result<Unit> {
        val docRef = db.collection("custom_lessons").document(lessonId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "published" to published,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.invalidate(FirestoreCacheManager.KEY_CUSTOM_LESSONS)
            FirestoreUsageMonitor.recordWrite("admin", "custom_lessons", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteCustomLesson(lessonId: String): Result<Unit> {
        val docRef = db.collection("custom_lessons").document(lessonId)
        return try {
            requireUserId()
            docRef.delete().await()
            cache.invalidate(FirestoreCacheManager.KEY_CUSTOM_LESSONS)
            FirestoreUsageMonitor.recordDelete("admin", "custom_lessons", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminPublishVocabulary(vocab: CustomVocabulary): Result<Unit> {
        val docRef = db.collection("custom_vocabulary").document()
        return try {
            requireUserId()
            val safeWord = vocab.word.trim().take(80).ifBlank { "Vocabulary" }
            docRef.set(
                mapOf(
                    "word" to safeWord,
                    "bengaliMeaning" to vocab.bengaliMeaning.trim().take(200).ifBlank { safeWord },
                    "englishDefinition" to vocab.englishDefinition.trim().take(400).ifBlank { safeWord },
                    "exampleSentence" to vocab.exampleSentence.trim().take(400).ifBlank { safeWord },
                    "category" to vocab.category.trim().take(60).ifBlank { "General" },
                    "cefrLevel" to vocab.cefrLevel.takeIf { it in setOf("A1", "A2", "B1", "B2", "C1", "C2") }.orEmpty().ifBlank { "B1" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.invalidate(FirestoreCacheManager.KEY_CUSTOM_VOCAB)
            FirestoreUsageMonitor.recordWrite("admin", "custom_vocabulary", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteCustomVocabulary(wordId: String): Result<Unit> {
        val docRef = db.collection("custom_vocabulary").document(wordId)
        return try {
            requireUserId()
            docRef.delete().await()
            cache.invalidate(FirestoreCacheManager.KEY_CUSTOM_VOCAB)
            FirestoreUsageMonitor.recordDelete("admin", "custom_vocabulary", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminPublishGrammar(grammar: CustomGrammar): Result<Unit> {
        val docRef = db.collection("custom_grammar").document()
        return try {
            requireUserId()
            val safeTitle = grammar.title.trim().take(120).ifBlank { "Grammar Note" }
            val safeExp = grammar.explanation.trim().take(3000).ifBlank { safeTitle }
            docRef.set(
                mapOf(
                    "title" to safeTitle,
                    "explanation" to safeExp,
                    "bengaliExplanation" to grammar.bengaliExplanation.trim().take(3000).ifBlank { safeExp },
                    "examples" to grammar.examples.take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.invalidate(FirestoreCacheManager.KEY_CUSTOM_GRAMMAR)
            FirestoreUsageMonitor.recordWrite("admin", "custom_grammar", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteCustomGrammar(topicId: String): Result<Unit> {
        val docRef = db.collection("custom_grammar").document(topicId)
        return try {
            requireUserId()
            docRef.delete().await()
            cache.invalidate(FirestoreCacheManager.KEY_CUSTOM_GRAMMAR)
            FirestoreUsageMonitor.recordDelete("admin", "custom_grammar", 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminResolveProblem(reportId: String, newStatus: String): Result<Unit> {
        val docRef = db.collection("reported_problems").document(reportId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteReportedProblem(reportId: String): Result<Unit> {
        val docRef = db.collection("reported_problems").document(reportId)
        return try {
            requireUserId()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateAppConfig(config: AppConfig): Result<Unit> {
        if (!isPrimaryAdminUser()) {
            return Result.failure(SecurityException("Only Primary Admin can update app-wide system controls."))
        }
        val docRef = db.collection("app_config").document("settings")
        val coachStyle = config.defaultCoachStyle.uppercase().takeIf {
            it in setOf("FRIENDLY", "STRICT", "IELTS", "BUSINESS")
        } ?: "FRIENDLY"
        return try {
            requireUserId()
            docRef.set(
                mapOf(
                    "freeDailyAiLimit" to config.freeDailyAiLimit.coerceIn(1L, 100L),
                    "freeDailyLessonGeneratorLimit" to config.freeDailyLessonGeneratorLimit.coerceIn(1L, 50L),
                    "adsEnabledForFree" to config.adsEnabledForFree,
                    "monthlyPriceDisplay" to config.monthlyPriceDisplay.trim().take(40).ifBlank { "$7.99/month" },
                    "yearlyPriceDisplay" to config.yearlyPriceDisplay.trim().take(40).ifBlank { "$59.99/year" },
                    "maintenanceMode" to config.maintenanceMode,
                    "maintenanceMessage" to config.maintenanceMessage.trim().take(400)
                        .ifBlank { "SpeakMate AI is undergoing scheduled improvements. Please check back shortly." },
                    "tutorEnabled" to config.tutorEnabled,
                    "fluencyXRayEnabled" to config.fluencyXRayEnabled,
                    "lessonGeneratorEnabled" to config.lessonGeneratorEnabled,
                    "aiTeacherEnabled" to config.aiTeacherEnabled,
                    "aiVoiceEnabled" to config.aiVoiceEnabled,
                    "leaderboardEnabled" to config.leaderboardEnabled,
                    "courseEnabled" to config.courseEnabled,
                    "grammarEnabled" to config.grammarEnabled,
                    "vocabularyEnabled" to config.vocabularyEnabled,
                    "readingLabEnabled" to config.readingLabEnabled,
                    "assessmentsEnabled" to config.assessmentsEnabled,
                    "subscriptionsEnabled" to config.subscriptionsEnabled,
                    "defaultCoachStyle" to coachStyle,
                    "forceFastAiMode" to config.forceFastAiMode,
                    "globalBannerText" to config.globalBannerText.trim().take(300),
                    "defaultReminderHour" to config.defaultReminderHour.coerceIn(0L, 23L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            cache.saveAppConfig(config)
            FirestoreUsageMonitor.recordWrite("admin", docRef.path, 1)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Export & Account Deletion (optimized with server aggregation + WriteBatch) ---
    suspend fun exportUserDataSummary(userId: String): Result<String> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val cached = cache.getLastKnownProfile(uid)
            val username: String
            val cefr: String
            val xp: Long
            val streak: Long
            if (cached != null) {
                FirestoreUsageMonitor.recordCacheHit("profile", "users/$uid", 1)
                username = cached.username
                cefr = cached.cefrLevel
                xp = cached.xp
                streak = cached.streakDays
            } else {
                val profile = userRef.get().await().data
                FirestoreUsageMonitor.recordRead("profile", "users/$uid", 1)
                username = profile?.get("username")?.toString().orEmpty()
                cefr = profile?.get("cefrLevel")?.toString().orEmpty()
                xp = (profile?.get("xp") as? Number)?.toLong() ?: 0L
                streak = (profile?.get("streakDays") as? Number)?.toLong() ?: 0L
            }
            // Server-side count aggregations cost ~1 read per 1,000 docs instead of 1 read per doc.
            val progressCount = userRef.collection("lesson_progress").count().get(AggregateSource.SERVER).await().count
            val wordsCount = userRef.collection("saved_words").count().get(AggregateSource.SERVER).await().count
            val reportsCount = userRef.collection("fluency_reports").count().get(AggregateSource.SERVER).await().count
            val testsCount = userRef.collection("test_results").count().get(AggregateSource.SERVER).await().count
            FirestoreUsageMonitor.recordRead("profile", "users/$uid/aggregations", 4)
            val summary = buildString {
                appendLine("=== SpeakMate AI Learning Summary ===")
                appendLine("Display Name: $username")
                appendLine("CEFR Level: $cefr")
                appendLine("XP: $xp")
                appendLine("Streak Days: $streak")
                appendLine("Lessons Completed: $progressCount")
                appendLine("Saved Vocabulary Words: $wordsCount")
                appendLine("Fluency X-Ray Reports: $reportsCount")
                appendLine("Assessments Taken: $testsCount")
            }
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            Result.failure(e)
        }
    }

    private suspend fun deleteSubCollectionBatched(userRef: com.google.firebase.firestore.DocumentReference, sub: String) {
        val docs = userRef.collection(sub).get().await()
        FirestoreUsageMonitor.recordRead("delete", "${userRef.path}/$sub", docs.size())
        if (docs.isEmpty) return
        docs.documents.chunked(MAX_BATCH_DELETE_OPS).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
            FirestoreUsageMonitor.recordDelete("delete", "${userRef.path}/$sub", chunk.size)
        }
    }

    suspend fun deleteAccountData(userId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val subCollections = listOf(
                "lesson_progress",
                "saved_words",
                "tutor_sessions",
                "fluency_reports",
                "generated_lessons",
                "test_results"
            )
            for (sub in subCollections) {
                deleteSubCollectionBatched(userRef, sub)
            }
            db.collection("leaderboard").document(uid).delete().await()
            userRef.delete().await()
            FirestoreUsageMonitor.recordDelete("delete", "users/$uid", 2)
            cache.clearAll()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId")
            Result.failure(e)
        }
    }

    // --- FamGateway Subscriptions & Payments ---
    suspend fun fetchSubscriptionPlans(forceRefresh: Boolean = false): Result<List<SubscriptionPlan>> {
        if (!forceRefresh) {
            cache.loadFreshSubscriptionPlans()?.let {
                FirestoreUsageMonitor.recordCacheHit("plans", "subscription_plans", it.size.coerceAtLeast(1))
                return Result.success(it)
            }
        }
        return try {
            val snap = db.collection("subscription_plans")
                .limit(20)
                .get()
                .await()
            FirestoreUsageMonitor.recordRead("plans", "subscription_plans", snap.size())
            val items = snap.toObjects(
                SubscriptionPlan::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.sortOrder }
            cache.saveSubscriptionPlans(items)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "subscription_plans")
            Result.failure(e)
        }
    }

    fun observeSubscriptionPlans(): Flow<List<SubscriptionPlan>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("plans", "subscription_plans")
        emitAll(
            db.collection("subscription_plans")
                .limit(20)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("plans", "subscription_plans", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("plans", "subscription_plans", snap.size())
                    }
                    snap.toObjects(
                        SubscriptionPlan::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sortOrder }
                }
                .wrapFirestoreFlow(OperationType.LIST, "subscription_plans", currentUidOrNull())
        )
    }

    fun observeMySubscription(userId: String): Flow<UserSubscription?> = flow {
        val path = "subscriptions/$userId"
        FirestoreUsageMonitor.recordListenerAttach("plans", path)
        emitAll(
            db.collection("subscriptions").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("plans", path, 1)
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("plans", path, 1)
                    }
                    if (!snap.exists()) null
                    else snap.toObject(
                        UserSubscription::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.GET, path, userId)
        )
    }

    fun observeMyPaymentOrders(userId: String): Flow<List<PaymentOrder>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("plans", "payment_orders")
        emitAll(
            db.collection("payment_orders")
                .whereEqualTo("uid", userId)
                .limit(30)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("plans", "payment_orders", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("plans", "payment_orders", snap.size())
                    }
                    snap.toObjects(
                        PaymentOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .wrapFirestoreFlow(OperationType.LIST, "payment_orders", userId)
        )
    }

    fun observeMyPaymentTransactions(userId: String): Flow<List<PaymentTransaction>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("plans", "payment_transactions")
        emitAll(
            db.collection("payment_transactions")
                .whereEqualTo("uid", userId)
                .limit(30)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("plans", "payment_transactions", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("plans", "payment_transactions", snap.size())
                    }
                    snap.toObjects(
                        PaymentTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .wrapFirestoreFlow(OperationType.LIST, "payment_transactions", userId)
        )
    }

    fun observeAllSubscriptions(adminUid: String): Flow<List<UserSubscription>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("admin", "subscriptions")
        emitAll(
            db.collection("subscriptions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("admin", "subscriptions", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("admin", "subscriptions", snap.size())
                    }
                    snap.toObjects(
                        UserSubscription::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, "subscriptions", adminUid)
        )
    }

    fun observeAllPaymentOrders(adminUid: String): Flow<List<PaymentOrder>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("admin", "payment_orders")
        emitAll(
            db.collection("payment_orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("admin", "payment_orders", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("admin", "payment_orders", snap.size())
                    }
                    snap.toObjects(
                        PaymentOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, "payment_orders", adminUid)
        )
    }

    suspend fun fetchOrdersPageForAdmin(
        pageSize: Long = 50L,
        startAfter: DocumentSnapshot? = null
    ): Result<PagedResult<PaymentOrder>> = try {
        requireUserId()
        var query: Query = db.collection("payment_orders")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(pageSize.coerceIn(1L, 100L))
        if (startAfter != null) query = query.startAfter(startAfter)
        val snap = query.get().await()
        FirestoreUsageMonitor.recordRead("admin", "payment_orders", snap.size())
        Result.success(
            PagedResult(
                items = snap.toObjects(
                    PaymentOrder::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ),
                lastCursor = snap.documents.lastOrNull(),
                hasMore = snap.size() >= pageSize.toInt()
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "payment_orders")
        Result.failure(e)
    }

    fun observeAllPaymentTransactions(adminUid: String): Flow<List<PaymentTransaction>> = flow {
        FirestoreUsageMonitor.recordListenerAttach("admin", "payment_transactions")
        emitAll(
            db.collection("payment_transactions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        FirestoreUsageMonitor.recordRead("admin", "payment_transactions", snap.size())
                    } else {
                        FirestoreUsageMonitor.recordCacheHit("admin", "payment_transactions", snap.size())
                    }
                    snap.toObjects(
                        PaymentTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreFlow(OperationType.LIST, "payment_transactions", adminUid)
        )
    }

    private fun currentUidOrNull(): String = auth.currentUser?.uid.orEmpty()
}
