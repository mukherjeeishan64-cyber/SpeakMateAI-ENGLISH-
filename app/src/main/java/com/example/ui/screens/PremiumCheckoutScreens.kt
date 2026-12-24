package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AppConfig
import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentTransaction
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.PaymentFlowState
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatInr(amount: Double): String = PaymentReconciliation.formatInr(amount)

internal fun formatDateTime(millis: Long?): String {
    if (millis == null || millis <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(millis))
}

internal fun formatDateOnly(millis: Long?): String {
    if (millis == null || millis <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))
}

internal fun tierLabel(tier: String): String = when (tier.uppercase()) {
    "TRIAL_1DAY" -> "One-Day Trial"
    "PREMIUM_WEEKLY" -> "Weekly Premium"
    "PREMIUM_MONTHLY" -> "Monthly Premium"
    "PREMIUM_YEARLY" -> "Yearly Premium"
    else -> "No Active Plan"
}

@Composable
fun FamGatewayPaymentFlowCard(
    flowState: PaymentFlowState,
    onVerifyNow: (String) -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current

    when (flowState) {
        PaymentFlowState.Idle -> Unit

        is PaymentFlowState.CreatingOrder -> {
            ClayCard(
                containerColor = Sapphire900,
                cornerRadius = 26.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth().testTag("payment_creating_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = Gold500)
                    Text(
                        "Creating UPI Payment Session...",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Preparing secure QR code for ${flowState.planName}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        is PaymentFlowState.AwaitingPayment -> {
            val order = flowState.order
            var remainingSec by remember(order.orderId) {
                mutableLongStateOf(((order.expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
            }
            LaunchedEffect(order.orderId) {
                while (remainingSec > 0L) {
                    delay(1000L)
                    remainingSec = ((order.expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                }
            }
            val mm = remainingSec / 60L
            val ss = remainingSec % 60L

            ClayCard(
                containerColor = Sapphire900,
                cornerRadius = 28.dp,
                shadowElevation = 14.dp,
                modifier = Modifier.fillMaxWidth().testTag("payment_qr_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = Gold500)
                        Text(
                            "Complete UPI Payment",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val payableInr = order.displayPayableInr
                    Text(
                        "${order.planName} • ${formatInr(payableInr)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Gold500,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Order ID: ${order.orderId}  •  Expires in ${String.format(Locale.US, "%02d:%02d", mm, ss)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )

                    if (order.qrUrl.startsWith("https://")) {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.White)
                                .border(2.dp, Teal500, RoundedCornerShape(20.dp))
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = order.qrUrl,
                                contentDescription = "Dynamic UPI payment QR code for ${formatInr(payableInr)}",
                                modifier = Modifier.size(196.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    if (order.upiId.isNotBlank()) {
                        Text(
                            "Payee UPI: ${order.upiId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }

                    Text(
                        "Auto-checking payment status every 4 seconds. Premium activates ONLY after server verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center
                    )

                    if (order.upiIntent.startsWith("upi://")) {
                        ClayButton(
                            text = "Open UPI App (${formatInr(payableInr)})",
                            containerColor = Gold500,
                            contentColor = Sapphire950,
                            onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(order.upiIntent)))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        context,
                                        "No UPI app found. Scan the QR code or use Web Checkout.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("open_upi_app_button")
                        )
                    }

                    if (order.checkoutUrl.startsWith("https://")) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(order.checkoutUrl)))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Could not open browser checkout.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("open_web_checkout_button")
                        ) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Open Hosted Checkout", color = Color.White)
                        }
                    }

                    ClayButton(
                        text = "I've Paid — Verify Now",
                        containerColor = Teal500,
                        onClick = { onVerifyNow(order.orderId) },
                        modifier = Modifier.fillMaxWidth().testTag("verify_payment_now_button")
                    )

                    TextButton(onClick = onCancel) {
                        Text("Cancel Payment", color = Color.White.copy(alpha = 0.78f))
                    }
                }
            }
        }

        is PaymentFlowState.Verifying -> {
            ClayCard(
                containerColor = Sapphire800,
                cornerRadius = 26.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth().testTag("payment_verifying_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = Teal500)
                    Text(
                        "Verifying Payment Securely...",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Confirming bank UTR and amount for Order ${flowState.orderId} with our server.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        is PaymentFlowState.Success -> {
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 28.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth().testTag("payment_success_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ClayIconOrb(
                        icon = Icons.Default.CheckCircle,
                        contentDescription = "Payment verified",
                        accentColor = Emerald500,
                        size = 56.dp
                    )
                    Text(
                        "Payment Verified!",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${tierLabel(flowState.tier)} is now active.",
                        style = MaterialTheme.typography.titleMedium,
                        color = Emerald500,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Order ID: ${flowState.orderId}\n" +
                            (if (flowState.utr.isNotBlank()) "UTR: ${flowState.utr}\n" else "") +
                            "Valid Until: ${formatDateTime(flowState.expiresAtMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    ClayButton(
                        text = "Continue Learning",
                        containerColor = Emerald500,
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth().testTag("payment_success_done_button")
                    )
                }
            }
        }

        is PaymentFlowState.Failed -> {
            ClayCard(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                cornerRadius = 26.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth().testTag("payment_failed_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.WarningAmber,
                        contentDescription = "Payment not completed",
                        tint = Coral500,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        "Payment Not Completed",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        flowState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    if (flowState.orderId.isNotBlank()) {
                        ClayButton(
                            text = "Check Payment Status Again",
                            containerColor = Teal500,
                            onClick = { onVerifyNow(flowState.orderId) },
                            modifier = Modifier.fillMaxWidth().testTag("payment_retry_verify_button")
                        )
                    }
                    TextButton(onClick = onDone) {
                        Text("Back to Plans")
                    }
                    Text(
                        "Need help? Email ishanmukherjee60@gmail.com with your Order ID.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun SubscriptionStatusBannerCard(
    profile: UserProfile,
    subscription: UserSubscription?,
    onRefresh: () -> Unit
) {
    val expiresMs = subscription?.effectiveEndDate?.toDate()?.time ?: profile.subscriptionExpiresAt?.toDate()?.time
    val candidateTier = subscription?.tier?.takeIf { it.isNotBlank() } ?: profile.subscriptionTier
    val isPaidTier = candidateTier.uppercase() in setOf(
        "TRIAL_1DAY", "PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY"
    )
    val isActive = (subscription?.isEffectivelyActive ?: profile.premiumActive) &&
        isPaidTier &&
        (expiresMs == null || expiresMs > System.currentTimeMillis())
    val activeTier = if (isActive) candidateTier else "NONE"
    val wasTrial = !isActive && (candidateTier.equals("TRIAL_1DAY", ignoreCase = true) || subscription?.trialUsed == true)
    val daysLeft = if (isActive && expiresMs != null) {
        ((expiresMs - System.currentTimeMillis()) / (24L * 60L * 60L * 1000L)).coerceAtLeast(0L)
    } else 0L
    val hoursLeft = if (isActive && expiresMs != null) {
        ((expiresMs - System.currentTimeMillis()) / (60L * 60L * 1000L)).coerceAtLeast(0L)
    } else 0L

    ClayCard(
        containerColor = if (isActive) ClayMintPastel else MaterialTheme.colorScheme.surface,
        cornerRadius = 26.dp,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClayIconOrb(
                    icon = Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    accentColor = if (isActive) Emerald500 else Coral500,
                    size = 48.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            isActive -> "Active: ${tierLabel(activeTier)}"
                            wasTrial -> "One-Day Trial Expired"
                            else -> "No Active Subscription"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        when {
                            isActive && activeTier.equals("TRIAL_1DAY", ignoreCase = true) && expiresMs != null ->
                                "Expires ${formatDateTime(expiresMs)} (${hoursLeft}h left) • No auto-debit"
                            isActive && expiresMs != null ->
                                "Expires ${formatDateOnly(expiresMs)} ($daysLeft days left)"
                            isActive ->
                                "Unlimited AI Tutor, all lessons, Fluency X-Ray & ad-free learning."
                            wasTrial ->
                                "Choose Weekly, Monthly, or Yearly Premium to continue learning."
                            else ->
                                "Subscribe to a plan below to unlock all lessons, AI Tutor & speaking tools."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_subscription_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync subscription", modifier = Modifier.size(18.dp))
                }
            }
            if (isActive && !activeTier.equals("TRIAL_1DAY", ignoreCase = true)) {
                Text(
                    "Note: Renewing early adds extra days onto your current expiry date — you never lose remaining paid days.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ActivePlanCard(
    plan: SubscriptionPlan,
    isCurrentPlan: Boolean,
    isBusy: Boolean,
    purchaseEnabled: Boolean = true,
    onSubscribe: (SubscriptionPlan) -> Unit
) {
    val isTrial = plan.isTrialPlan
    val isBest = plan.tier.equals("PREMIUM_YEARLY", ignoreCase = true) ||
        plan.badge.contains("Best", ignoreCase = true)
    val accent = when {
        isBest -> Gold500
        isTrial -> Emerald500
        plan.tier.equals("PREMIUM_MONTHLY", ignoreCase = true) -> Teal500
        else -> Sapphire800
    }

    ClayCard(
        containerColor = if (isBest) Sapphire900 else MaterialTheme.colorScheme.surface,
        cornerRadius = 26.dp,
        shadowElevation = if (isBest) 14.dp else 9.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_card_${plan.planId.ifBlank { plan.id }}")
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        plan.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isBest) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    if (plan.description.isNotBlank()) {
                        Text(
                            plan.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isBest) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (plan.badge.isNotBlank()) {
                    ClayChip(
                        label = plan.badge,
                        selected = true,
                        onClick = {},
                        modifier = Modifier
                    )
                }
            }

            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    formatInr(plan.priceInr),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isBest) Gold500 else Teal500
                )
                Text(
                    if (isTrial) {
                        "/ 1 day (one-time trial • no auto-debit)"
                    } else {
                        "/ ${plan.durationDays} days (prepaid UPI pass)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isBest) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    Icons.Default.Bolt,
                    contentDescription = null,
                    tint = if (isBest) Gold500 else Teal500,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    "${plan.fairUseDailyAiLimit} AI requests / day (fair-use)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isBest) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }

            plan.effectiveFeatures.take(7).forEach { benefit ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isBest) Gold500 else Emerald500,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        benefit,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isBest) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            val paymentsEnabled = com.example.data.remote.FamGatewayApiClient.isPaymentsEnabled()
            val canPurchase = paymentsEnabled && purchaseEnabled && !isBusy && plan.isPublished
            ClayButton(
                text = when {
                    !plan.isPublished -> "Plans Temporarily Unavailable"
                    !paymentsEnabled -> "Checkout Paused (Merchant Setup Pending)"
                    !purchaseEnabled -> "Purchase Unavailable"
                    isTrial -> "Start ${formatInr(plan.priceInr)} Trial via UPI"
                    isCurrentPlan -> "Extend ${plan.name} via UPI"
                    else -> "Subscribe — ${formatInr(plan.priceInr)} via UPI"
                },
                containerColor = accent,
                contentColor = if (isBest) Sapphire950 else Color.White,
                enabled = canPurchase,
                onClick = { onSubscribe(plan) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscribe_plan_${plan.planId.ifBlank { plan.id }}")
            )
        }
    }
}

@Composable
fun TrialEligibilityNoteCard(reason: String) {
    val message = when (reason) {
        "trial_already_used" ->
            "Your one-time ₹1 One-Day Trial has already been used on this account. Pick Weekly, Monthly, or Yearly Premium to continue."
        "existing_paid_history" ->
            "The ₹1 One-Day Trial is exclusively for brand-new accounts with no prior paid plans."
        "not_new_account" ->
            "The ₹1 One-Day Trial is available only for newly registered accounts. Choose a Premium plan below to unlock full access."
        else -> return
    }
    ClayCard(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        cornerRadius = 20.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().testTag("trial_ineligible_card")
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Bolt, contentDescription = null, tint = Teal500, modifier = Modifier.size(20.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PlansUnavailableCard(message: String) {
    ClayCard(
        containerColor = MaterialTheme.colorScheme.errorContainer,
        cornerRadius = 24.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().testTag("plans_unavailable_card")
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Plans Temporarily Unavailable",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Purchasing is safely disabled until at least one published plan is available. Existing subscribers keep their valid access.",
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(Modifier.height(4.dp))
            ClayButton(
                text = "Purchase Disabled",
                containerColor = MaterialTheme.colorScheme.outline,
                contentColor = MaterialTheme.colorScheme.onSurface,
                enabled = false,
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("plans_unavailable_disabled_button")
            )
        }
    }
}

@Composable
fun PaymentSecurityNoteCard() {
    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 6.dp) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Default.Security, contentDescription = null, tint = Teal500)
            Column {
                Text("Server-Verified UPI Payments", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Powered by FamGateway UPI. Prepaid passes never auto-debit your bank. To protect your account, merchant keys and subscription activation stay server-verified (never inside the app). Refunds are handled manually by support (ishanmukherjee60@gmail.com).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PaymentHistorySection(
    transactions: List<PaymentTransaction>,
    orders: List<PaymentOrder>,
    onVerifyPendingOrder: (String) -> Unit
) {
    val context = LocalContext.current
    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = Teal500)
                Text("Payment History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            if (transactions.isEmpty() && orders.isEmpty()) {
                Text(
                    "No payment orders yet. Your verified UPI receipts will appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                transactions.take(15).forEach { txn ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(txn.planName.ifBlank { tierLabel(txn.tier) }, fontWeight = FontWeight.SemiBold)
                            Text(formatInr(txn.effectivePaidAmountInr), color = Emerald500, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            PaymentReconciliation.forTransaction(txn),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "PAID • Order ${txn.orderId}" + if (txn.utr.isNotBlank()) " • UTR ${txn.utr}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatDateTime(txn.createdAt?.toDate()?.time),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (txn.refundStatus != "NONE" && txn.refundStatus.isNotBlank()) {
                            Text(
                                "Refund: ${txn.refundStatus}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Coral500,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (txn.receiptUrl.startsWith("https://")) {
                            TextButton(
                                onClick = {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(txn.receiptUrl)))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Unable to open receipt.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Text("Download PDF Receipt")
                            }
                        }
                    }
                }

                // Show non-paid orders (pending / expired / failed) so users can re-verify
                orders.filter { it.status != "PAID" }.take(8).forEach { order ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${order.planName} • ${formatInr(order.effectivePayableAmountInr)}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                PaymentReconciliation.forOrder(order),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${order.status} • Order ${order.orderId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (order.status == "PENDING") Gold500 else Coral500
                            )
                        }
                        if (order.status == "PENDING") {
                            TextButton(onClick = { onVerifyPendingOrder(order.orderId) }) {
                                Text("Verify")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlansLoadingRow() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Teal500)
        Spacer(Modifier.width(10.dp))
        Text("Loading available plans...", style = MaterialTheme.typography.bodyMedium)
    }
}
