package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.signOut
import com.example.core.AppLanguage
import com.example.core.LanguageSelectorCard
import com.example.core.LearningLanguage
import com.example.core.LearningLanguageSelectorCard
import com.example.core.ReminderScheduler
import com.example.data.model.AppConfig
import com.example.data.model.UserProfile
import com.example.monetization.AdManager
import com.example.monetization.BillingManager
import com.example.monetization.PRODUCT_MONTHLY
import com.example.monetization.PRODUCT_YEARLY
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayDialog
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayLavenderPastel
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClaySkyPastel
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold500
import com.example.ui.theme.Rose500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal500
import com.example.ui.theme.claySurface
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SubscriptionPlansScreen(
    viewModel: SpeakMateViewModel,
    billingManager: BillingManager,
    adManager: AdManager,
    modifier: Modifier = Modifier,
    isPaywallMode: Boolean = false,
    onSignOut: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null
) {
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val plansState by viewModel.subscriptionPlansState.collectAsStateWithLifecycle()
    val mySubState by viewModel.mySubscriptionState.collectAsStateWithLifecycle()
    val myTxnsState by viewModel.myPaymentTransactionsState.collectAsStateWithLifecycle()
    val myOrdersState by viewModel.myPaymentOrdersState.collectAsStateWithLifecycle()
    val paymentFlowState by viewModel.paymentFlowState.collectAsStateWithLifecycle()
    val trialEligibility by viewModel.trialEligibilityState.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success<UserProfile?>)?.data ?: UserProfile()
    val mySub = (mySubState as? UiState.Success)?.data
    val myTxns = (myTxnsState as? UiState.Success)?.data.orEmpty()
    val myOrders = (myOrdersState as? UiState.Success)?.data.orEmpty()
    val isEffectivePremium = viewModel.isEffectivePremiumActive(profile)

    val isPaymentInProgress = paymentFlowState is com.example.ui.viewmodel.PaymentFlowState.CreatingOrder ||
        paymentFlowState is com.example.ui.viewmodel.PaymentFlowState.AwaitingPayment ||
        paymentFlowState is com.example.ui.viewmodel.PaymentFlowState.Verifying

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            if (onBack != null) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("plans_back_to_paywall_button")
                ) {
                    Text(stringResource(R.string.action_back_overview))
                }
            }
            Text(
                if (isPaywallMode) stringResource(R.string.plans_choose_title) else stringResource(R.string.title_plans_billing),
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                if (isPaywallMode) {
                    stringResource(R.string.plans_paywall_subtitle)
                } else {
                    stringResource(R.string.plans_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Active checkout / QR / verification / success / failure flow card
        if (paymentFlowState !is com.example.ui.viewmodel.PaymentFlowState.Idle) {
            item {
                FamGatewayPaymentFlowCard(
                    flowState = paymentFlowState,
                    onVerifyNow = { orderId -> viewModel.verifyActiveOrderNow(orderId) },
                    onCancel = { viewModel.cancelPaymentFlow() },
                    onDone = { viewModel.cancelPaymentFlow() }
                )
            }
        }

        // Current status & expiry banner
        item {
            SubscriptionStatusBannerCard(
                profile = profile,
                subscription = mySub,
                onRefresh = { viewModel.refreshSubscriptionStatus() }
            )
        }

        // Live active Premium plans from Firestore
        when (val ps = plansState) {
            UiState.Loading -> {
                item { PlansLoadingRow() }
            }
            is UiState.Error -> {
                item {
                    PlansUnavailableCard(stringResource(R.string.plans_load_error, ps.message))
                }
            }
            is UiState.Success -> {
                val allPublished = ps.data.filter { it.isPublished }
                val hasTrialPlan = allPublished.any { it.isTrialPlan }
                val trialUsedInFirestore = mySub?.trialUsed == true || trialEligibility.trialUsed
                val paymentsEnabled = com.example.data.remote.FamGatewayApiClient.isPaymentsEnabled()
                val showTrialCard = !isEffectivePremium && !trialUsedInFirestore && (
                    (trialEligibility.loaded && trialEligibility.eligible) ||
                        (!paymentsEnabled && trialEligibility.ineligibilityReason == "sync_unavailable")
                    )
                val visiblePlans = allPublished.filter { plan ->
                    if (plan.isTrialPlan) showTrialCard else true
                }
                if (hasTrialPlan && !isEffectivePremium && (trialUsedInFirestore || (trialEligibility.loaded && !trialEligibility.eligible && !showTrialCard))) {
                    item {
                        val reason = if (trialUsedInFirestore) "trial_already_used" else trialEligibility.ineligibilityReason
                        TrialEligibilityNoteCard(reason = reason)
                    }
                }
                if (allPublished.isEmpty() || visiblePlans.isEmpty()) {
                    item {
                        PlansUnavailableCard(stringResource(R.string.plans_none_published))
                    }
                } else {
                    items(visiblePlans, key = { it.planId.ifBlank { it.id } }) { plan ->
                        val isCurrent = isEffectivePremium && (mySub?.planId ?: profile.activePlanId) == plan.planId.ifBlank { plan.id }
                        val canBuyPlan = !plan.isTrialPlan || (trialEligibility.loaded && trialEligibility.eligible && !trialUsedInFirestore)
                        ActivePlanCard(
                            plan = plan,
                            isCurrentPlan = isCurrent,
                            isBusy = isPaymentInProgress,
                            purchaseEnabled = canBuyPlan,
                            onSubscribe = { chosen -> viewModel.startUpiPurchase(chosen) }
                        )
                    }
                }
            }
        }

        // Included benefits across all paid plans
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.plans_included_title), style = MaterialTheme.typography.titleMedium)
                    PlanIncludedRow(stringResource(R.string.plans_included_1))
                    PlanIncludedRow(stringResource(R.string.plans_included_2))
                    PlanIncludedRow(stringResource(R.string.plans_included_3))
                    PlanIncludedRow(stringResource(R.string.plans_included_4))
                    PlanIncludedRow(stringResource(R.string.plans_included_5))
                    PlanIncludedRow(stringResource(R.string.plans_included_6))
                    PlanIncludedRow(stringResource(R.string.plans_included_7))
                }
            }
        }

        // Security & Refund Transparency
        item {
            PaymentSecurityNoteCard()
        }

        // Payment History
        item {
            PaymentHistorySection(
                transactions = myTxns,
                orders = myOrders,
                onVerifyPendingOrder = { orderId -> viewModel.verifyActiveOrderNow(orderId) }
            )
        }

        if (isPaywallMode && onSignOut != null) {
            item {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().testTag("paywall_sign_out_button")
                ) {
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        }
    }
}

@Composable
private fun PlanIncludedRow(feature: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Teal500, modifier = Modifier.size(16.dp))
        Text(feature, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    viewModel: SpeakMateViewModel,
    onOpenSubscription: () -> Unit,
    onOpenAdmin: () -> Unit,
    modifier: Modifier = Modifier,
    selectedLanguage: AppLanguage? = null,
    onCheckForUpdates: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isPrimaryAdmin by viewModel.isPrimaryAdmin.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success<UserProfile?>)?.data ?: UserProfile()

    var usernameInput by remember(profile.username) { mutableStateOf(profile.username) }
    var speedSlider by remember(prefs.speechSpeed) { mutableFloatStateOf(prefs.speechSpeed) }
    var reportCategory by remember { mutableStateOf("Speaking / Audio") }
    var reportDesc by remember { mutableStateOf("") }
    var exportedText by remember { mutableStateOf<String?>(null) }
    var debugUsageReport by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                viewModel.updateSettingsProfile(photoUri = uri.toString())
            }
        }
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ReminderScheduler.scheduleDailyReminder(
                context,
                profile.reminderHour.toInt(),
                profile.reminderMinute.toInt()
            )
            viewModel.updateSettingsProfile(reminderEnabled = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(stringResource(R.string.title_profile_settings), style = MaterialTheme.typography.headlineMedium)
        }

        // App & AI Explanation Language Selector (English / বাংলা / हिन्दी)
        item {
            val resolvedLanguage = selectedLanguage
                ?: if (prefs.appLanguage.isNotBlank()) AppLanguage.fromCode(prefs.appLanguage) else AppLanguage.ENGLISH
            LanguageSelectorCard(
                selectedLanguage = resolvedLanguage,
                onSelectLanguage = { lang -> viewModel.setAppLanguage(lang) }
            )
        }

        // Independent Target Learning Language Selector (English / हिन्दी)
        item {
            val resolvedLearningLanguage = LearningLanguage.fromCode(prefs.learningLanguage)
            LearningLanguageSelectorCard(
                selectedLearningLanguage = resolvedLearningLanguage,
                onSelectLearningLanguage = { lang -> viewModel.setLearningLanguage(lang) }
            )
        }

        // Profile Photo + Username + Level
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 26.dp, shadowElevation = 10.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .claySurface(
                                    containerColor = ClayMintPastel,
                                    cornerRadius = 34.dp,
                                    shadowElevation = 7.dp
                                )
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (profile.photoUri.isNotBlank()) {
                                AsyncImage(
                                    model = profile.photoUri,
                                    contentDescription = "Profile photo",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(profile.username.take(1).uppercase(), style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = usernameInput,
                                onValueChange = { usernameInput = it },
                                label = { Text(stringResource(R.string.settings_display_name)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClayButton(
                            text = stringResource(R.string.action_save_profile),
                            height = 46.dp,
                            onClick = { viewModel.updateSettingsProfile(username = usernameInput) },
                            modifier = Modifier.weight(1f)
                        )
                        ClayButton(
                            text = if (viewModel.isEffectivePremiumActive(profile)) stringResource(R.string.action_manage_plan) else stringResource(R.string.action_view_plans),
                            containerColor = Gold500,
                            contentColor = Sapphire950,
                            height = 46.dp,
                            onClick = onOpenSubscription,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(stringResource(R.string.settings_cefr_level), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("A1", "A2", "B1", "B2", "C1", "C2").forEach { lvl ->
                            ClayChip(
                                label = lvl,
                                selected = profile.cefrLevel == lvl,
                                onClick = { viewModel.updateSettingsProfile(cefrLevel = lvl) }
                            )
                        }
                    }
                }
            }
        }

        // Daily Reminder Notification
        item {
            val formattedMin = profile.reminderMinute.toString().padStart(2, '0')
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Teal500)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(stringResource(R.string.settings_daily_reminder), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.settings_daily_alert_at, profile.reminderHour.toInt(), formattedMin),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Switch(
                            checked = profile.reminderEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        ReminderScheduler.scheduleDailyReminder(context, profile.reminderHour.toInt(), profile.reminderMinute.toInt())
                                        viewModel.updateSettingsProfile(reminderEnabled = true)
                                    }
                                } else {
                                    ReminderScheduler.cancelReminder(context)
                                    viewModel.updateSettingsProfile(reminderEnabled = false)
                                }
                            }
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple(8, 0, "8:00 AM"),
                            Triple(13, 0, "1:00 PM"),
                            Triple(19, 0, "7:00 PM"),
                            Triple(20, 0, "8:00 PM"),
                            Triple(21, 30, "9:30 PM")
                        ).forEach { (hr, min, label) ->
                            val selected = profile.reminderHour.toInt() == hr && profile.reminderMinute.toInt() == min
                            ClayChip(
                                label = label,
                                selected = selected,
                                onClick = {
                                    viewModel.updateSettingsProfile(
                                        reminderEnabled = true,
                                        reminderHour = hr,
                                        reminderMinute = min
                                    )
                                    ReminderScheduler.scheduleDailyReminder(context, hr, min)
                                }
                            )
                        }
                    }
                    ClayButton(
                        text = stringResource(R.string.settings_send_sample_notif),
                        containerColor = Sapphire800,
                        height = 46.dp,
                        onClick = { ReminderScheduler.sendTestNotification(context) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Theme & Audio Settings
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.settings_appearance_audio), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "SYSTEM" to stringResource(R.string.settings_theme_system),
                            "LIGHT" to stringResource(R.string.settings_theme_light),
                            "DARK" to stringResource(R.string.settings_theme_dark)
                        ).forEach { (mode, label) ->
                            ClayChip(
                                label = label,
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.setThemePreference(mode, prefs.dynamicColors) }
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.settings_dynamic_colors), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = prefs.dynamicColors,
                            onCheckedChange = { viewModel.setThemePreference(prefs.themeMode, it) }
                        )
                    }
                    Text(stringResource(R.string.settings_tts_speed, String.format("%.2fx", speedSlider)), style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = speedSlider,
                        onValueChange = { speedSlider = it },
                        onValueChangeFinished = { viewModel.updateVoicePreferences(prefs.preferredVoiceName, speedSlider) },
                        valueRange = 0.6f..1.5f
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.settings_startup_sound), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = prefs.startupSoundEnabled,
                            onCheckedChange = { viewModel.setStartupSoundEnabled(it) }
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.settings_leaderboard_opt_in), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = profile.leaderboardOptIn,
                            onCheckedChange = { viewModel.updateSettingsProfile(leaderboardOptIn = it) }
                        )
                    }
                }
            }
        }

        // Admin Panel Entry (visible only for verified admin)
        if (isAdmin) {
            item {
                ClayCard(
                    containerColor = ClayLavenderPastel,
                    cornerRadius = 26.dp,
                    shadowElevation = 11.dp,
                    onClick = onOpenAdmin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_admin_dashboard_card")
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ClayIconOrb(
                            icon = Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            accentColor = Teal500,
                            size = 48.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                if (isPrimaryAdmin) stringResource(R.string.title_admin_dashboard) else stringResource(R.string.settings_staff_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Sapphire950
                            )
                            Text(
                                if (isPrimaryAdmin) {
                                    stringResource(R.string.settings_admin_card_desc)
                                } else {
                                    stringResource(R.string.settings_staff_card_desc)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Sapphire900
                            )
                        }
                    }
                }
            }
        }

        // Report Problem
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, tint = Coral500)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_report_title), style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = reportCategory,
                        onValueChange = { reportCategory = it },
                        label = { Text(stringResource(R.string.settings_report_category)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reportDesc,
                        onValueChange = { reportDesc = it },
                        label = { Text(stringResource(R.string.settings_report_desc)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ClayButton(
                        text = stringResource(R.string.action_submit_report),
                        enabled = reportDesc.isNotBlank(),
                        height = 48.dp,
                        onClick = {
                            viewModel.reportProblem(reportCategory, reportDesc)
                            reportDesc = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Data Export, Sign Out & Delete Account
        item {
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.settings_account_privacy), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.settings_installed_version, com.example.BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onCheckForUpdates != null) {
                        ClayButton(
                            text = stringResource(R.string.settings_check_updates),
                            icon = Icons.Default.Refresh,
                            containerColor = Teal500,
                            contentColor = Color.White,
                            onClick = onCheckForUpdates,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("check_for_updates_button")
                        )
                    }
                    ClayButton(
                        text = stringResource(R.string.settings_export_data),
                        icon = Icons.Default.Download,
                        containerColor = Sapphire800,
                        onClick = { viewModel.exportMyData { exportedText = it } },
                        modifier = Modifier.fillMaxWidth()
                    )
                    ClayButton(
                        text = stringResource(R.string.action_sign_out),
                        icon = Icons.AutoMirrored.Filled.Logout,
                        containerColor = Gold500,
                        contentColor = Sapphire950,
                        onClick = {
                            signOut(credentialManager = credentialManager, scope = scope)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    )
                    ClayButton(
                        text = stringResource(R.string.settings_delete_account),
                        icon = Icons.Default.DeleteForever,
                        containerColor = Rose500,
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (com.example.BuildConfig.DEBUG) {
                        ClayButton(
                            text = "Debug: Firestore Usage Report",
                            icon = Icons.Default.Info,
                            containerColor = Teal500,
                            onClick = { debugUsageReport = viewModel.getFirestoreUsageReportText() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("debug_firestore_usage_button")
                        )
                    }
                }
            }
        }
    }

    if (debugUsageReport != null && com.example.BuildConfig.DEBUG) {
        ClayDialog(
            onDismissRequest = { debugUsageReport = null },
            title = "Firestore Usage (DEBUG)",
            confirmButton = {
                TextButton(onClick = { debugUsageReport = null }) { Text("Close") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.resetFirestoreUsageReport()
                    debugUsageReport = viewModel.getFirestoreUsageReportText()
                }) { Text("Reset") }
            }
        ) {
            Text(
                text = debugUsageReport.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        }
    }

    if (exportedText != null) {
        ClayDialog(
            onDismissRequest = { exportedText = null },
            title = stringResource(R.string.settings_export_dialog_title),
            confirmButton = {
                TextButton(onClick = { exportedText = null }) { Text(stringResource(R.string.action_close)) }
            }
        ) {
            Text(exportedText.orEmpty(), style = MaterialTheme.typography.bodyMedium)
        }
    }

    if (showDeleteConfirm) {
        ClayDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = stringResource(R.string.settings_delete_dialog_title),
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteAllMyAccountData {
                        signOut(credentialManager = credentialManager, scope = scope)
                    }
                }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            Text(
                stringResource(R.string.settings_delete_dialog_body),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
