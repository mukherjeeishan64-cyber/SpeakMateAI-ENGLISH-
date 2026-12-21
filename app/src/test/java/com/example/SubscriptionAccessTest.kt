package com.example

import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentTransaction
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.ui.screens.PaymentReconciliation
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class SubscriptionAccessTest {

    private fun isEffectivelyPremium(
        profile: UserProfile?,
        sub: UserSubscription?,
        nowMs: Long
    ): Boolean {
        val activeFlag = sub?.active ?: (profile?.premiumActive == true)
        if (!activeFlag) return false
        val expiresMs = sub?.expiresAt?.toDate()?.time ?: profile?.subscriptionExpiresAt?.toDate()?.time
        return expiresMs == null || expiresMs > nowMs
    }

    @Test
    fun freeUserHasNoPremiumAccess() {
        val profile = UserProfile(userId = "u1", premiumActive = false, subscriptionTier = "FREE")
        assertFalse(isEffectivelyPremium(profile, null, 1_700_000_000_000L))
    }

    @Test
    fun activeUnexpiredSubscriptionGrantsPremiumAccess() {
        val now = 1_700_000_000_000L
        val futureTs = Timestamp(Date(now + 7L * 24 * 60 * 60 * 1000))
        val profile = UserProfile(
            userId = "u1",
            premiumActive = true,
            subscriptionTier = "PREMIUM_MONTHLY",
            subscriptionExpiresAt = futureTs
        )
        val sub = UserSubscription(
            userId = "u1",
            tier = "PREMIUM_MONTHLY",
            active = true,
            status = "ACTIVE",
            expiresAt = futureTs
        )
        assertTrue(isEffectivelyPremium(profile, sub, now))
    }

    @Test
    fun expiredSubscriptionRevokesPremiumImmediately() {
        val now = 1_700_000_000_000L
        val pastTs = Timestamp(Date(now - 60_000L))
        val profile = UserProfile(
            userId = "u1",
            premiumActive = true,
            subscriptionTier = "PREMIUM_YEARLY",
            subscriptionExpiresAt = pastTs
        )
        val sub = UserSubscription(
            userId = "u1",
            tier = "PREMIUM_YEARLY",
            active = true,
            status = "ACTIVE",
            expiresAt = pastTs
        )
        assertFalse(isEffectivelyPremium(profile, sub, now))
    }

    @Test
    fun revokedSubscriptionOverridesStaleProfileFlag() {
        val now = 1_700_000_000_000L
        val futureTs = Timestamp(Date(now + 60_000L))
        val profile = UserProfile(
            userId = "u1",
            premiumActive = true,
            subscriptionTier = "PREMIUM_MONTHLY",
            subscriptionExpiresAt = futureTs
        )
        val revokedSub = UserSubscription(
            userId = "u1",
            tier = "FREE",
            active = false,
            status = "REVOKED",
            expiresAt = Timestamp(Date(now - 1000L))
        )
        assertFalse(isEffectivelyPremium(profile, revokedSub, now))
    }

    @Test
    fun planAndOrderModelsPreserveWeeklyMonthlyYearlyDefaults() {
        val plan = SubscriptionPlan(
            planId = "weekly",
            name = "Weekly Premium",
            tier = "PREMIUM_WEEKLY",
            priceInr = 49.0,
            durationDays = 7,
            active = true
        )
        val order = PaymentOrder(
            orderId = "fg_TEST1",
            uid = "u1",
            planId = plan.planId,
            tier = plan.tier,
            amountInr = plan.priceInr,
            status = "PENDING"
        )
        assertEquals("PREMIUM_WEEKLY", order.tier)
        assertEquals(49.0, order.amountInr, 0.001)
        assertEquals("PENDING", order.status)
    }

    @Test
    fun reconciliationDisplaysAllThreeAmountsForHistoryAndAdminViews() {
        val txn = PaymentTransaction(
            transactionId = "utr_1",
            orderId = "fg_INC_1",
            amountInr = 99.0,
            payableAmountInr = 99.03,
            paidAmountInr = 99.03,
            status = "PAID"
        )
        assertEquals("Plan ₹99 • Payable ₹99.03 • Paid ₹99.03", PaymentReconciliation.forTransaction(txn))
        assertEquals(99.03, txn.effectivePaidAmountInr, 0.001)

        val pendingOrder = PaymentOrder(
            orderId = "fg_INC_2",
            amountInr = 99.0,
            payableAmountInr = 99.05,
            paidAmountInr = null,
            status = "PENDING"
        )
        assertEquals("Plan ₹99 • Payable ₹99.05 • Paid —", PaymentReconciliation.forOrder(pendingOrder))
        assertEquals(99.05, pendingOrder.effectivePayableAmountInr, 0.001)

        val sub = UserSubscription(
            userId = "u1",
            lastAmountInr = 99.0,
            lastPaidAmountInr = 99.03,
            active = true,
            status = "ACTIVE"
        )
        assertEquals("Last Plan ₹99 • Paid ₹99.03", PaymentReconciliation.forSubscription(sub))
        assertEquals(99.03, sub.effectiveLastPaidAmountInr, 0.001)
    }

    @Test
    fun legacyRecordsWithoutPayableAndPaidFieldsRemainCompatible() {
        val legacyTxn = PaymentTransaction(
            transactionId = "utr_legacy",
            orderId = "fg_LEG_1",
            amountInr = 99.0,
            payableAmountInr = null,
            paidAmountInr = null,
            status = "PAID"
        )
        assertEquals(99.0, legacyTxn.effectivePayableAmountInr, 0.001)
        assertEquals(99.0, legacyTxn.effectivePaidAmountInr, 0.001)
        assertEquals(
            "Plan ₹99 • Payable ₹99 (legacy) • Paid ₹99 (legacy)",
            PaymentReconciliation.forTransaction(legacyTxn)
        )

        val legacyPendingOrder = PaymentOrder(
            orderId = "fg_LEG_2",
            amountInr = 49.0,
            payableAmountInr = null,
            paidAmountInr = null,
            status = "PENDING"
        )
        assertEquals(49.0, legacyPendingOrder.effectivePayableAmountInr, 0.001)
        assertEquals(null, legacyPendingOrder.effectivePaidAmountInr)
        assertEquals(
            "Plan ₹49 • Payable ₹49 (legacy) • Paid —",
            PaymentReconciliation.forOrder(legacyPendingOrder)
        )

        val legacySub = UserSubscription(
            userId = "u_legacy",
            lastAmountInr = 599.0,
            lastPaidAmountInr = null,
            active = true,
            status = "ACTIVE"
        )
        assertEquals(599.0, legacySub.effectiveLastPaidAmountInr, 0.001)
        assertEquals("Last Plan ₹599 • Paid ₹599 (legacy)", PaymentReconciliation.forSubscription(legacySub))
    }
}
