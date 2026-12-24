package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.AccessRole
import com.example.data.model.Announcement
import com.example.data.model.AppConfig
import com.example.data.model.CustomGrammar
import com.example.data.model.CustomLesson
import com.example.data.model.CustomVocabulary
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Simple key-value persistence abstraction so cache TTL logic can be unit-tested
 * cleanly on the JVM without Android framework mocks.
 */
interface CacheKeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun clear()
}

private class SharedPrefsCacheStore(private val prefs: SharedPreferences) : CacheKeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
    override fun clear() {
        prefs.edit().clear().apply()
    }
}

/**
 * Intelligent TTL cache for **strictly non-sensitive** catalog and dashboard data
 * (public announcements, custom lessons/vocabulary/grammar, app configuration, and
 * subscription plan display metadata).
 *
 * SECURITY BOUNDARIES:
 * - Never stores auth tokens, payment secrets, UTR numbers, or payment order payloads.
 * - Never treats cached subscription state as the final authority for premium access.
 *   Use [isSubscriptionStillValid] together with backend verification (`checkMySubscription`).
 * - Always call [clearAll] on logout or account switch.
 */
class FirestoreCacheManager(
    private val store: CacheKeyValueStore? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    data class CacheEntry<T>(
        val value: T,
        val storedAtMs: Long,
        val ttlMs: Long
    ) {
        fun isFresh(nowMs: Long): Boolean = nowMs >= storedAtMs && (nowMs - storedAtMs) < ttlMs
    }

    data class LeaderboardSnapshot(
        val username: String,
        val cefrLevel: String,
        val xp: Long,
        val streakDays: Long
    )

    private val memoryEntries = ConcurrentHashMap<String, CacheEntry<Any>>()
    private val sessionRoles = ConcurrentHashMap<String, Pair<AccessRole, Long>>()
    private val lastProfileByUid = ConcurrentHashMap<String, UserProfile>()
    private val lastLeaderboardByUid = ConcurrentHashMap<String, LeaderboardSnapshot>()
    private val lastSubscriptionSyncMs = ConcurrentHashMap<String, Long>()
    private val lastTutorSessionHashById = ConcurrentHashMap<String, Int>()
    private val knownExistingTutorSessionIds = ConcurrentHashMap.newKeySet<String>()

    fun <T : Any> getFresh(key: String): T? {
        val now = clockMs()
        @Suppress("UNCHECKED_CAST")
        val mem = memoryEntries[key] as? CacheEntry<T>
        if (mem != null && mem.isFresh(now)) return mem.value
        return null
    }

    fun <T : Any> getStaleOrFresh(key: String): T? {
        @Suppress("UNCHECKED_CAST")
        return (memoryEntries[key] as? CacheEntry<T>)?.value
    }

    fun <T : Any> put(key: String, value: T, ttlMs: Long) {
        memoryEntries[key] = CacheEntry(value, clockMs(), ttlMs)
    }

    fun putRawJson(key: String, payloadJson: String, ttlMs: Long) {
        val wrapper = JSONObject()
            .put("storedAtMs", clockMs())
            .put("ttlMs", ttlMs)
            .put("payload", payloadJson)
        store?.putString(key, wrapper.toString())
    }

    fun getFreshRawJson(key: String): String? {
        val raw = store?.getString(key) ?: return null
        return runCatching {
            val wrapper = JSONObject(raw)
            val storedAt = wrapper.optLong("storedAtMs", 0L)
            val ttl = wrapper.optLong("ttlMs", 0L)
            val now = clockMs()
            if (now >= storedAt && (now - storedAt) < ttl) {
                wrapper.optString("payload").takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrNull()
    }

    fun invalidate(key: String) {
        memoryEntries.remove(key)
        store?.remove(key)
    }

    // --- Session-scoped diff & throttling helpers (never authoritative for premium) ---

    fun getCachedAccessRole(uid: String, ttlMs: Long = ROLE_CACHE_TTL_MS): AccessRole? {
        val entry = sessionRoles[uid] ?: return null
        return if ((clockMs() - entry.second) < ttlMs) entry.first else null
    }

    fun setCachedAccessRole(uid: String, role: AccessRole) {
        sessionRoles[uid] = role to clockMs()
    }

    fun invalidateAccessRole(uid: String) {
        sessionRoles.remove(uid)
    }

    fun getLastKnownProfile(uid: String): UserProfile? = lastProfileByUid[uid]

    fun setLastKnownProfile(uid: String, profile: UserProfile) {
        lastProfileByUid[uid] = profile
    }

    fun shouldSyncSubscription(
        uid: String,
        minIntervalMs: Long = SUBSCRIPTION_SYNC_COOLDOWN_MS,
        force: Boolean = false
    ): Boolean {
        if (force) return true
        val last = lastSubscriptionSyncMs[uid] ?: return true
        return (clockMs() - last) >= minIntervalMs
    }

    fun markSubscriptionSynced(uid: String) {
        lastSubscriptionSyncMs[uid] = clockMs()
    }

    fun invalidateSubscriptionState(uid: String? = null) {
        invalidate(KEY_SUBSCRIPTION_PLANS)
        if (uid != null) {
            lastSubscriptionSyncMs.remove(uid)
            lastProfileByUid.remove(uid)
        } else {
            lastSubscriptionSyncMs.clear()
            lastProfileByUid.clear()
        }
    }

    fun shouldWriteLeaderboard(uid: String, snapshot: LeaderboardSnapshot): Boolean {
        return lastLeaderboardByUid[uid] != snapshot
    }

    fun markLeaderboardWritten(uid: String, snapshot: LeaderboardSnapshot) {
        lastLeaderboardByUid[uid] = snapshot
    }

    fun clearLeaderboardWritten(uid: String) {
        lastLeaderboardByUid.remove(uid)
    }

    fun shouldPersistTutorSession(sessionId: String, summaryHash: Int): Boolean {
        if (sessionId.isBlank()) return true
        return lastTutorSessionHashById[sessionId] != summaryHash
    }

    fun markTutorSessionPersisted(sessionId: String, summaryHash: Int) {
        if (sessionId.isBlank()) return
        lastTutorSessionHashById[sessionId] = summaryHash
        knownExistingTutorSessionIds.add(sessionId)
    }

    fun isKnownExistingTutorSession(sessionId: String): Boolean =
        sessionId.isNotBlank() && knownExistingTutorSessionIds.contains(sessionId)

    fun clearAll() {
        memoryEntries.clear()
        sessionRoles.clear()
        lastProfileByUid.clear()
        lastLeaderboardByUid.clear()
        lastSubscriptionSyncMs.clear()
        lastTutorSessionHashById.clear()
        knownExistingTutorSessionIds.clear()
        store?.clear()
    }

    // --- Non-sensitive JSON serializers for persistent catalog caching ---

    fun saveAnnouncements(items: List<Announcement>) {
        put(KEY_ANNOUNCEMENTS, items, ANNOUNCEMENTS_TTL_MS)
        val arr = JSONArray()
        items.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("title", a.title)
                    .put("message", a.message)
                    .put("priority", a.priority)
                    .put("active", a.active)
                    .put("createdMs", a.createdAt?.toDate()?.time ?: 0L)
            )
        }
        putRawJson(KEY_ANNOUNCEMENTS, arr.toString(), ANNOUNCEMENTS_TTL_MS)
    }

    fun loadFreshAnnouncements(): List<Announcement>? {
        getFresh<List<Announcement>>(KEY_ANNOUNCEMENTS)?.let { return it }
        val raw = getFreshRawJson(KEY_ANNOUNCEMENTS) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val ms = o.optLong("createdMs", 0L)
                    add(
                        Announcement(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            message = o.optString("message"),
                            priority = o.optString("priority", "INFO"),
                            active = o.optBoolean("active", true),
                            createdAt = if (ms > 0L) Timestamp(ms / 1000L, ((ms % 1000L) * 1_000_000L).toInt()) else null
                        )
                    )
                }
            }.also { put(KEY_ANNOUNCEMENTS, it, ANNOUNCEMENTS_TTL_MS) }
        }.getOrNull()
    }

    fun saveCustomLessons(items: List<CustomLesson>) {
        put(KEY_CUSTOM_LESSONS, items, CATALOG_TTL_MS)
        val arr = JSONArray()
        items.forEach { l ->
            arr.put(
                JSONObject()
                    .put("id", l.id)
                    .put("title", l.title)
                    .put("category", l.category)
                    .put("cefrLevel", l.cefrLevel)
                    .put("introduction", l.introduction)
                    .put("explanation", l.explanation)
                    .put("examples", JSONArray(l.examples))
                    .put("published", l.published)
            )
        }
        putRawJson(KEY_CUSTOM_LESSONS, arr.toString(), CATALOG_TTL_MS)
    }

    fun loadFreshCustomLessons(): List<CustomLesson>? {
        getFresh<List<CustomLesson>>(KEY_CUSTOM_LESSONS)?.let { return it }
        val raw = getFreshRawJson(KEY_CUSTOM_LESSONS) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val exArr = o.optJSONArray("examples") ?: JSONArray()
                    add(
                        CustomLesson(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            category = o.optString("category"),
                            cefrLevel = o.optString("cefrLevel", "B1"),
                            introduction = o.optString("introduction"),
                            explanation = o.optString("explanation"),
                            examples = List(exArr.length()) { exArr.optString(it) },
                            published = o.optBoolean("published", true)
                        )
                    )
                }
            }.also { put(KEY_CUSTOM_LESSONS, it, CATALOG_TTL_MS) }
        }.getOrNull()
    }

    fun saveCustomVocabulary(items: List<CustomVocabulary>) {
        put(KEY_CUSTOM_VOCAB, items, CATALOG_TTL_MS)
        val arr = JSONArray()
        items.forEach { v ->
            arr.put(
                JSONObject()
                    .put("id", v.id)
                    .put("word", v.word)
                    .put("bengaliMeaning", v.bengaliMeaning)
                    .put("englishDefinition", v.englishDefinition)
                    .put("exampleSentence", v.exampleSentence)
                    .put("category", v.category)
                    .put("cefrLevel", v.cefrLevel)
            )
        }
        putRawJson(KEY_CUSTOM_VOCAB, arr.toString(), CATALOG_TTL_MS)
    }

    fun loadFreshCustomVocabulary(): List<CustomVocabulary>? {
        getFresh<List<CustomVocabulary>>(KEY_CUSTOM_VOCAB)?.let { return it }
        val raw = getFreshRawJson(KEY_CUSTOM_VOCAB) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CustomVocabulary(
                            id = o.optString("id"),
                            word = o.optString("word"),
                            bengaliMeaning = o.optString("bengaliMeaning"),
                            englishDefinition = o.optString("englishDefinition"),
                            exampleSentence = o.optString("exampleSentence"),
                            category = o.optString("category", "General"),
                            cefrLevel = o.optString("cefrLevel", "B1")
                        )
                    )
                }
            }.also { put(KEY_CUSTOM_VOCAB, it, CATALOG_TTL_MS) }
        }.getOrNull()
    }

    fun saveCustomGrammar(items: List<CustomGrammar>) {
        put(KEY_CUSTOM_GRAMMAR, items, CATALOG_TTL_MS)
        val arr = JSONArray()
        items.forEach { g ->
            arr.put(
                JSONObject()
                    .put("id", g.id)
                    .put("title", g.title)
                    .put("explanation", g.explanation)
                    .put("bengaliExplanation", g.bengaliExplanation)
                    .put("examples", JSONArray(g.examples))
            )
        }
        putRawJson(KEY_CUSTOM_GRAMMAR, arr.toString(), CATALOG_TTL_MS)
    }

    fun loadFreshCustomGrammar(): List<CustomGrammar>? {
        getFresh<List<CustomGrammar>>(KEY_CUSTOM_GRAMMAR)?.let { return it }
        val raw = getFreshRawJson(KEY_CUSTOM_GRAMMAR) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val exArr = o.optJSONArray("examples") ?: JSONArray()
                    add(
                        CustomGrammar(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            explanation = o.optString("explanation"),
                            bengaliExplanation = o.optString("bengaliExplanation"),
                            examples = List(exArr.length()) { exArr.optString(it) }
                        )
                    )
                }
            }.also { put(KEY_CUSTOM_GRAMMAR, it, CATALOG_TTL_MS) }
        }.getOrNull()
    }

    fun saveAppConfig(config: AppConfig) {
        put(KEY_APP_CONFIG, config, APP_CONFIG_TTL_MS)
        val o = JSONObject()
            .put("maintenanceMode", config.maintenanceMode)
            .put("maintenanceMessage", config.maintenanceMessage)
            .put("tutorEnabled", config.tutorEnabled)
            .put("fluencyXRayEnabled", config.fluencyXRayEnabled)
            .put("lessonGeneratorEnabled", config.lessonGeneratorEnabled)
            .put("aiTeacherEnabled", config.aiTeacherEnabled)
            .put("aiVoiceEnabled", config.aiVoiceEnabled)
            .put("leaderboardEnabled", config.leaderboardEnabled)
            .put("courseEnabled", config.courseEnabled)
            .put("grammarEnabled", config.grammarEnabled)
            .put("vocabularyEnabled", config.vocabularyEnabled)
            .put("readingLabEnabled", config.readingLabEnabled)
            .put("assessmentsEnabled", config.assessmentsEnabled)
            .put("subscriptionsEnabled", config.subscriptionsEnabled)
            .put("defaultCoachStyle", config.defaultCoachStyle)
            .put("forceFastAiMode", config.forceFastAiMode)
            .put("globalBannerText", config.globalBannerText)
            .put("defaultReminderHour", config.defaultReminderHour)
        putRawJson(KEY_APP_CONFIG, o.toString(), APP_CONFIG_TTL_MS)
    }

    fun loadFreshAppConfig(): AppConfig? {
        getFresh<AppConfig>(KEY_APP_CONFIG)?.let { return it }
        val raw = getFreshRawJson(KEY_APP_CONFIG) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            AppConfig(
                maintenanceMode = o.optBoolean("maintenanceMode", false),
                maintenanceMessage = o.optString("maintenanceMessage"),
                tutorEnabled = o.optBoolean("tutorEnabled", true),
                fluencyXRayEnabled = o.optBoolean("fluencyXRayEnabled", true),
                lessonGeneratorEnabled = o.optBoolean("lessonGeneratorEnabled", true),
                aiTeacherEnabled = o.optBoolean("aiTeacherEnabled", true),
                aiVoiceEnabled = o.optBoolean("aiVoiceEnabled", true),
                leaderboardEnabled = o.optBoolean("leaderboardEnabled", true),
                courseEnabled = o.optBoolean("courseEnabled", true),
                grammarEnabled = o.optBoolean("grammarEnabled", true),
                vocabularyEnabled = o.optBoolean("vocabularyEnabled", true),
                readingLabEnabled = o.optBoolean("readingLabEnabled", true),
                assessmentsEnabled = o.optBoolean("assessmentsEnabled", true),
                subscriptionsEnabled = o.optBoolean("subscriptionsEnabled", true),
                defaultCoachStyle = o.optString("defaultCoachStyle", "FRIENDLY"),
                forceFastAiMode = o.optBoolean("forceFastAiMode", false),
                globalBannerText = o.optString("globalBannerText"),
                defaultReminderHour = o.optLong("defaultReminderHour", 20L)
            ).also { put(KEY_APP_CONFIG, it, APP_CONFIG_TTL_MS) }
        }.getOrNull()
    }

    fun saveSubscriptionPlans(items: List<SubscriptionPlan>) {
        // Never cache an empty catalog for 30 min so newly seeded plans appear immediately.
        if (items.isEmpty()) {
            invalidate(KEY_SUBSCRIPTION_PLANS)
            return
        }
        // Only public display metadata (price/name/benefits); never entitlements or payment details.
        put(KEY_SUBSCRIPTION_PLANS, items, CATALOG_TTL_MS)
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("planId", p.planId)
                    .put("name", p.name)
                    .put("tier", p.tier)
                    .put("priceInr", p.priceInr)
                    .put("durationDays", p.durationDays)
                    .put("badge", p.badge)
                    .put("description", p.description)
                    .put("benefits", JSONArray(p.effectiveFeatures))
                    .put("features", JSONArray(p.effectiveFeatures))
                    .put("fairUseDailyAiLimit", p.fairUseDailyAiLimit)
                    .put("sortOrder", p.sortOrder)
                    .put("isTrial", p.isTrialPlan)
                    .put("published", p.isPublished)
                    .put("active", p.isPublished)
            )
        }
        putRawJson(KEY_SUBSCRIPTION_PLANS, arr.toString(), CATALOG_TTL_MS)
    }

    fun loadFreshSubscriptionPlans(): List<SubscriptionPlan>? {
        getFresh<List<SubscriptionPlan>>(KEY_SUBSCRIPTION_PLANS)?.let { return it }
        val raw = getFreshRawJson(KEY_SUBSCRIPTION_PLANS) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val fArr = o.optJSONArray("features") ?: o.optJSONArray("benefits") ?: JSONArray()
                    val bArr = o.optJSONArray("benefits") ?: fArr
                    val published = if (o.has("published")) o.optBoolean("published", true) else o.optBoolean("active", true)
                    val tier = o.optString("tier", "PREMIUM_MONTHLY")
                    val isTrial = if (o.has("isTrial")) o.optBoolean("isTrial", false) else tier.equals("TRIAL_1DAY", ignoreCase = true)
                    add(
                        SubscriptionPlan(
                            id = o.optString("id"),
                            planId = o.optString("planId"),
                            name = o.optString("name"),
                            tier = tier,
                            priceInr = o.optDouble("priceInr", 0.0),
                            durationDays = o.optLong("durationDays", 30L),
                            badge = o.optString("badge"),
                            description = o.optString("description"),
                            benefits = List(bArr.length()) { bArr.optString(it) },
                            features = List(fArr.length()) { fArr.optString(it) },
                            fairUseDailyAiLimit = o.optLong("fairUseDailyAiLimit", 200L),
                            sortOrder = o.optLong("sortOrder", 0L),
                            isTrial = isTrial,
                            published = published,
                            active = published
                        )
                    )
                }
            }.sortedBy { it.sortOrder }.also { put(KEY_SUBSCRIPTION_PLANS, it, CATALOG_TTL_MS) }
        }.getOrNull()
    }

    companion object {
        const val KEY_ANNOUNCEMENTS = "cache_announcements"
        const val KEY_CUSTOM_LESSONS = "cache_custom_lessons"
        const val KEY_CUSTOM_VOCAB = "cache_custom_vocabulary"
        const val KEY_CUSTOM_GRAMMAR = "cache_custom_grammar"
        const val KEY_APP_CONFIG = "cache_app_config"
        const val KEY_SUBSCRIPTION_PLANS = "cache_subscription_plans"

        const val ANNOUNCEMENTS_TTL_MS = 15L * 60L * 1000L // 15 minutes
        const val APP_CONFIG_TTL_MS = 15L * 60L * 1000L    // 15 minutes
        const val CATALOG_TTL_MS = 30L * 60L * 1000L       // 30 minutes
        const val ROLE_CACHE_TTL_MS = 15L * 60L * 1000L    // 15 minutes
        const val SUBSCRIPTION_SYNC_COOLDOWN_MS = 5L * 60L * 1000L // 5 minutes

        @Volatile
        private var sharedInstance: FirestoreCacheManager? = null

        fun getInstance(context: Context): FirestoreCacheManager {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: run {
                    val prefs = context.applicationContext.getSharedPreferences(
                        "speakmate_firestore_catalog_cache",
                        Context.MODE_PRIVATE
                    )
                    FirestoreCacheManager(SharedPrefsCacheStore(prefs)).also {
                        sharedInstance = it
                    }
                }
            }
        }

        fun clearActiveSessionCaches() {
            sharedInstance?.clearAll()
        }

        val PAID_OR_TRIAL_TIERS = setOf(
            "TRIAL_1DAY",
            "PREMIUM_WEEKLY",
            "PREMIUM_MONTHLY",
            "PREMIUM_YEARLY"
        )

        fun isPaidOrTrialTier(tier: String?): Boolean {
            return tier != null && tier.uppercase() in PAID_OR_TRIAL_TIERS
        }

        /**
         * Authoritative client-side expiry & tier guard. Even if stale cached state claims
         * `activeFlag == true`, expired timestamps or non-paid/legacy FREE tiers evaluate to `false`.
         */
        fun isSubscriptionStillValid(
            activeFlag: Boolean,
            expiresAtMs: Long?,
            nowMs: Long = System.currentTimeMillis(),
            tier: String? = null
        ): Boolean {
            if (!activeFlag) return false
            if (tier != null && !isPaidOrTrialTier(tier)) return false
            return expiresAtMs != null && expiresAtMs > nowMs
        }

        /**
         * Diffs requested profile field updates against a known [UserProfile] so no-op
         * writes (where every value is already identical) are skipped completely.
         */
        fun filterChangedProfileFields(
            requested: Map<String, Any?>,
            current: UserProfile?
        ): Map<String, Any?> {
            val nonNull = requested.filterValues { it != null }
                .toMutableMap()
                .apply {
                    remove("userId")
                    remove("createdAt")
                }
            if (current == null) return nonNull
            return nonNull.filter { (key, nextVal) ->
                when (key) {
                    "username" -> nextVal != current.username
                    "nativeLanguage" -> nextVal != current.nativeLanguage
                    "learningGoals" -> nextVal != current.learningGoals
                    "dailyGoalMinutes" -> (nextVal as? Number)?.toLong() != current.dailyGoalMinutes
                    "cefrLevel" -> nextVal != current.cefrLevel
                    "photoUri" -> nextVal != current.photoUri
                    "placementCompleted" -> nextVal != current.placementCompleted
                    "leaderboardOptIn" -> nextVal != current.leaderboardOptIn
                    "preferredVoiceName" -> nextVal != current.preferredVoiceName
                    "speechSpeed" -> (nextVal as? Number)?.toDouble()?.let {
                        kotlin.math.abs(it - current.speechSpeed) > 0.001
                    } ?: true
                    "reminderEnabled" -> nextVal != current.reminderEnabled
                    "reminderHour" -> (nextVal as? Number)?.toLong() != current.reminderHour
                    "reminderMinute" -> (nextVal as? Number)?.toLong() != current.reminderMinute
                    "onboardingDone" -> nextVal != current.onboardingDone
                    else -> true
                }
            }
        }
    }
}
