package com.example.update

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.data.remote.FamGatewayApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Fetches and caches the remote update manifest over HTTPS with throttling
 * and graceful offline handling.
 */
class AppUpdateRepository(
    private val prefs: SharedPreferences,
    private val configUrlProvider: () -> String = { resolveDefaultConfigUrl() },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val throttleWindowMs: Long = DEFAULT_THROTTLE_WINDOW_MS,
    private val fetchJson: suspend (url: String) -> String = ::defaultFetchJson
) {
    fun shouldThrottleCheck(force: Boolean): Boolean {
        if (force) return false
        val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        if (lastCheck <= 0L) return false
        val elapsed = clockMs() - lastCheck
        return elapsed in 0L until throttleWindowMs
    }

    fun isVersionDismissed(versionCode: Int): Boolean {
        return prefs.getInt(KEY_DISMISSED_VERSION_CODE, -1) == versionCode
    }

    fun markVersionDismissed(versionCode: Int) {
        prefs.edit().putInt(KEY_DISMISSED_VERSION_CODE, versionCode).apply()
    }

    fun clearDismissedVersion() {
        prefs.edit().remove(KEY_DISMISSED_VERSION_CODE).apply()
    }

    suspend fun checkForUpdate(
        installedVersionCode: Int,
        installedVersionName: String,
        installedPackageName: String,
        force: Boolean = false
    ): UpdateCheckResult {
        if (shouldThrottleCheck(force)) {
            return UpdateCheckResult.NoUpdate("throttled")
        }

        val configUrl = try {
            configUrlProvider().trim()
        } catch (err: Exception) {
            return UpdateCheckResult.Error(err.message ?: "Invalid update endpoint URL.")
        }

        if (!AppUpdateSecurity.isTrustedConfigUrl(configUrl)) {
            return UpdateCheckResult.Error("Update check URL is not a trusted HTTPS endpoint.")
        }

        val rawJson = try {
            fetchJson(configUrl)
        } catch (err: UnknownHostException) {
            return UpdateCheckResult.Error("No internet connection.", isOffline = true)
        } catch (err: ConnectException) {
            return UpdateCheckResult.Error("Unable to reach update server.", isOffline = true)
        } catch (err: SocketTimeoutException) {
            return UpdateCheckResult.Error("Update server timed out.", isOffline = true)
        } catch (err: SSLException) {
            return UpdateCheckResult.Error("Secure connection failed.", isOffline = false)
        } catch (err: IOException) {
            return UpdateCheckResult.Error("Network error while checking for updates.", isOffline = true)
        } catch (_: Exception) {
            return UpdateCheckResult.Error("Unable to check for updates right now.", isOffline = false)
        }

        prefs.edit().putLong(KEY_LAST_CHECK_MS, clockMs()).apply()

        val config = AppUpdateSecurity.parseAndValidateConfig(rawJson)
            ?: return UpdateCheckResult.Error("Received invalid update configuration.")

        val evaluation = AppUpdateSecurity.evaluateUpdate(
            installedVersionCode = installedVersionCode,
            installedVersionName = installedVersionName,
            installedPackageName = installedPackageName,
            config = config
        )

        if (evaluation is UpdateCheckResult.UpdateAvailable && !evaluation.isMandatory && !force) {
            if (isVersionDismissed(evaluation.config.versionCode)) {
                return UpdateCheckResult.NoUpdate("dismissed_by_user")
            }
        }

        // If user is now on or past the dismissed version, clear stale dismissal.
        val dismissedCode = prefs.getInt(KEY_DISMISSED_VERSION_CODE, -1)
        if (dismissedCode in 1..installedVersionCode) {
            clearDismissedVersion()
        }

        return evaluation
    }

    companion object {
        const val PREFS_NAME = "speakmate_app_update_prefs"
        const val DEFAULT_THROTTLE_WINDOW_MS = 30L * 60L * 1000L // 30 minutes
        private const val KEY_LAST_CHECK_MS = "last_check_ms"
        private const val KEY_DISMISSED_VERSION_CODE = "dismissed_version_code"

        private val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(8, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        fun resolveDefaultConfigUrl(): String {
            val base = FamGatewayApiClient.resolveBackendBaseUrl(
                configured = BuildConfig.PAYMENT_BACKEND_URL,
                appEnv = BuildConfig.APP_ENV
            ).trimEnd('/')
            return "$base/app-update.json"
        }

        fun create(context: Context): AppUpdateRepository {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return AppUpdateRepository(prefs = prefs)
        }

        private suspend fun defaultFetchJson(url: String): String = withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty response body")
                val text = body.string()
                if (text.length > 64 * 1024) {
                    throw IOException("Update config exceeds maximum allowed size")
                }
                text
            }
        }
    }
}
