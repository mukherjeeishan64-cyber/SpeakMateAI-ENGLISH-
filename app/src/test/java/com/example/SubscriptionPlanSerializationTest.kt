package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.model.SubscriptionPlan
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.util.CustomClassMapper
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

/**
 * Verifies that [SubscriptionPlan] deserializes and serializes cleanly through Firestore's
 * real [CustomClassMapper] without conflicting getter exceptions (e.g. `isPublished` vs `published`),
 * while preserving the `"isPublished"` Firestore field and fail-closed publication checks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubscriptionPlanSerializationTest {

    private var createdApp: FirebaseApp? = null

    private fun testDocRef(docId: String = "plan_doc_id"): DocumentReference {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val app = FirebaseApp.getApps(context).firstOrNull { it.name == "plan-mapper-test" }
            ?: FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("test-project-local")
                    .setApplicationId("1:000000000000:android:0000000000000000")
                    .setApiKey("local-unit-test-placeholder")
                    .build(),
                "plan-mapper-test"
            ).also { createdApp = it }
        return FirebaseFirestore.getInstance(app).collection("plans").document(docId)
    }

    @After
    fun tearDown() {
        createdApp?.delete()
        createdApp = null
    }

    private fun decode(raw: Map<String, Any?>, docId: String = "plan_doc_id"): SubscriptionPlan =
        CustomClassMapper.convertToCustomClass(raw, SubscriptionPlan::class.java, testDocRef(docId))

    @Test
    fun deserializesFirestoreDocWithIsPublishedTrue() {
        val raw = mapOf(
            "planId" to "monthly",
            "name" to "Monthly Premium",
            "tier" to "PREMIUM_MONTHLY",
            "priceInr" to 99.0,
            "durationDays" to 30L,
            "isPublished" to true,
            "isTrial" to false
        )

        val plan = decode(raw)
        assertNotNull(plan)
        assertEquals("monthly", plan.planId)
        assertEquals(true, plan.isPublishedFlag)
        assertTrue(plan.isPublished)
        assertFalse(plan.isTrial)
        assertFalse(plan.isTrialPlan)
    }

    @Test
    fun deserializesFirestoreDocWithIsPublishedFalseFailsClosed() {
        val raw = mapOf(
            "planId" to "monthly",
            "name" to "Monthly Premium",
            "tier" to "PREMIUM_MONTHLY",
            "priceInr" to 99.0,
            "durationDays" to 30L,
            "isPublished" to false,
            "published" to true,
            "active" to true
        )

        val plan = decode(raw)
        assertEquals(false, plan.isPublishedFlag)
        assertFalse(plan.isPublished)
    }

    @Test
    fun adminUnpublishViaPublishedFalseOverridesStaleIsPublishedTrue() {
        val raw = mapOf(
            "planId" to "weekly",
            "name" to "Weekly Premium",
            "tier" to "PREMIUM_WEEKLY",
            "priceInr" to 49.0,
            "durationDays" to 7L,
            "isPublished" to true,
            "published" to false,
            "active" to false
        )

        val plan = decode(raw)
        assertEquals(true, plan.isPublishedFlag)
        assertEquals(false, plan.published)
        assertFalse(plan.isPublished)
    }

    @Test
    fun deserializesLegacyDocsWithPublishedOrActiveOnly() {
        val publishedTrue = decode(mapOf("planId" to "p1", "published" to true, "active" to false))
        assertNull(publishedTrue.isPublishedFlag)
        assertTrue(publishedTrue.isPublished)

        val publishedFalse = decode(mapOf("planId" to "p2", "published" to false, "active" to true))
        assertFalse(publishedFalse.isPublished)

        val activeFalseOnly = decode(mapOf("planId" to "p3", "active" to false))
        assertFalse(activeFalseOnly.isPublished)

        val activeTrueOnly = decode(mapOf("planId" to "p4", "active" to true))
        assertTrue(activeTrueOnly.isPublished)
    }

    @Test
    fun deserializesIsTrialFieldAndExcludesComputedHelpersOnRoundTrip() {
        val raw = mapOf(
            "planId" to "trial_1day",
            "name" to "One-Day Trial",
            "tier" to "TRIAL_1DAY",
            "priceInr" to 1.0,
            "durationDays" to 1L,
            "benefits" to listOf("Unlimited AI Tutor"),
            "isTrial" to true,
            "isPublished" to true,
            "published" to true,
            "active" to true
        )

        val plan = decode(raw)
        assertTrue(plan.isTrial)
        assertTrue(plan.isTrialPlan)
        assertTrue(plan.isPublished)
        assertEquals(listOf("Unlimited AI Tutor"), plan.effectiveFeatures)

        @Suppress("UNCHECKED_CAST")
        val serialized = CustomClassMapper.convertToPlainJavaTypes(plan) as Map<String, Any?>
        assertEquals(true, serialized["isPublished"])
        assertEquals(true, serialized["isTrial"])
        assertEquals(true, serialized["published"])
        assertEquals(true, serialized["active"])
        assertFalse("Computed effectiveFeatures must be excluded", serialized.containsKey("effectiveFeatures"))
        assertFalse("Computed trialPlan must be excluded", serialized.containsKey("trialPlan"))
    }
}
