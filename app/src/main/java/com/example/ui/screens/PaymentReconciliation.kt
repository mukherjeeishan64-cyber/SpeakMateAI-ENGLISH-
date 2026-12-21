package com.example.ui.screens

import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentTransaction
import com.example.data.model.UserSubscription
import java.util.Locale

internal object PaymentReconciliation {

    fun formatInr(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            "₹${amount.toLong()}"
        } else {
            "₹${String.format(Locale.US, "%.2f", amount)}"
        }
    }

    fun formatAmountLine(
        amountInr: Double,
        payableAmountInr: Double?,
        paidAmountInr: Double?,
        isPaid: Boolean
    ): String {
        val planText = if (amountInr > 0.0) formatInr(amountInr) else "—"
        val payableText = when {
            payableAmountInr != null && payableAmountInr > 0.0 -> formatInr(payableAmountInr)
            amountInr > 0.0 -> "${formatInr(amountInr)} (legacy)"
            else -> "—"
        }
        val paidText = when {
            paidAmountInr != null && paidAmountInr > 0.0 -> formatInr(paidAmountInr)
            isPaid && payableAmountInr != null && payableAmountInr > 0.0 -> "${formatInr(payableAmountInr)} (legacy)"
            isPaid && amountInr > 0.0 -> "${formatInr(amountInr)} (legacy)"
            else -> "—"
        }
        return "Plan $planText • Payable $payableText • Paid $paidText"
    }

    fun forTransaction(txn: PaymentTransaction): String = formatAmountLine(
        amountInr = txn.amountInr,
        payableAmountInr = txn.payableAmountInr,
        paidAmountInr = txn.paidAmountInr,
        isPaid = txn.status == "PAID"
    )

    fun forOrder(order: PaymentOrder): String = formatAmountLine(
        amountInr = order.amountInr,
        payableAmountInr = order.payableAmountInr,
        paidAmountInr = order.paidAmountInr,
        isPaid = order.status == "PAID"
    )

    fun forSubscription(sub: UserSubscription): String {
        val planText = if (sub.lastAmountInr > 0.0) formatInr(sub.lastAmountInr) else "—"
        val paidText = when {
            sub.lastPaidAmountInr != null && sub.lastPaidAmountInr > 0.0 -> formatInr(sub.lastPaidAmountInr)
            sub.lastAmountInr > 0.0 -> "${formatInr(sub.lastAmountInr)} (legacy)"
            else -> "—"
        }
        return "Last Plan $planText • Paid $paidText"
    }
}
