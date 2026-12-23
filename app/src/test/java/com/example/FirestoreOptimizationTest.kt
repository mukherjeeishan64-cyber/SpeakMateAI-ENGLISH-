package com.example

import com.example.core.FirestoreUsageMonitor
import com.example.data.local.CacheKeyValueStore
import com.example.data.local.FirestoreCacheManager
import com.example.data.model.AccessRole
import com.example.data.model.Announcement
import com.example.data.model.AppConfig
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirestoreOptimizationTest {

    private class InMemoryStore : CacheKeyValueStore {
        private val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
        override fun clear() { map.clear() }
    }

    @After
    fun tearDown() {
        FirestoreUsageMonitor.setEnabledForTesting(null)
        FirestoreUsageMonitor.reset()
    }

    @Test
    fun ttlCacheReturnsFreshEntryThenExpiresAndInvalidates() {
        var now = 1_000_000L
        val store = InMemoryStore()
        val cache = FirestoreCacheManager(store = store, clockMs = { now })

        cache.put("sample", "hello", ttlMs = 60_000L)
        assertEquals("hello", cache.getFresh<String>("sample"))

        now += 59_999L
        assertEquals("hello", cache.getFresh<String>("sample"))

        now += 1L
        assertNull(cache.getFresh<String>("sample"))

        cache.put("sample", "refreshed", ttlMs = 60_000L)
        cache.invalidate("sample")
        assertNull(cache.getFresh<String>("sample"))
    }

    @Test
    fun persistentCatalogCacheSurvivesMemoryResetAndClearsOnLogout() {
        var now = 2_000_000L
        val store = InMemoryStore()
        val writer = FirestoreCacheManager(store = store, clockMs = { now })
        val config = AppConfig(maintenanceMode = false, defaultCoachStyle = "IELTS", forceFastAiMode = true)
        writer.saveAppConfig(config)

        val reader = FirestoreCacheManager(store = store, clockMs = { now })
        val loaded = reader.loadFreshAppConfig()
        assertNotNull(loaded)
        assertEquals(true, loaded?.forceFastAiMode)
        assertEquals("IELTS", loaded?.defaultCoachStyle)

        // Advance past 15-min TTL -> stale
        now += FirestoreCacheManager.APP_CONFIG_TTL_MS + 1L
        assertNull(reader.loadFreshAppConfig())

        // Re-save, then clearAll() simulates logout wipe
        writer.saveAppConfig(config)
        writer.setCachedAccessRole("u1", AccessRole.ADMIN)
        writer.setLastKnownProfile("u1", UserProfile(userId = "u1", username = "Ishan"))
        writer.clearAll()
        assertNull(writer.loadFreshAppConfig())
        assertNull(writer.getCachedAccessRole("u1"))
        assertNull(writer.getLastKnownProfile("u1"))
    }

    @Test
    fun announcementsAndPlansJsonCacheRoundTrip() {
        val now = 3_000_000L
        val store = InMemoryStore()
        val cache = FirestoreCacheManager(store = store, clockMs = { now })

        cache.saveAnnouncements(listOf(Announcement(id = "a1", title = "Welcome", message = "Hi", priority = "INFO", active = true)))
        cache.saveSubscriptionPlans(listOf(SubscriptionPlan(planId = "m1", name = "Monthly", tier = "PREMIUM_MONTHLY", priceInr = 99.0, durationDays = 30, sortOrder = 2)))

        val cold = FirestoreCacheManager(store = store, clockMs = { now })
        assertEquals(1, cold.loadFreshAnnouncements()?.size)
        assertEquals("Welcome", cold.loadFreshAnnouncements()?.first()?.title)
        assertEquals(1, cold.loadFreshSubscriptionPlans()?.size)
        assertEquals(99.0, cold.loadFreshSubscriptionPlans()?.first()?.priceInr ?: 0.0, 0.001)
    }

    @Test
    fun filterChangedProfileFieldsSkipsNoopUpdates() {
        val current = UserProfile(
            userId = "u1",
            username = "Aarav",
            nativeLanguage = "Bengali",
            dailyGoalMinutes = 15L,
            cefrLevel = "B1",
            speechSpeed = 1.0,
            reminderEnabled = false,
            reminderHour = 20L,
            reminderMinute = 0L
        )
        val unchanged = mapOf(
            "username" to "Aarav",
            "dailyGoalMinutes" to 15L,
            "cefrLevel" to "B1",
            "speechSpeed" to 1.0,
            "userId" to "ignored",
            "createdAt" to "ignored"
        )
        assertTrue(FirestoreCacheManager.filterChangedProfileFields(unchanged, current).isEmpty())

        val changed = mapOf("username" to "Aarav", "cefrLevel" to "B2")
        val filtered = FirestoreCacheManager.filterChangedProfileFields(changed, current)
        assertEquals(mapOf("cefrLevel" to "B2"), filtered)
    }

    @Test
    fun leaderboardAndTutorSessionDiffPreventDuplicateWrites() {
        val cache = FirestoreCacheManager()
        val snap = FirestoreCacheManager.LeaderboardSnapshot("Rina", "A2", 120L, 4L)
        assertTrue(cache.shouldWriteLeaderboard("u1", snap))
        cache.markLeaderboardWritten("u1", snap)
        assertFalse(cache.shouldWriteLeaderboard("u1", snap))
        assertTrue(cache.shouldWriteLeaderboard("u1", snap.copy(xp = 155L)))

        assertTrue(cache.shouldPersistTutorSession("s1", 101))
        cache.markTutorSessionPersisted("s1", 101)
        assertFalse(cache.shouldPersistTutorSession("s1", 101))
        assertTrue(cache.isKnownExistingTutorSession("s1"))
        assertTrue(cache.shouldPersistTutorSession("s1", 202))
    }

    @Test
    fun subscriptionSyncCooldownThrottlesRepeatedCalls() {
        var now = 5_000_000L
        val cache = FirestoreCacheManager(clockMs = { now })
        assertTrue(cache.shouldSyncSubscription("u1"))
        cache.markSubscriptionSynced("u1")
        assertFalse(cache.shouldSyncSubscription("u1"))
        assertTrue(cache.shouldSyncSubscription("u1", force = true))

        now += FirestoreCacheManager.SUBSCRIPTION_SYNC_COOLDOWN_MS + 10L
        assertTrue(cache.shouldSyncSubscription("u1"))
    }

    @Test
    fun expiredCachedSubscriptionNeverGrantsPremiumAccess() {
        val now = 1_800_000_000_000L
        assertTrue(FirestoreCacheManager.isSubscriptionStillValid(true, now + 60_000L, now))
        assertFalse(FirestoreCacheManager.isSubscriptionStillValid(true, now - 1_000L, now))
        assertFalse(FirestoreCacheManager.isSubscriptionStillValid(false, now + 60_000L, now))
        assertFalse(FirestoreCacheManager.isSubscriptionStillValid(true, now, now))
        assertFalse(FirestoreCacheManager.isSubscriptionStillValid(true, null, now))
    }

    @Test
    fun usageMonitorTracksCountsStripsIdsAndRespectsDebugToggle() {
        FirestoreUsageMonitor.setEnabledForTesting(true)
        FirestoreUsageMonitor.reset()

        FirestoreUsageMonitor.recordRead("dashboard", "users/secretUid123/lesson_progress", 4)
        FirestoreUsageMonitor.recordWrite("course", "users/secretUid123", 1)
        FirestoreUsageMonitor.recordCacheHit("course", "custom_lessons", 10)
        FirestoreUsageMonitor.recordSkippedNoopWrite("profile", "users/secretUid123")
        FirestoreUsageMonitor.recordDelete("admin", "announcements/ann1", 1)

        val report = FirestoreUsageMonitor.buildReport(sessionsPerUserPerDay = 3, activeUsersPerMonth = 1000)
        assertEquals(4L, report.totalReads)
        assertEquals(1L, report.totalWrites)
        assertEquals(1L, report.totalDeletes)
        assertEquals(10L, report.totalCacheHits)
        assertEquals(1L, report.totalSkippedNoopWrites)
        assertEquals(12L, report.estimatedDailyReadsPerUser)
        assertEquals(360_000L, report.estimatedMonthlyReadsFor1kUsers)

        val text = report.toReadableText()
        assertFalse("PII userId must never appear in report", text.contains("secretUid123"))
        assertTrue(text.contains("users/{id}/lesson_progress"))

        // Verify disabled mode records nothing (mirrors release build)
        FirestoreUsageMonitor.setEnabledForTesting(false)
        FirestoreUsageMonitor.recordRead("dashboard", "users/u1", 99)
        assertEquals(4L, FirestoreUsageMonitor.buildReport().totalReads)
    }
}
