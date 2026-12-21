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
    fun configuredBackendUrlPointsToDeployedNetlifySite() {
        assertEquals(
            "https://speakmateai-english-yy0d.netlify.app",
            FamGatewayApiClient.DEFAULT_FUNCTIONS_BASE_URL
        )
        assertEquals(
            "https://speakmateai-english-yy0d.netlify.app",
            FamGatewayApiClient.FUNCTIONS_BASE_URL
        )
    }

    @Test
    fun resolveBackendBaseUrlEnforcesHttpsAndTrimsTrailingSlash() {
        assertEquals(
            "https://speakmateai-english-yy0d.netlify.app",
            FamGatewayApiClient.resolveBackendBaseUrl("https://speakmateai-english-yy0d.netlify.app/")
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
            Triple(403, false, """{"ok":false,"error":"Forbidden"}""") to "Administrator",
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
}
