package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppCheckDiagnostics
import com.example.core.AppCheckStatus
import com.example.core.configureAppCheck
import com.example.core.formatFirebaseAiError
import com.example.core.getOfficialDebugSecretForSetup
import com.example.core.isAppCheckTokenFailure
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppCheckHelperTest {

    @Test
    fun `configureAppCheck persists intent debug token synchronously and initializes AppCheck in debug`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleIntentToken = "11111111-2222-3333-4444-555555555555"
        val intent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", sampleIntentToken)

        configureAppCheck(context, intent)

        assertTrue(FirebaseApp.getApps(context).isNotEmpty())
        assertTrue(AppCheckDiagnostics.isProviderInstalled())
        assertEquals(sampleIntentToken, getOfficialDebugSecretForSetup(context))

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val storedSecret = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        ).getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
        assertEquals(sampleIntentToken, storedSecret)

        assertTrue(
            AppCheckDiagnostics.status.value is AppCheckStatus.Initializing ||
                AppCheckDiagnostics.status.value is AppCheckStatus.Verified ||
                AppCheckDiagnostics.status.value is AppCheckStatus.TokenError
        )
    }

    @Test
    fun `isAppCheckTokenFailure identifies HTTP 403 and App Check errors cleanly`() {
        val appCheckErr = IllegalStateException("HTTP 403: Firebase App Check token is invalid.")
        val dummyTokenErr = IllegalStateException("X-Firebase-AppCheck rejected eyJlcnJvciI6IlVOS05PV05fRVJST1IifQ==")
        val networkErr = IllegalStateException("503 Service Unavailable")

        assertTrue(isAppCheckTokenFailure(appCheckErr))
        assertTrue(isAppCheckTokenFailure(dummyTokenErr))
        assertFalse(isAppCheckTokenFailure(networkErr))

        val formatted = formatFirebaseAiError(appCheckErr, "Fallback")
        assertTrue(formatted.contains("verification", ignoreCase = true))
        assertFalse(formatted.contains("debug token", ignoreCase = true))
        assertFalse(formatted.contains("Secret", ignoreCase = true))
    }

    @Test
    fun `release recaptcha_site_key string resource is bundled and non-blank`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resId = context.resources.getIdentifier("recaptcha_site_key", "string", context.packageName)
        assertTrue("recaptcha_site_key must exist", resId != 0)
        assertTrue("recaptcha_site_key must not be blank", context.getString(resId).isNotBlank())
    }

    @Test
    fun `sanitizeTechnicalErrorText preserves safe backend messages and scrubs secrets`() {
        val fallback = "Generic fallback."
        assertEquals(
            "Your session has expired. Please sign in again.",
            com.example.core.sanitizeTechnicalErrorText("Your session has expired. Please sign in again.", fallback)
        )
        assertEquals(
            "An active One-Day Trial or Premium plan is required to use SpeakMate AI features.",
            com.example.core.sanitizeTechnicalErrorText(
                "An active One-Day Trial or Premium plan is required to use SpeakMate AI features.",
                fallback
            )
        )
        assertEquals(
            "Daily AI fair-use limit reached (200/200). Resets at 00:00 UTC.",
            com.example.core.sanitizeTechnicalErrorText(
                "Daily AI fair-use limit reached (200/200). Resets at 00:00 UTC.",
                fallback
            )
        )
        assertEquals(
            fallback,
            com.example.core.sanitizeTechnicalErrorText("Your session has expired Bearer eyJhbGciOiJIUzI1NiJ9", fallback)
        )
        assertEquals(
            fallback,
            com.example.core.sanitizeTechnicalErrorText("Error code: 550e8400-e29b-41d4-a716-446655440000", fallback)
        )
        assertEquals(
            fallback,
            com.example.core.sanitizeTechnicalErrorText("PERMISSION_DENIED: Missing or insufficient permissions.", fallback)
        )
    }
}
