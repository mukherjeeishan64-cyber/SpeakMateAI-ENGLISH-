package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentTransaction
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold500
import com.example.ui.theme.Teal500
import com.example.ui.viewmodel.SpeakMateViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSubscriptionsTab(
    plans: List<SubscriptionPlan>,
    subscriptions: List<UserSubscription>,
    orders: List<PaymentOrder>,
    transactions: List<PaymentTransaction>,
    users: List<UserProfile>,
    isPrimaryAdmin: Boolean,
    viewModel: SpeakMateViewModel
) {
    var search by remember { mutableStateOf("") }
    var txnFilter by remember { mutableStateOf("ALL") }
    var editingPlan by remember { mutableStateOf<SubscriptionPlan?>(null) }
    var showNewPlanDialog by remember { mutableStateOf(false) }
    var blockedReason by remember { mutableStateOf<String?>(null) }
    var refundTarget by remember { mutableStateOf<PaymentTransaction?>(null) }

    val activePlansCount = plans.count { it.active }
    val activeSubsCount = subscriptions.count {
        it.active && (it.expiresAt?.toDate()?.time ?: 0L) > System.currentTimeMillis()
    }
    val totalRevenue = transactions.filter { it.status == "PAID" && it.refundStatus != "REFUNDED" }
        .sumOf { it.effectivePaidAmountInr }
    val failedOrdersCount = orders.count { it.status == "FAILED" || it.status == "EXPIRED" }

    val filteredTxns = remember(transactions, search, txnFilter) {
        transactions.filter { t ->
            val matchFilter = when (txnFilter) {
                "PAID" -> t.status == "PAID" && t.refundStatus == "NONE"
                "REFUND" -> t.refundStatus != "NONE"
                else -> true
            }
            val q = search.trim().lowercase()
            val matchSearch = q.isBlank() ||
                t.orderId.lowercase().contains(q) ||
                t.uid.lowercase().contains(q) ||
                t.utr.lowercase().contains(q) ||
                t.senderName.lowercase().contains(q)
            matchFilter && matchSearch
        }
    }

    val failedOrders = remember(orders, search) {
        orders.filter { o ->
            (o.status == "FAILED" || o.status == "EXPIRED" || o.status == "PENDING") &&
                (search.isBlank() ||
                    o.orderId.lowercase().contains(search.trim().lowercase()) ||
                    o.uid.lowercase().contains(search.trim().lowercase()))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // KPI Summary
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminMiniStat("Active Plans", "$activePlansCount / ${plans.size}", Teal500, Modifier.weight(1f))
                AdminMiniStat("Active Subs", "$activeSubsCount", Emerald500, Modifier.weight(1f))
                AdminMiniStat("Net Revenue", formatInr(totalRevenue), Gold500, Modifier.weight(1f))
            }
        }

        // Plans Management Header
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Premium Plans", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Rule: At least ONE regular Premium plan (Weekly/Monthly/Yearly) must always stay active.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isPrimaryAdmin) {
                            ClayButton(
                                text = "New",
                                containerColor = Teal500,
                                onClick = { showNewPlanDialog = true },
                                modifier = Modifier.testTag("admin_add_plan_button")
                            )
                        }
                    }

                    if (!isPrimaryAdmin) {
                        Text(
                            "Read-only Staff view: plan pricing, limits, and refunds can only be changed by the Primary Admin.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val activeRegularPlansCount = plans.count {
                        it.active && it.tier in setOf("PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY")
                    }
                    if (plans.isEmpty()) {
                        Text(
                            "No plans in Firestore yet. Seed the default One-Day Trial (₹1), Weekly (₹49), Monthly (₹99), and Yearly (₹799) plans.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (isPrimaryAdmin) {
                            OutlinedButton(
                                onClick = { viewModel.adminSeedDefaultPlans() },
                                modifier = Modifier.fillMaxWidth().testTag("admin_seed_plans_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Seed Default Plans")
                            }
                        }
                    } else {
                        plans.forEach { plan ->
                            val isRegularPlan = plan.tier in setOf("PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY")
                            val isLastActive = isRegularPlan && plan.active && activeRegularPlansCount <= 1
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${plan.name} — ${formatInr(plan.priceInr)}", fontWeight = FontWeight.Bold)
                                        Text(
                                            "${plan.durationDays} days • ${plan.tier} • ${if (plan.active) "ACTIVE" else "INACTIVE"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (plan.active) Emerald500 else Coral500
                                        )
                                    }
                                    if (isPrimaryAdmin) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Switch(
                                                checked = plan.active,
                                                onCheckedChange = { checked ->
                                                    if (!checked && isLastActive) {
                                                        blockedReason = "Cannot deactivate the last active regular Premium plan. Keep at least one Weekly, Monthly, or Yearly plan active."
                                                    } else {
                                                        viewModel.adminTogglePlanActive(plan.planId.ifBlank { plan.id }, checked)
                                                    }
                                                },
                                                modifier = Modifier.testTag("admin_toggle_plan_${plan.planId.ifBlank { plan.id }}")
                                            )
                                            IconButton(onClick = { editingPlan = plan }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit plan")
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (isLastActive) {
                                                        blockedReason = "Cannot delete the last active regular Premium plan. Keep at least one Weekly, Monthly, or Yearly plan active."
                                                    } else {
                                                        viewModel.adminDeletePlan(plan.planId.ifBlank { plan.id })
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete plan", tint = Coral500)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search & Filter bar
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search by Order ID, User UID, UTR, or Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_payments_search")
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClayChip("All (${transactions.size})", txnFilter == "ALL", { txnFilter = "ALL" })
                ClayChip("Paid", txnFilter == "PAID", { txnFilter = "PAID" })
                ClayChip("Refunds", txnFilter == "REFUND", { txnFilter = "REFUND" })
                ClayChip("Pending/Failed ($failedOrdersCount)", txnFilter == "FAILED", { txnFilter = "FAILED" })
            }
        }

        // Active / Recent Subscriptions
        item {
            Text(
                "Subscriptions (${subscriptions.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(subscriptions.take(20), key = { "sub_${it.userId.ifBlank { it.id }}" }) { sub ->
            val name = users.firstOrNull { (it.userId.ifBlank { it.id }) == sub.userId }?.username ?: sub.userId.take(12)
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, shadowElevation = 5.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${tierLabel(sub.tier)} • ${sub.status} • Exp: ${formatDateOnly(sub.expiresAt?.toDate()?.time)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sub.active) Emerald500 else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (sub.lastAmountInr > 0.0 || sub.lastPaidAmountInr != null) {
                            Text(
                                PaymentReconciliation.forSubscription(sub),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = if (sub.active) Gold500 else Color.Gray
                    )
                }
            }
        }

        // Payment Transactions or Failed Orders
        if (txnFilter == "FAILED") {
            item {
                Text("Pending / Failed / Expired Orders (${failedOrders.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(failedOrders.take(40), key = { "ord_${it.orderId.ifBlank { it.id }}" }) { order ->
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, shadowElevation = 5.dp) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${order.planName} — ${formatInr(order.effectivePayableAmountInr)}", fontWeight = FontWeight.SemiBold)
                            Text(
                                PaymentReconciliation.forOrder(order),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${order.status} • Order ${order.orderId} • UID ${order.uid.take(10)}…",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (order.status == "PENDING") Gold500 else Coral500
                            )
                        }
                        TextButton(onClick = { viewModel.verifyActiveOrderNow(order.orderId) }) {
                            Text("Check")
                        }
                    }
                }
            }
        } else {
            item {
                Text("Verified Transactions (${filteredTxns.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(filteredTxns.take(40), key = { "txn_${it.transactionId.ifBlank { it.id }}" }) { txn ->
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, shadowElevation = 5.dp) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${txn.planName} • ${formatInr(txn.effectivePaidAmountInr)}", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (txn.refundStatus != "NONE") txn.refundStatus else txn.status,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (txn.refundStatus != "NONE") Coral500 else Emerald500,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            PaymentReconciliation.forTransaction(txn),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Order: ${txn.orderId} • UTR: ${txn.utr.ifBlank { "—" }} • ${txn.senderName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${formatDateTime(txn.createdAt?.toDate()?.time)} • Source: ${txn.verifiedSource}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isPrimaryAdmin) {
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                TextButton(onClick = { refundTarget = txn }) {
                                    Text("Update Refund Status")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (blockedReason != null) {
        AlertDialog(
            onDismissRequest = { blockedReason = null },
            title = { Text("Action Blocked") },
            text = { Text(blockedReason.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { blockedReason = null }) { Text("OK") }
            }
        )
    }

    if (isPrimaryAdmin && (showNewPlanDialog || editingPlan != null)) {
        PlanEditorDialog(
            initial = editingPlan,
            onDismiss = {
                showNewPlanDialog = false
                editingPlan = null
            },
            onSave = { planId, name, tier, price, days, badge, desc, benefits, fairUse, active ->
                viewModel.adminSavePlan(
                    planId = planId,
                    name = name,
                    tier = tier,
                    priceInr = price,
                    durationDays = days,
                    badge = badge,
                    description = desc,
                    benefits = benefits,
                    fairUseDailyAiLimit = fairUse,
                    sortOrder = editingPlan?.sortOrder ?: (plans.size + 1).toLong(),
                    active = active
                )
                showNewPlanDialog = false
                editingPlan = null
            }
        )
    }

    if (isPrimaryAdmin) refundTarget?.let { txn ->
        var selectedStatus by remember(txn.transactionId) { mutableStateOf(txn.refundStatus.ifBlank { "REFUND_REQUESTED" }) }
        var note by remember(txn.transactionId) { mutableStateOf(txn.refundNote) }
        AlertDialog(
            onDismissRequest = { refundTarget = null },
            title = { Text("Manual Refund Status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "FamGateway is non-custodial. Send refunds manually from your UPI app, then log the status here for Order ${txn.orderId}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("NONE", "REFUND_REQUESTED", "REFUNDED", "REJECTED").forEach { st ->
                            ClayChip(st, selectedStatus == st, { selectedStatus = st })
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.adminMarkRefund(txn.transactionId.ifBlank { txn.id }, selectedStatus, note)
                    refundTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { refundTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminMiniStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    ClayCard(modifier = modifier, cornerRadius = 18.dp, shadowElevation = 6.dp) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanEditorDialog(
    initial: SubscriptionPlan?,
    onDismiss: () -> Unit,
    onSave: (
        planId: String,
        name: String,
        tier: String,
        priceInr: Double,
        durationDays: Long,
        badge: String,
        description: String,
        benefits: List<String>,
        fairUseDailyAiLimit: Long,
        active: Boolean
    ) -> Unit
) {
    var planId by remember { mutableStateOf(initial?.planId ?: "") }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var tier by remember { mutableStateOf(initial?.tier ?: "PREMIUM_MONTHLY") }
    var priceText by remember { mutableStateOf(initial?.priceInr?.toLong()?.toString() ?: "99") }
    var daysText by remember { mutableStateOf(initial?.durationDays?.toString() ?: "30") }
    var badge by remember { mutableStateOf(initial?.badge ?: "") }
    var desc by remember { mutableStateOf(initial?.description ?: "") }
    var benefitsText by remember { mutableStateOf((initial?.benefits ?: emptyList()).joinToString("\n")) }
    var fairUseText by remember { mutableStateOf((initial?.fairUseDailyAiLimit ?: 200L).toString()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create Premium Plan" else "Edit ${initial.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initial == null) {
                    OutlinedTextField(
                        value = planId,
                        onValueChange = { planId = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' } },
                        label = { Text("Plan ID (e.g. weekly)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("TRIAL_1DAY", "PREMIUM_WEEKLY", "PREMIUM_MONTHLY", "PREMIUM_YEARLY").forEach { t ->
                        val label = when (t) {
                            "TRIAL_1DAY" -> "1-DAY TRIAL"
                            else -> t.removePrefix("PREMIUM_")
                        }
                        ClayChip(label, tier == t, {
                            tier = t
                            if (t == "TRIAL_1DAY") {
                                daysText = "1"
                                if (priceText == "99" || priceText == "49" || priceText == "799") priceText = "1"
                            }
                        })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it }, label = { Text("Price (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = daysText, onValueChange = { daysText = it }, label = { Text("Days") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("Badge") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = fairUseText, onValueChange = { fairUseText = it }, label = { Text("Fair-Use/Day") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Short description") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = benefitsText, onValueChange = { benefitsText = it }, label = { Text("Benefits (one per line)") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Active for purchase")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (err != null) {
                    Text(err.orEmpty(), color = Coral500, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val id = (initial?.planId ?: planId).trim()
                val price = priceText.toDoubleOrNull()
                val days = daysText.toLongOrNull()
                val fairUse = fairUseText.toLongOrNull() ?: 200L
                when {
                    id.length < 2 -> err = "Enter a valid Plan ID."
                    name.trim().length < 2 -> err = "Enter a plan name."
                    price == null || price < 1.0 -> err = "Enter a valid INR price."
                    days == null || days < 1L -> err = "Enter valid duration days."
                    else -> onSave(
                        id,
                        name.trim(),
                        tier,
                        price,
                        days,
                        badge.trim(),
                        desc.trim(),
                        benefitsText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                        fairUse,
                        active
                    )
                }
            }) { Text("Save Plan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
