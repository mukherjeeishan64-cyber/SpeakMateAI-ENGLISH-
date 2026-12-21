package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.sanitizeTechnicalErrorText
import com.example.data.local.LocalPrefsDataStore
import com.example.data.model.AccessRole
import com.example.data.model.AdminAccount
import com.example.data.model.AppConfig
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminAndNotificationTest {

    @Test
    fun `appConfig defaults keep all modules active and maintenance off`() {
        val cfg = AppConfig()
        assertFalse(cfg.maintenanceMode)
        assertTrue(cfg.tutorEnabled)
        assertTrue(cfg.fluencyXRayEnabled)
        assertTrue(cfg.lessonGeneratorEnabled)
        assertTrue(cfg.aiTeacherEnabled)
        assertTrue(cfg.aiVoiceEnabled)
        assertTrue(cfg.leaderboardEnabled)
        assertTrue(cfg.courseEnabled)
        assertTrue(cfg.grammarEnabled)
        assertTrue(cfg.vocabularyEnabled)
        assertTrue(cfg.readingLabEnabled)
        assertTrue(cfg.assessmentsEnabled)
        assertTrue(cfg.subscriptionsEnabled)
        assertEquals("FRIENDLY", cfg.defaultCoachStyle)
        assertFalse(cfg.forceFastAiMode)
        assertEquals(20L, cfg.defaultReminderHour)
    }

    @Test
    fun `userProfile, adminAccount, and accessRole hierarchy initialize safely`() {
        val user = UserProfile()
        assertFalse(user.accountSuspended)
        assertEquals("", user.suspensionReason)
        assertEquals("USER", user.role)

        val staff = AdminAccount(
            id = "uid_123",
            userId = "uid_123",
            label = "Moderator"
        )
        assertEquals("uid_123", staff.userId)
        assertEquals("Moderator", staff.label)
        assertEquals("STAFF", staff.role)

        assertFalse(AccessRole.USER.canAccessPanel)
        assertFalse(AccessRole.USER.isPrimaryAdmin)

        assertTrue(AccessRole.STAFF.canAccessPanel)
        assertFalse(AccessRole.STAFF.isPrimaryAdmin)

        assertTrue(AccessRole.ADMIN.canAccessPanel)
        assertTrue(AccessRole.ADMIN.isPrimaryAdmin)
    }

    @Test
    fun `sanitizeTechnicalErrorText redacts debug tokens, UUIDs, HTTP 403, and permission details`() {
        val fallback = "Action could not be completed."

        assertEquals(
            fallback,
            sanitizeTechnicalErrorText("App Check debug token: 123e4567-e89b-12d3-a456-426614174000", fallback)
        )
        assertEquals(
            fallback,
            sanitizeTechnicalErrorText("123e4567-e89b-12d3-a456-426614174000", fallback)
        )
        assertEquals(
            fallback,
            sanitizeTechnicalErrorText("PERMISSION_DENIED: Missing or insufficient permissions.", fallback)
        )
        assertEquals(
            fallback,
            sanitizeTechnicalErrorText("HTTP 403 attestation failure eyJlcnJvciI6dHJ1ZX0=", fallback)
        )
        assertEquals(
            "Learner profile saved.",
            sanitizeTechnicalErrorText("Learner profile saved.", fallback)
        )
    }

    @Test
    fun `localPrefsDataStore persists launch notification permission and schedule`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalPrefsDataStore(context)

        store.saveNotificationReminderChoice(
            completed = true,
            enabled = true,
            hour = 19,
            minute = 30
        )

        val loaded = store.prefsFlow.first()
        assertTrue(loaded.notificationPromptCompleted)
        assertTrue(loaded.localReminderEnabled)
        assertEquals(19, loaded.localReminderHour)
        assertEquals(30, loaded.localReminderMinute)
    }
}
