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
 * Client for SpeakMate AI's Netlify FamGateway payment backend
 * and FamGateway's public-safe polling endpoint.
 *
 * SECURITY: Never contains any FamGateway API key, webhook secret, or
 * Firebase Admin credentials. Order creation, amount validation, HMAC
 * webhook verification, and Premium activation happen strictly server-side.
 */
object FamGatewayApiClient {
    const val DEFAULT_FUNCTIONS_BASE_URL = "https://speakmateai-english-yy0d.netlify.app"
    val FUNCTIONS_BASE_URL: String
        get() = resolveBackendBaseUrl(BuildConfig.PAYMENT_BACKEND_URL)
    private const val PUBLIC_POLL_URL = "https://famgateway.in/api/checkout-status.php"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    internal fun resolveBackendBaseUrl(configured: String?): String {
        val candidate = configured.orEmpty().trim().trimEnd('/')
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
        val message = when {
            isSuccessful && json == null ->
                "Payment server returned an invalid response. Please try again later."
            isSuccessful && !json!!.optBoolean("ok", false) && serverErr.isBlank() ->
                "Payment backend returned an unexpected response. Please try again later."
            httpCode == 400 -> serverErr.ifBlank { "Invalid payment request. Please try again." }
            httpCode == 401 -> "Please sign in again to continue."
            httpCode == 403 -> "Administrator permission is required for this action."
            httpCode == 404 -> "Payment service is temporarily unavailable. Please try again later."
            httpCode == 409 -> serverErr.ifBlank { "Payment conflict detected. Please contact support." }
            httpCode == 429 -> "Too many requests. Please wait a moment and try again."
            httpCode in 500..504 -> serverErr.ifBlank { "Payment gateway is temporarily unavailable. Please try again later." }
            serverErr.isNotBlank() -> serverErr
            else -> "Payment request failed (HTTP $httpCode)."
        }
        throw IllegalStateException(message)
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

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
        val status: String, // "PAID" | "PENDING" | "EXPIRED" | "FAILED"
        val orderId: String,
        val tier: String = "",
        val utr: String = "",
        val expiresAtMs: Long? = null,
        val message: String = ""
    )

    data class PublicPollResult(
        val status: String, // "pending" | "success" | "expired" | "failed"
        val utr: String = ""
    )

    private suspend fun authToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in with Google first.")
        val result = user.getIdToken(false).await()
        return result.token ?: throw IllegalStateException("Unable to fetch session token.")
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
        val json = postAuthedJson("createFamOrder", JSONObject().put("planId", planId))
        val o = json.getJSONObject("order")
        CreatedOrderResponse(
            orderId = o.getString("orderId"),
            planId = o.optString("planId", planId),
            planName = o.optString("planName", "Premium"),
            tier = o.optString("tier", "PREMIUM_MONTHLY"),
            amountInr = o.optDouble("amountInr", 0.0),
            payableAmountInr = o.optDouble("payableAmountInr", o.optDouble("amountInr", 0.0)),
            durationDays = o.optLong("durationDays", 30L),
            qrUrl = o.optString("qrUrl"),
            checkoutUrl = o.optString("checkoutUrl"),
            upiId = o.optString("upiId"),
            upiIntent = o.optString("upiIntent"),
            expiresAtIst = o.optString("expiresAtIst"),
            expiresAtMs = o.optLong("expiresAtMs", System.currentTimeMillis() + 600_000L)
        )
    }

    /**
     * Public-safe FamGateway polling endpoint (requires NO API key).
     * Never grants Premium directly — only triggers authoritative verifyOrder().
     */
    suspend fun pollPublicStatus(orderId: String): Result<PublicPollResult> = runCatching {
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

    suspend fun syncMySubscription(): Result<Boolean> = runCatching {
        val json = getAuthedJson("checkMySubscription")
        json.optBoolean("premiumActive", false)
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
        Unit
    }

    suspend fun adminTogglePlan(planId: String, active: Boolean): Result<Unit> = runCatching {
        postAuthedJson(
            "adminManagePlan",
            JSONObject()
                .put("action", "toggle")
                .put("planId", planId)
                .put("active", active)
        )
        Unit
    }

    suspend fun adminDeletePlan(planId: String): Result<Unit> = runCatching {
        postAuthedJson(
            "adminManagePlan",
            JSONObject()
                .put("action", "delete")
                .put("planId", planId)
        )
        Unit
    }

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
        Unit
    }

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
        Unit
    }
}
