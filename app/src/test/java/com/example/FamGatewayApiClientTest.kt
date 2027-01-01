package com.example

import com.example.data.remote.FamGatewayApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FamGatewayApiClientTest {

    @Test
    fun configuredBackendUrlPointsToDeployedCloudflareWorker() {
        assertEquals(
            "https://speakmateai-english.ishanmukherjee60.workers.dev",
            FamGatewayApiClient.DEFAULT_FUNCTIONS_BASE_URL
        )
        assertEquals(
            "https://speakmateai-english.ishanmukherjee60.workers.dev",
            FamGatewayApiClient.FUNCTIONS_BASE_URL
        )
        assertEquals(true, FamGatewayApiClient.isPaymentsEnabled())
    }

    @Test
    fun resolveBackendBaseUrlEnforcesHttpsAndTrimsTrailingSlash() {
        assertEquals(
            "https://speakmateai-english.ishanmukherjee60.workers.dev",
            FamGatewayApiClient.resolveBackendBaseUrl("https://speakmateai-english.ishanmukherjee60.workers.dev/")
        )
        assertEquals(
            FamGatewayApiClient.DEFAULT_FUNCTIONS_BASE_URL,
            FamGatewayApiClient.resolveBackendBaseUrl("http://insecure.example.com")
        )
        assertEquals(
            FamGatewayApiClient.DEFAULT_FUNCTIONS_BASE_URL,
            FamGatewayApiClient.resolveBackendBaseUrl("   ")
        )
        assertEquals(
            FamGatewayApiClient.DEFAULT_FUNCTIONS_BASE_URL,
            FamGatewayApiClient.resolveBackendBaseUrl("https://")
        )
    }

    @Test
    fun stagingBuildFailsClosedOnMissingInvalidHttpPlaceholderOrProdBackend() {
        val rejected = listOf(
            "",
            "   ",
            "https://",
            "http://staging.example.com",
            "https://<your-staging-worker>.workers.dev",
            "https://speakmateai-english.ishanmukherjee60.workers.dev",
            "https://SPEAKMATEAI-ENGLISH.ISHANMUKHERJEE60.WORKERS.DEV/extra",
            "https://speakmateai-english-yy0d.netlify.app",
            "https://SPEAKMATEAI-ENGLISH-YY0D.NETLIFY.APP/extra"
        )
        for (url in rejected) {
            try {
                FamGatewayApiClient.resolveBackendBaseUrl(url, appEnv = "staging")
                fail("Expected staging build to reject backend URL: '$url'")
            } catch (_: IllegalStateException) {
                // Expected fail-closed behavior
            }
        }
        assertEquals(
            "https://speakmate-staging.example.workers.dev",
            FamGatewayApiClient.resolveBackendBaseUrl(
                "https://speakmate-staging.example.workers.dev/",
                appEnv = "staging"
            )
        )
        assertEquals(false, FamGatewayApiClient.isPaymentsEnabled(flag = "", appEnv = "staging"))
        assertEquals(false, FamGatewayApiClient.isPaymentsEnabled(flag = "false", appEnv = "production"))
        assertEquals(true, FamGatewayApiClient.isPaymentsEnabled(flag = "true", appEnv = "production"))
    }

    @Test
    fun stagingFirebaseIsolationRejectsProductionProjectAndDatabase() {
        try {
            com.example.data.remote.SpeakMateRepository.assertStagingFirebaseIsolation(
                appEnv = "staging",
                projectId = "gen-lang-client-0077075850",
                databaseId = "(default)"
            )
            fail("Expected staging build to reject production Firebase project")
        } catch (_: IllegalStateException) {
            // Expected
        }
        try {
            com.example.data.remote.SpeakMateRepository.assertStagingFirebaseIsolation(
                appEnv = "staging",
                projectId = "speakmate-staging-demo",
                databaseId = "ai-studio-android-speakmat-f373d787-6ab1-4bfe-bab9-29a3d6e0005a"
            )
            fail("Expected staging build to reject production Firestore database")
        } catch (_: IllegalStateException) {
            // Expected
        }
        // Valid isolated staging pair succeeds without throwing
        com.example.data.remote.SpeakMateRepository.assertStagingFirebaseIsolation(
            appEnv = "staging",
            projectId = "speakmate-staging-demo",
            databaseId = "(default)"
        )
    }

    @Test
    fun parseValidatedResponseAcceptsAuthoritativeOkJson() {
        val json = FamGatewayApiClient.parseValidatedResponse(
            httpCode = 200,
            isSuccessful = true,
            raw = """{"ok":true,"status":"PAID","orderId":"fg_123"}"""
        )
        assertTrue(json.optBoolean("ok"))
        assertEquals("PAID", json.optString("status"))
    }

    @Test
    fun parseValidatedResponseRejectsStubAndInvalidResponses() {
        val cases = listOf(
            Triple(200, true, """{"success":true}""") to "unexpected response",
            Triple(200, true, "<html>404</html>") to "invalid response",
            Triple(401, false, """{"ok":false,"error":"Invalid token"}""") to "sign in",
            Triple(403, false, """{"ok":false,"error":"Forbidden"}""") to "Forbidden",
            Triple(403, false, "") to "Access denied",
            Triple(404, false, "Not found") to "temporarily unavailable",
            Triple(409, false, """{"ok":false,"error":"Duplicate transaction detected."}""") to "Duplicate transaction",
            Triple(503, false, "") to "temporarily unavailable"
        )
        for ((input, expectedFragment) in cases) {
            try {
                FamGatewayApiClient.parseValidatedResponse(input.first, input.second, input.third)
                fail("Expected exception for HTTP ${input.first} body=${input.third}")
            } catch (e: IllegalStateException) {
                assertTrue(
                    "Expected '${e.message}' to contain '$expectedFragment'",
                    e.message.orEmpty().contains(expectedFragment, ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun mapNetworkErrorReturnsClearUserFriendlyMessages() {
        assertTrue(
            FamGatewayApiClient.mapNetworkError(UnknownHostException("host"))
                .message.orEmpty().contains("internet connection", ignoreCase = true)
        )
        assertTrue(
            FamGatewayApiClient.mapNetworkError(ConnectException("refused"))
                .message.orEmpty().contains("internet connection", ignoreCase = true)
        )
        assertTrue(
            FamGatewayApiClient.mapNetworkError(SocketTimeoutException("timeout"))
                .message.orEmpty().contains("timed out", ignoreCase = true)
        )
        assertTrue(
            FamGatewayApiClient.mapNetworkError(SSLException("tls"))
                .message.orEmpty().contains("Secure connection", ignoreCase = true)
        )
        assertTrue(
            FamGatewayApiClient.mapNetworkError(IOException("reset"))
                .message.orEmpty().contains("Network error", ignoreCase = true)
        )
    }

    @Test
    fun displayPayableInrUsesAssignedPayableAmountWhenPresent() {
        val baseOrder = FamGatewayApiClient.CreatedOrderResponse(
            orderId = "fg_1",
            planId = "monthly",
            planName = "Monthly",
            tier = "PREMIUM_MONTHLY",
            amountInr = 99.0,
            durationDays = 30L,
            qrUrl = "",
            checkoutUrl = "",
            upiId = "",
            upiIntent = "",
            expiresAtIst = "",
            expiresAtMs = 0L
        )
        assertEquals(99.0, baseOrder.displayPayableInr, 0.0001)

        val incrementedOrder = baseOrder.copy(payableAmountInr = 99.03)
        assertEquals(99.0, incrementedOrder.amountInr, 0.0001)
        assertEquals(99.03, incrementedOrder.displayPayableInr, 0.0001)
    }

    @Test
    fun backendHttp403And429MessagesPassThroughAccurately() {
        val trialErr = try {
            FamGatewayApiClient.parseValidatedResponse(
                403,
                false,
                """{"ok":false,"error":"Trial already used for this account."}"""
            )
            ""
        } catch (e: IllegalStateException) {
            e.message.orEmpty()
        }
        assertEquals("Trial already used for this account.", trialErr)

        val aiSubErr = try {
            FamGatewayApiClient.parseAiProxyResponse(
                403,
                false,
                """{"ok":false,"error":"Your subscription has expired."}"""
            )
            ""
        } catch (e: FamGatewayApiClient.AiProxyException) {
            assertEquals(403, e.httpCode)
            e.message
        }
        assertEquals("Your subscription has expired.", aiSubErr)

        val aiQuotaErr = try {
            FamGatewayApiClient.parseAiProxyResponse(
                429,
                false,
                """{"ok":false,"error":"Daily AI fair-use limit reached (200/200)."}"""
            )
            ""
        } catch (e: FamGatewayApiClient.AiProxyException) {
            assertEquals(429, e.httpCode)
            e.message
        }
        assertEquals("Daily AI fair-use limit reached (200/200).", aiQuotaErr)
    }

    @Test
    fun aiReadTimeoutExceedsServerDeepFallbackWindow() {
        assertTrue(
            "AI read timeout (${FamGatewayApiClient.aiReadTimeoutMillis()}ms) must be >= 50000ms",
            FamGatewayApiClient.aiReadTimeoutMillis() >= 50_000
        )
    }

    @Test
    fun executeWithSingleAuthRetryRefreshesOnceOn401AndNeverLoops() {
        val refreshFlags = mutableListOf<Boolean>()
        var attempts = 0
        val result = kotlinx.coroutines.runBlocking {
            FamGatewayApiClient.executeWithSingleAuthRetry(
                tokenProvider = { force ->
                    refreshFlags.add(force)
                    if (force) "fresh_tok" else "stale_tok"
                },
                block = { token ->
                    attempts++
                    if (token == "stale_tok") {
                        throw FamGatewayApiClient.AiProxyException(401, "Your session has expired. Please sign in again.")
                    }
                    "ok_with_fresh"
                }
            )
        }
        assertEquals("ok_with_fresh", result)
        assertEquals(2, attempts)
        assertEquals(listOf(false, true), refreshFlags)

        // Repeated 401 must NOT loop infinitely
        var repeatAttempts = 0
        try {
            kotlinx.coroutines.runBlocking {
                FamGatewayApiClient.executeWithSingleAuthRetry(
                    tokenProvider = { "still_bad" },
                    block = {
                        repeatAttempts++
                        throw FamGatewayApiClient.AiProxyException(401, "Your session is no longer active. Please sign in again.")
                    }
                )
            }
            fail("Expected 401 AiProxyException on repeated failure")
        } catch (e: FamGatewayApiClient.AiProxyException) {
            assertEquals(401, e.httpCode)
        }
        assertEquals(2, repeatAttempts)

        // Non-401 (e.g. 403) must NOT trigger token refresh
        var forbiddenAttempts = 0
        val forbiddenFlags = mutableListOf<Boolean>()
        try {
            kotlinx.coroutines.runBlocking {
                FamGatewayApiClient.executeWithSingleAuthRetry(
                    tokenProvider = { force ->
                        forbiddenFlags.add(force)
                        "tok"
                    },
                    block = {
                        forbiddenAttempts++
                        throw FamGatewayApiClient.AiProxyException(403, "An active One-Day Trial or Premium plan is required.")
                    }
                )
            }
            fail("Expected 403 AiProxyException")
        } catch (e: FamGatewayApiClient.AiProxyException) {
            assertEquals(403, e.httpCode)
        }
        assertEquals(1, forbiddenAttempts)
        assertEquals(listOf(false), forbiddenFlags)
    }

    @Test
    fun parseAiProxyResponseSupportsAllNineEndpointPayloads() {
        val payloads = mapOf(
            "ai/usage" to """{"ok":true,"usage":{"dateUtc":"2026-12-22","used":3,"limit":200,"remaining":197}}""",
            "ai/tutor" to """{"ok":true,"data":{"conversationalReply":"Hi!","hasMistake":false},"usage":{"used":1,"limit":200}}""",
            "ai/voice-call" to """{"ok":true,"data":{"reply":"Hey!","emotion":"WARM"},"usage":{"used":2,"limit":200}}""",
            "ai/animated-tutor" to """{"ok":true,"data":{"reply":"Nice!","suggestedReplies":["A","B"]},"usage":{"used":3,"limit":200}}""",
            "ai/fluency-xray" to """{"ok":true,"data":{"overallScore":82,"fluencyScore":80},"usage":{"used":4,"limit":200}}""",
            "ai/lesson-generator" to """{"ok":true,"data":{"title":"Office","speakingTask":"Intro"},"usage":{"used":5,"limit":200}}""",
            "ai/teacher" to """{"ok":true,"data":{"answer":"Great question!"},"usage":{"used":6,"limit":200}}""",
            "ai/translate" to """{"ok":true,"data":{"translation":"হ্যালো"},"usage":{"used":7,"limit":200}}""",
            "ai/tts" to """{"ok":true,"data":{"audioBase64":"AAAA","mimeType":"audio/L16"},"usage":{"used":8,"limit":200}}"""
        )
        assertEquals(9, payloads.size)
        for ((endpoint, raw) in payloads) {
            val parsed = FamGatewayApiClient.parseAiProxyResponse(200, true, raw)
            assertTrue("Expected ok=true for $endpoint", parsed.optBoolean("ok"))
        }
    }

    @Test
    fun paymentStatusUiMessagesMatchRequiredStrings() {
        assertEquals(
            "Payment is awaiting confirmation.",
            FamGatewayApiClient.PaymentStatusUiMessages.forStatus("PENDING")
        )
        assertEquals(
            "Payment confirmation is still pending.",
            FamGatewayApiClient.PaymentStatusUiMessages.forStatus("PROCESSING")
        )
        assertEquals(
            "Payment session expired. You can try again.",
            FamGatewayApiClient.PaymentStatusUiMessages.forStatus("EXPIRED")
        )
        assertEquals(
            "Payment was unsuccessful. Try again.",
            FamGatewayApiClient.PaymentStatusUiMessages.forStatus("FAILED")
        )
        assertEquals(
            "Payment successfully verified.",
            FamGatewayApiClient.PaymentStatusUiMessages.forStatus("PAID")
        )
        assertTrue(FamGatewayApiClient.PaymentStatusUiMessages.isProcessingStatus("processing"))
        assertTrue(FamGatewayApiClient.PaymentStatusUiMessages.isProcessingStatus("verifying"))
        assertEquals(false, FamGatewayApiClient.PaymentStatusUiMessages.isProcessingStatus("pending"))
    }

    @Test
    fun parseValidatedResponseThrowsPendingOrderConflictExceptionWithRecoveryPayload() {
        // 409 PENDING with existing order payload allows seamless checkout resume
        val pendingConflict = try {
            FamGatewayApiClient.parseValidatedResponse(
                httpCode = 409,
                isSuccessful = false,
                raw = """
                {
                  "ok": false,
                  "status": "PENDING",
                  "orderId": "fg_pend_99",
                  "error": "You already have a pending payment order (fg_pend_99) for Monthly Premium.",
                  "order": {
                    "orderId": "fg_pend_99",
                    "planId": "monthly",
                    "planName": "Monthly Premium",
                    "tier": "PREMIUM_MONTHLY",
                    "amountInr": 99,
                    "payableAmountInr": 99.04,
                    "durationDays": 30,
                    "qrUrl": "https://famgateway.in/qr/fg_pend_99",
                    "upiIntent": "upi://pay?pa=merchant@upi&am=99.04",
                    "expiresAtMs": 1700000900000
                  }
                }
                """.trimIndent()
            )
            null
        } catch (e: FamGatewayApiClient.PendingOrderConflictException) {
            e
        }
        assertTrue(pendingConflict != null)
        assertEquals("PENDING", pendingConflict!!.status)
        assertEquals("fg_pend_99", pendingConflict.orderId)
        assertEquals(99.04, pendingConflict.existingOrder!!.displayPayableInr, 0.0001)
        assertEquals(1700000900000L, pendingConflict.existingOrder.expiresAtMs)

        // 409 PROCESSING preserves processing status and orderId
        val procConflict = try {
            FamGatewayApiClient.parseValidatedResponse(
                httpCode = 409,
                isSuccessful = false,
                raw = """{"ok":false,"status":"PROCESSING","orderId":"fg_proc_7","error":"Payment confirmation is still pending."}"""
            )
            null
        } catch (e: FamGatewayApiClient.PendingOrderConflictException) {
            e
        }
        assertTrue(procConflict != null)
        assertEquals("PROCESSING", procConflict!!.status)
        assertEquals("fg_proc_7", procConflict.orderId)
        assertEquals("Payment confirmation is still pending.", procConflict.message)

        // 409 PAID includes entitlement fields for immediate refresh & unlock
        val paidConflict = try {
            FamGatewayApiClient.parseValidatedResponse(
                httpCode = 409,
                isSuccessful = false,
                raw = """{"ok":false,"status":"PAID","orderId":"fg_paid_7","tier":"PREMIUM_MONTHLY","utr":"UTR777","expiresAtMs":1702592000000,"error":"Payment successfully verified."}"""
            )
            null
        } catch (e: FamGatewayApiClient.PendingOrderConflictException) {
            e
        }
        assertTrue(paidConflict != null)
        assertEquals("PAID", paidConflict!!.status)
        assertEquals("PREMIUM_MONTHLY", paidConflict.tier)
        assertEquals("UTR777", paidConflict.utr)
        assertEquals(1702592000000L, paidConflict.expiresAtMs)
    }

    @Test
    fun parseCreatedOrderResponseDefaultsToFifteenMinuteExpiryWindow() {
        val before = System.currentTimeMillis()
        val order = FamGatewayApiClient.parseCreatedOrderResponse(
            org.json.JSONObject("""{"orderId":"fg_exp_def","planName":"Weekly Premium","amountInr":49}"""),
            defaultPlanId = "weekly"
        )
        val after = System.currentTimeMillis()
        assertEquals("weekly", order.planId)
        assertTrue(order.expiresAtMs >= before + 899_000L)
        assertTrue(order.expiresAtMs <= after + 901_000L)
    }
}
