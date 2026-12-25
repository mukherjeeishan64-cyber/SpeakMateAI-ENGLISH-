package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private val UUID_PATTERN = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", RegexOption.IGNORE_CASE)

private val SAFE_USER_FACING_MESSAGES = listOf(
    "your session has expired. please sign in again.",
    "your session is no longer active. please sign in again.",
    "please sign in again",
    "unable to verify your sign-in",
    "an active one-day trial or premium plan",
    "daily ai fair-use limit reached",
    "your plan quota configuration",
    "ai response could not be parsed",
    "ai response was incomplete",
    "ai service returned an empty",
    "ai service returned an invalid",
    "ai service returned an unexpected",
    "too many ai requests",
    "ai service is currently busy",
    "ai service is temporarily unavailable",
    "ai service is not configured yet",
    "ai service could not process",
    "ai provider is experiencing",
    "ai provider authentication failed",
    "the configured ai model",
    "the requested ai feature is not available",
    "unable to reach the ai provider",
    "unable to reach the ai server",
    "ai request timed out",
    "i couldn't respond to that message",
    "unable to check ai usage right now"
)

fun sanitizeTechnicalErrorText(raw: String?, fallback: String): String {
    val text = raw?.trim().orEmpty()
    if (text.isBlank()) return fallback
    if (UUID_PATTERN.containsMatchIn(text)) return fallback
    val lower = text.lowercase()
    val hasSecretPattern =
        "bearer " in lower ||
            "eyj" in lower ||
            "api key" in lower ||
            "apikey" in lower ||
            "x-firebase" in lower ||
            "com.google." in lower ||
            "permission_denied" in lower ||
            "missing or insufficient" in lower ||
            "stacktrace" in lower ||
            "code:" in lower
    if (!hasSecretPattern && SAFE_USER_FACING_MESSAGES.any { lower.startsWith(it) }) {
        return text
    }
    val sensitive =
        hasSecretPattern ||
            "token" in lower ||
            "debug" in lower ||
            "secret" in lower ||
            "appcheck" in lower ||
            "app check" in lower ||
            "attestation" in lower ||
            "credential" in lower ||
            "authinfo" in lower ||
            "firebase" in lower ||
            "403" in lower ||
            "401" in lower ||
            "internal error" in lower
    return if (sensitive) fallback else text
}

sealed interface AppCheckStatus {
    data object Initializing : AppCheckStatus
    data class Verified(
        val providerName: String,
        val isDebugBuild: Boolean,
        val expiresInMinutes: Long
    ) : AppCheckStatus

    data class TokenError(
        val providerName: String,
        val isDebugBuild: Boolean,
        val reason: String
    ) : AppCheckStatus

    data class Misconfigured(val reason: String) : AppCheckStatus
}

object AppCheckDiagnostics {
    private val _status = MutableStateFlow<AppCheckStatus>(AppCheckStatus.Initializing)
    val status: StateFlow<AppCheckStatus> = _status.asStateFlow()

    @Volatile
    private var providerInstalled: Boolean = false

    fun isProviderInstalled(): Boolean = providerInstalled

    internal fun markProviderInstalled() {
        providerInstalled = true
    }

    internal fun updateStatus(newStatus: AppCheckStatus) {
        _status.value = newStatus
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    val appContext = context.applicationContext ?: context
    try {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }

        val appCheck = FirebaseAppCheck.getInstance()

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val hasNewIntentToken = !debugToken.isNullOrEmpty()

            if (hasNewIntentToken) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = appContext.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() is required before DebugAppCheckProviderFactory initializes.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.i(TAG, "App Check debug secret persisted from launch Intent.")
            } else if (!AppCheckDiagnostics.isProviderInstalled()) {
                Log.i(
                    TAG,
                    "No Intent debug token provided; DebugAppCheckProvider will generate or reuse the device debug secret."
                )
            }

            if (!AppCheckDiagnostics.isProviderInstalled() || hasNewIntentToken) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                appCheck.setTokenAutoRefreshEnabled(true)
                AppCheckDiagnostics.markProviderInstalled()
                Log.i(TAG, "DebugAppCheckProviderFactory installed with auto-refresh enabled.")
            }

            verifyAppCheckToken(appContext, forceRefresh = hasNewIntentToken)
        } else {
            val resId = appContext.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                appContext.packageName
            )
            if (resId == 0) {
                val msg = "Release App Check misconfigured: recaptcha_site_key string resource missing."
                Log.e(TAG, msg)
                AppCheckDiagnostics.updateStatus(AppCheckStatus.Misconfigured(msg))
                return
            }

            val siteKey = appContext.getString(resId).trim()
            if (siteKey.isEmpty()) {
                val msg = "Release App Check misconfigured: recaptcha_site_key string resource is blank."
                Log.e(TAG, msg)
                AppCheckDiagnostics.updateStatus(AppCheckStatus.Misconfigured(msg))
                return
            }

            if (!AppCheckDiagnostics.isProviderInstalled()) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                appCheck.setTokenAutoRefreshEnabled(true)
                AppCheckDiagnostics.markProviderInstalled()
                Log.i(TAG, "RecaptchaAppCheckProviderFactory installed with auto-refresh enabled.")
            }

            verifyAppCheckToken(appContext, forceRefresh = false)
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        AppCheckDiagnostics.updateStatus(
            AppCheckStatus.Misconfigured("Security verification initialization failed.")
        )
    }
}

fun verifyAppCheckToken(context: Context, forceRefresh: Boolean = false) {
    val providerLabel = if (BuildConfig.DEBUG) {
        "DebugAppCheckProvider"
    } else {
        "RecaptchaAppCheckProvider"
    }
    try {
        if (FirebaseApp.getApps(context.applicationContext ?: context).isEmpty()) {
            AppCheckDiagnostics.updateStatus(
                AppCheckStatus.Misconfigured("FirebaseApp is not initialized.")
            )
            return
        }
        AppCheckDiagnostics.updateStatus(AppCheckStatus.Initializing)
        FirebaseAppCheck.getInstance()
            .getAppCheckToken(forceRefresh)
            .addOnSuccessListener { token ->
                val remainingMs = max(0L, token.expireTimeMillis - System.currentTimeMillis())
                val expiresMin = remainingMs / 60_000L
                Log.i(
                    TAG,
                    "App Check token generated successfully via $providerLabel (valid for ~${expiresMin}m)."
                )
                AppCheckDiagnostics.updateStatus(
                    AppCheckStatus.Verified(
                        providerName = providerLabel,
                        isDebugBuild = BuildConfig.DEBUG,
                        expiresInMinutes = expiresMin
                    )
                )
            }
            .addOnFailureListener { error ->
                Log.e(TAG, "App Check token generation failed ($providerLabel): ${error.localizedMessage}")
                val safeReason = sanitizeTechnicalErrorText(
                    error.localizedMessage,
                    "Verification check could not be completed."
                )
                AppCheckDiagnostics.updateStatus(
                    AppCheckStatus.TokenError(
                        providerName = providerLabel,
                        isDebugBuild = BuildConfig.DEBUG,
                        reason = safeReason
                    )
                )
            }
    } catch (e: Exception) {
        Log.e(TAG, "App Check verification error ($providerLabel): ${e.localizedMessage}")
        val safeReason = sanitizeTechnicalErrorText(
            e.localizedMessage,
            "Unable to complete verification check."
        )
        AppCheckDiagnostics.updateStatus(
            AppCheckStatus.TokenError(
                providerName = providerLabel,
                isDebugBuild = BuildConfig.DEBUG,
                reason = safeReason
            )
        )
    }
}

/**
 * Reads the official Firebase SDK debug secret created by DebugAppCheckProvider in SharedPreferences.
 * Strictly gated to BuildConfig.DEBUG so production builds never access debug storage.
 */
fun getOfficialDebugSecretForSetup(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) return null
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = appContext.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

fun isAppCheckTokenFailure(error: Throwable): Boolean {
    val chain = generateSequence(error) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" | ")
        .lowercase()
    return "app check" in chain ||
        "appcheck" in chain ||
        "eyjlcnjvci" in chain ||
        "debug_secret" in chain ||
        "debug token" in chain ||
        "attestation" in chain ||
        ("403" in chain && ("token" in chain || "permission" in chain || "firebase" in chain))
}

fun formatFirebaseAiError(error: Throwable, fallbackMessage: String): String {
    if (isAppCheckTokenFailure(error)) {
        return "AI service verification could not be completed right now. Please check your internet connection and try again."
    }
    return sanitizeTechnicalErrorText(error.localizedMessage, fallbackMessage)
}
