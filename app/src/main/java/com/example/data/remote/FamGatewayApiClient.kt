package com.example.data.remote

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Client for SpeakMate AI's Cloudflare Workers backend
 * and FamGateway's public-safe polling endpoint.
 *
 * SECURITY: Never contains any Gemini key, FamGateway API key, webhook secret,
 * or Firebase Admin credentials. Order creation, amount validation, HMAC
 * webhook verification, AI proxying, and Premium activation happen strictly server-side.
 */
object FamGatewayApiClient {
    const val DEFAULT_FUNCTIONS_BASE_URL = "https://speakmateai-english.ishanmukherjee60.workers.dev"
    private const val PROD_BACKEND_HOST = "speakmateai-english.ishanmukherjee60.workers.dev"
    private val BLOCKED_STAGING_HOSTS = setOf(
        PROD_BACKEND_HOST,
        "speakmateai-english-yy0d.netlify.app"
    )
    val FUNCTIONS_BASE_URL: String
        get() = resolveBackendBaseUrl(BuildConfig.PAYMENT_BACKEND_URL, BuildConfig.APP_ENV)
    private const val PUBLIC_POLL_URL = "https://famgateway.in/api/checkout-status.php"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    internal fun isStagingBuild(appEnv: String? = BuildConfig.APP_ENV): Boolean {
        return appEnv.orEmpty().trim().equals("staging", ignoreCase = true)
    }

    internal fun isPaymentsEnabled(
        flag: String? = BuildConfig.PAYMENTS_ENABLED,
        appEnv: String? = BuildConfig.APP_ENV
    ): Boolean {
        val normalized = flag.orEmpty().trim().lowercase()
        if (normalized == "false" || normalized == "0" || normalized == "off") return false
        if (normalized == "true" || normalized == "1" || normalized == "on") return true
        return !isStagingBuild(appEnv)
    }

    internal fun resolveBackendBaseUrl(
        configured: String?,
        appEnv: String? = BuildConfig.APP_ENV
    ): String {
        val candidate = configured.orEmpty().trim().trimEnd('/')
        val staging = isStagingBuild(appEnv)
        if (staging) {
            if (candidate.isEmpty() || candidate.contains('<') || candidate.contains('>')) {
                throw IllegalStateException("Staging build requires an explicit staging PAYMENT_BACKEND_URL.")
            }
            val uri = try {
                URI(candidate)
            } catch (err: Exception) {
                throw IllegalStateException("Staging PAYMENT_BACKEND_URL is malformed.", err)
            }
            val host = uri.host.orEmpty().trim().lowercase()
            if (!uri.scheme.equals("https", ignoreCase = true) || host.isEmpty()) {
                throw IllegalStateException("Staging PAYMENT_BACKEND_URL must be a valid HTTPS URL.")
            }
            if (host in BLOCKED_STAGING_HOSTS) {
                throw IllegalStateException("Staging build cannot use the production backend host.")
            }
            return candidate
        }
        if (candidate.isEmpty()) return DEFAULT_FUNCTIONS_BASE_URL
        return try {
            val uri = URI(candidate)
            if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
                candidate
            } else {
                DEFAULT_FUNCTIONS_BASE_URL
            }
        } catch (_: Exception) {
            DEFAULT_FUNCTIONS_BASE_URL
        }
    }

    private fun requirePaymentsEnabled() {
        if (!isPaymentsEnabled()) {
            throw IllegalStateException("Payments are currently disabled in this build.")
        }
    }

    internal fun mapNetworkError(error: Throwable): IllegalStateException {
        if (error is IllegalStateException) return error
        val message = when (error) {
            is UnknownHostException, is ConnectException ->
                "Unable to reach the payment server. Please check your internet connection and try again."
            is SocketTimeoutException ->
                "Payment server timed out. If money was deducted, wait 10–20 seconds and tap Check Again."
            is SSLException ->
                "Secure connection to the payment server failed. Check your device date and time and retry."
            is IOException ->
                "Network error while contacting the payment server. Please try again."
            else ->
                error.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Unexpected payment error. Please try again."
        }
        return IllegalStateException(message, error)
    }

    object PaymentStatusUiMessages {
        const val PENDING = "Payment is awaiting confirmation."
        const val PROCESSING = "Payment confirmation is still pending."
        const val EXPIRED = "Payment session expired. You can try again."
        const val FAILED = "Payment was unsuccessful. Try again."
        const val PAID = "Payment successfully verified."

        fun forStatus(rawStatus: String?): String = when (rawStatus.orEmpty().trim().uppercase()) {
            "PAID", "SUCCESS", "COMPLETED" -> PAID
            "PROCESSING", "IN_PROGRESS", "VERIFYING", "AUTHORIZED", "INITIATED" -> PROCESSING
            "EXPIRED", "TIMEOUT", "TIMED_OUT" -> EXPIRED
            "FAILED", "CANCELLED", "DECLINED", "REJECTED", "ERROR" -> FAILED
            else -> PENDING
        }

        fun isProcessingStatus(rawStatus: String?): Boolean = when (rawStatus.orEmpty().trim().uppercase()) {
            "PROCESSING", "IN_PROGRESS", "VERIFYING", "AUTHORIZED", "INITIATED" -> true
            else -> false
        }
    }

    class PendingOrderConflictException(
        override val message: String,
        val status: String,
        val orderId: String = "",
        val existingOrder: CreatedOrderResponse? = null,
        val tier: String = "",
        val utr: String = "",
        val expiresAtMs: Long? = null
    ) : IllegalStateException(message)

    internal fun parseCreatedOrderResponse(
        o: JSONObject,
        defaultPlanId: String = ""
    ): CreatedOrderResponse {
        val baseAmount = o.optDouble("amountInr", 0.0)
        return CreatedOrderResponse(
            orderId = o.getString("orderId"),
            planId = o.optString("planId", defaultPlanId),
            planName = o.optString("planName", "Premium"),
            tier = o.optString("tier", "PREMIUM_MONTHLY"),
            amountInr = baseAmount,
            payableAmountInr = o.optDouble("payableAmountInr", baseAmount),
            durationDays = o.optLong("durationDays", 30L),
            qrUrl = o.optString("qrUrl"),
            checkoutUrl = o.optString("checkoutUrl"),
            upiId = o.optString("upiId"),
            upiIntent = o.optString("upiIntent"),
            expiresAtIst = o.optString("expiresAtIst"),
            expiresAtMs = o.optLong("expiresAtMs", System.currentTimeMillis() + 900_000L)
        )
    }

    internal fun parseValidatedResponse(httpCode: Int, isSuccessful: Boolean, raw: String): JSONObject {
        val json = try {
            if (raw.isBlank()) null else JSONObject(raw)
        } catch (_: Exception) {
            null
        }
        if (isSuccessful && json != null && json.optBoolean("ok", false)) {
            return json
        }
        val serverErr = json?.optString("error").orEmpty().trim()
        if (httpCode == 409 && json != null) {
            val conflictStatus = json.optString("status", "").trim().uppercase()
            if (conflictStatus in setOf("PENDING", "PROCESSING", "PAID", "EXPIRED", "FAILED")) {
                val orderObj = json.optJSONObject("order")
                val existingOrder = if (orderObj != null && orderObj.optString("orderId").isNotBlank()) {
                    runCatching { parseCreatedOrderResponse(orderObj) }.getOrNull()
                } else {
                    null
                }
                val expiresRaw = if (json.has("expiresAtMs") && !json.isNull("expiresAtMs")) {
                    json.optLong("expiresAtMs")
                } else {
                    existingOrder?.expiresAtMs
                }
                throw PendingOrderConflictException(
                    message = serverErr.ifBlank { PaymentStatusUiMessages.forStatus(conflictStatus) },
                    status = conflictStatus,
                    orderId = json.optString("orderId", existingOrder?.orderId.orEmpty()),
                    existingOrder = existingOrder,
                    tier = json.optString("tier", existingOrder?.tier.orEmpty()),
                    utr = json.optString("utr", ""),
                    expiresAtMs = expiresRaw
                )
            }
        }
        val message = when {
            isSuccessful && json == null ->
                "Payment server returned an invalid response. Please try again later."
            isSuccessful && !json!!.optBoolean("ok", false) && serverErr.isBlank() ->
                "Payment backend returned an unexpected response. Please try again later."
            httpCode == 400 -> serverErr.ifBlank { "Invalid payment request. Please try again." }
            httpCode == 401 -> "Please sign in again to continue."
            httpCode == 403 -> serverErr.ifBlank { "Access denied. Please check your subscription or account permissions." }
            httpCode == 404 -> "Payment service is temporarily unavailable. Please try again later."
            httpCode == 409 -> serverErr.ifBlank { "Payment conflict detected. Please contact support." }
            httpCode == 429 -> serverErr.ifBlank { "Too many requests. Please wait a moment and try again." }
            httpCode in 500..504 -> serverErr.ifBlank { "Payment gateway is temporarily unavailable. Please try again later." }
            serverErr.isNotBlank() -> serverErr
            else -> "Payment request failed (HTTP $httpCode)."
        }
        throw IllegalStateException(message)
    }

    internal class AiProxyException(
        val httpCode: Int,
        override val message: String
    ) : IllegalStateException(message)

    internal fun parseAiProxyResponse(httpCode: Int, isSuccessful: Boolean, raw: String): JSONObject {
        val json = try {
            if (raw.isBlank()) null else JSONObject(raw)
        } catch (_: Exception) {
            null
        }
        if (isSuccessful && json != null && json.optBoolean("ok", false)) {
            return json
        }
        val serverErr = json?.optString("error").orEmpty().trim()
        val message = when {
            isSuccessful && json == null ->
                "AI service returned an invalid response. Please try again."
            isSuccessful && !json!!.optBoolean("ok", false) && serverErr.isBlank() ->
                "AI service returned an unexpected response. Please try again."
            httpCode == 400 -> serverErr.ifBlank { "Invalid AI request. Please try again." }
            httpCode == 401 -> serverErr.ifBlank { "Please sign in again to use SpeakMate AI." }
            httpCode == 403 -> serverErr.ifBlank { "An active One-Day Trial or Premium plan is required to use SpeakMate AI features." }
            httpCode == 404 -> "The requested AI feature is not available right now. Please try again later."
            httpCode == 422 -> serverErr.ifBlank { "I couldn't respond to that message. Please rephrase and try again." }
            httpCode == 429 -> serverErr.ifBlank { "Daily AI fair-use limit reached. Your quota resets automatically at 00:00 UTC." }
            httpCode in 500..504 -> serverErr.ifBlank { "AI service is temporarily unavailable. Please try again." }
            serverErr.isNotBlank() -> serverErr
            else -> "AI request failed (HTTP $httpCode)."
        }
        throw AiProxyException(httpCode, message)
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val aiHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    internal fun aiReadTimeoutMillis(): Int = aiHttpClient.readTimeoutMillis

    data class CreatedOrderResponse(
        val orderId: String,
        val planId: String,
        val planName: String,
        val tier: String,
        val amountInr: Double,
        val payableAmountInr: Double = amountInr,
        val durationDays: Long,
        val qrUrl: String,
        val checkoutUrl: String,
        val upiId: String,
        val upiIntent: String,
        val expiresAtIst: String,
        val expiresAtMs: Long
    ) {
        val displayPayableInr: Double
            get() = if (payableAmountInr > 0.0) payableAmountInr else amountInr
    }

    data class VerifyOrderResponse(
        val status: String, // "PAID" | "PENDING" | "PROCESSING" | "EXPIRED" | "FAILED"
        val orderId: String,
        val tier: String = "",
        val utr: String = "",
        val expiresAtMs: Long? = null,
        val message: String = ""
    )

    data class PublicPollResult(
        val status: String, // "pending" | "processing" | "success" | "expired" | "failed"
        val utr: String = ""
    )

    data class SubscriptionSyncResult(
        val premiumActive: Boolean,
        val subscriptionTier: String,
        val planId: String,
        val expiresAtMs: Long?,
        val trialEligible: Boolean,
        val trialUsed: Boolean,
        val trialIneligibilityReason: String
    )

    private suspend fun authToken(forceRefresh: Boolean = false): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in with Google first.")
        val result = user.getIdToken(forceRefresh).await()
        return result.token ?: throw IllegalStateException("Unable to fetch session token.")
    }

    internal suspend fun <T> executeWithSingleAuthRetry(
        tokenProvider: suspend (forceRefresh: Boolean) -> String,
        block: suspend (token: String) -> T
    ): T {
        val firstToken = tokenProvider(false)
        return try {
            block(firstToken)
        } catch (err: AiProxyException) {
            if (err.httpCode != 401) throw err
            val refreshedToken = tokenProvider(true)
            block(refreshedToken)
        }
    }

    private suspend fun executeAuthedRequest(request: Request): JSONObject =
        withContext(Dispatchers.IO) {
            try {
                httpClient.newCall(request).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    parseValidatedResponse(res.code, res.isSuccessful, raw)
                }
            } catch (err: Exception) {
                throw mapNetworkError(err)
            }
        }

    private suspend fun postAuthedJson(endpoint: String, body: JSONObject): JSONObject {
        val token = authToken()
        val req = Request.Builder()
            .url("$FUNCTIONS_BASE_URL/$endpoint")
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeAuthedRequest(req)
    }

    private suspend fun getAuthedJson(endpoint: String): JSONObject {
        val token = authToken()
        val req = Request.Builder()
            .url("$FUNCTIONS_BASE_URL/$endpoint")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return executeAuthedRequest(req)
    }

    internal suspend fun postAuthedAiJson(endpoint: String, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            executeWithSingleAuthRetry(tokenProvider = { force -> authToken(force) }) { token ->
                val req = Request.Builder()
                    .url("$FUNCTIONS_BASE_URL/$endpoint")
                    .header("Authorization", "Bearer $token")
                    .header("Content-Type", "application/json")
                    .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                try {
                    aiHttpClient.newCall(req).execute().use { res ->
                        val raw = res.body?.string().orEmpty()
                        parseAiProxyResponse(res.code, res.isSuccessful, raw)
                    }
                } catch (err: AiProxyException) {
                    throw err
                } catch (err: UnknownHostException) {
                    throw IllegalStateException("Unable to reach the AI server. Please check your internet connection.", err)
                } catch (err: ConnectException) {
                    throw IllegalStateException("Unable to reach the AI server. Please check your internet connection.", err)
                } catch (err: SocketTimeoutException) {
                    throw IllegalStateException("AI request timed out. Please try again.", err)
                } catch (err: SSLException) {
                    throw IllegalStateException("Secure connection to the AI server failed. Check your device date and time.", err)
                } catch (err: IOException) {
                    throw IllegalStateException("Network error while contacting the AI server. Please try again.", err)
                }
            }
        }

    internal suspend fun getAuthedAiJson(endpoint: String): JSONObject =
        withContext(Dispatchers.IO) {
            executeWithSingleAuthRetry(tokenProvider = { force -> authToken(force) }) { token ->
                val req = Request.Builder()
                    .url("$FUNCTIONS_BASE_URL/$endpoint")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                try {
                    aiHttpClient.newCall(req).execute().use { res ->
                        val raw = res.body?.string().orEmpty()
                        parseAiProxyResponse(res.code, res.isSuccessful, raw)
                    }
                } catch (err: AiProxyException) {
                    throw err
                } catch (err: IOException) {
                    throw IllegalStateException("Unable to check AI usage right now. Please try again.", err)
                }
            }
        }

    suspend fun checkBackendHealth(): Result<Boolean> = runCatching {
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("$FUNCTIONS_BASE_URL/health")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    val json = parseValidatedResponse(res.code, res.isSuccessful, raw)
                    json.optBoolean("configured", false)
                }
            } catch (err: Exception) {
                throw mapNetworkError(err)
            }
        }
    }

    suspend fun createOrder(planId: String): Result<CreatedOrderResponse> = runCatching {
        requirePaymentsEnabled()
        val json = postAuthedJson("createFamOrder", JSONObject().put("planId", planId))
        val o = json.getJSONObject("order")
        parseCreatedOrderResponse(o, defaultPlanId = planId)
    }

    /**
     * Public-safe FamGateway polling endpoint (requires NO API key).
     * Never grants Premium directly — only triggers authoritative verifyOrder().
     */
    suspend fun pollPublicStatus(orderId: String): Result<PublicPollResult> = runCatching {
        requirePaymentsEnabled()
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("$PUBLIC_POLL_URL?order_id=${java.net.URLEncoder.encode(orderId, "UTF-8")}")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    val json = JSONObject(raw)
                    PublicPollResult(
                        status = json.optString("status", "pending").lowercase(),
                        utr = json.optString("utr", "")
                    )
                }
            } catch (err: Exception) {
                throw mapNetworkError(err)
            }
        }
    }

    /**
     * Authoritative server-side verification against FamGateway + Firestore transaction.
     */
    suspend fun verifyOrder(orderId: String): Result<VerifyOrderResponse> = runCatching {
        requirePaymentsEnabled()
        val json = postAuthedJson("verifyFamOrder", JSONObject().put("orderId", orderId))
        val expiresRaw = if (json.isNull("expiresAtMs")) null else json.optLong("expiresAtMs")
        VerifyOrderResponse(
            status = json.optString("status", "PENDING").uppercase(),
            orderId = json.optString("orderId", orderId),
            tier = json.optString("tier", ""),
            utr = json.optString("utr", ""),
            expiresAtMs = expiresRaw,
            message = json.optString("message", "")
        )
    }

    suspend fun syncMySubscription(): Result<SubscriptionSyncResult> = runCatching {
        val json = getAuthedJson("checkMySubscription")
        val expiresRaw = if (json.has("expiresAtMs") && !json.isNull("expiresAtMs")) {
            json.optLong("expiresAtMs")
        } else {
            null
        }
        SubscriptionSyncResult(
            premiumActive = json.optBoolean("premiumActive", false),
            subscriptionTier = json.optString("subscriptionTier", "NONE"),
            planId = json.optString("planId", ""),
            expiresAtMs = expiresRaw,
            trialEligible = json.optBoolean("trialEligible", false),
            trialUsed = json.optBoolean("trialUsed", false),
            trialIneligibilityReason = json.optString("trialIneligibilityReason", "")
        )
    }

    suspend fun adminSeedDefaultPlans(): Result<Int> = runCatching {
        val json = postAuthedJson("adminManagePlan", JSONObject().put("action", "seed"))
        json.optInt("seededCount", 0)
    }

    suspend fun adminUpsertPlan(
        planId: String,
        name: String,
        tier: String,
        priceInr: Double,
        durationDays: Long,
        badge: String,
        description: String,
        benefits: List<String>,
        fairUseDailyAiLimit: Long,
        sortOrder: Long,
        active: Boolean
    ): Result<Unit> = runCatching {
        val planObj = JSONObject()
            .put("planId", planId)
            .put("name", name)
            .put("tier", tier)
            .put("priceInr", priceInr)
            .put("durationDays", durationDays)
            .put("badge", badge)
            .put("description", description)
            .put("benefits", JSONArray(benefits))
            .put("fairUseDailyAiLimit", fairUseDailyAiLimit)
            .put("sortOrder", sortOrder)
            .put("active", active)
        postAuthedJson(
            "adminManagePlan",
            JSONObject().put("action", "upsert").put("plan", planObj)
        )
    }.map { }

    suspend fun adminTogglePlan(planId: String, active: Boolean): Result<Unit> = runCatching {
        postAuthedJson(
            "adminManagePlan",
            JSONObject()
                .put("action", "toggle")
                .put("planId", planId)
                .put("active", active)
        )
    }.map { }

    suspend fun adminDeletePlan(planId: String): Result<Unit> = runCatching {
        postAuthedJson(
            "adminManagePlan",
            JSONObject()
                .put("action", "delete")
                .put("planId", planId)
        )
    }.map { }

    suspend fun adminUpdateUserSubscription(
        targetUid: String,
        tier: String,
        durationDays: Int = 0
    ): Result<Unit> = runCatching {
        postAuthedJson(
            "adminUpdateUserSubscription",
            JSONObject()
                .put("targetUid", targetUid)
                .put("tier", tier)
                .put("durationDays", durationDays)
        )
    }.map { }

    suspend fun adminMarkRefund(
        transactionId: String,
        refundStatus: String,
        refundNote: String
    ): Result<Unit> = runCatching {
        postAuthedJson(
            "adminMarkRefund",
            JSONObject()
                .put("transactionId", transactionId)
                .put("refundStatus", refundStatus)
                .put("refundNote", refundNote)
        )
    }.map { }

    data class GamificationResult(
        val xp: Long,
        val streakDays: Long,
        val lessonsCompletedCount: Long,
        val speakingMinutes: Long,
        val placementCompleted: Boolean,
        val xpAwarded: Long,
        val duplicate: Boolean
    )

    suspend fun recordGamificationActivity(
        eventType: String,
        entityId: String
    ): Result<GamificationResult> = runCatching {
        val json = postAuthedJson(
            "gamification/record-activity",
            JSONObject()
                .put("eventType", eventType)
                .put("entityId", entityId)
        )
        GamificationResult(
            xp = json.optLong("xp", 0L),
            streakDays = json.optLong("streakDays", 1L),
            lessonsCompletedCount = json.optLong("lessonsCompletedCount", 0L),
            speakingMinutes = json.optLong("speakingMinutes", 0L),
            placementCompleted = json.optBoolean("placementCompleted", false),
            xpAwarded = json.optLong("xpAwarded", 0L),
            duplicate = json.optBoolean("duplicate", false)
        )
    }

    suspend fun syncLeaderboard(): Result<Unit> = runCatching {
        postAuthedJson("gamification/sync-leaderboard", JSONObject())
    }.map { }

    suspend fun deleteMyAccount(): Result<Unit> = runCatching {
        postAuthedJson("account/delete", JSONObject())
    }.map { }
}
