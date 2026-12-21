package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AdminAccount
import com.example.data.model.Announcement
import com.example.data.model.AppConfig
import com.example.data.model.CustomGrammar
import com.example.data.model.CustomLesson
import com.example.data.model.CustomVocabulary
import com.example.data.model.ReportedProblem
import com.example.data.model.UserProfile
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayButterPastel
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayChip
import com.example.ui.theme.ClayDialog
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayLavenderPastel
import com.example.ui.theme.ClayMintPastel
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.ClaySkyPastel
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Rose500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.Sapphire900
import com.example.ui.theme.Sapphire950
import com.example.ui.theme.Teal400
import com.example.ui.theme.Teal500
import com.example.ui.theme.claySurface
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun AdminDashboardScreen(
    viewModel: SpeakMateViewModel,
    modifier: Modifier = Modifier
) {
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isPrimaryAdmin by viewModel.isPrimaryAdmin.collectAsStateWithLifecycle()
    if (!isAdmin) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ClayCard(
                containerColor = ClayPeachPastel,
                cornerRadius = 28.dp,
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ClayIconOrb(
                        icon = Icons.Default.Security,
                        contentDescription = null,
                        accentColor = Rose500,
                        size = 56.dp
                    )
                    Text("Admin or Staff Access Required", style = MaterialTheme.typography.titleLarge, color = Sapphire950)
                    Text(
                        "Only authorized SpeakMate AI administrators or staff can open the Control Center.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Sapphire900
                    )
                }
            }
        }
        return
    }

    androidx.compose.runtime.DisposableEffect(isAdmin) {
        if (isAdmin) viewModel.onEnterAdminPanel()
        onDispose {
            if (isAdmin) viewModel.onExitAdminPanel()
        }
    }

    val users by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val reports by viewModel.adminReportsState.collectAsStateWithLifecycle()
    val adminAccounts by viewModel.adminAccountsState.collectAsStateWithLifecycle()
    val adminError by viewModel.adminError.collectAsStateWithLifecycle()
    val adminRefreshing by viewModel.adminRefreshing.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val customLessonsState by viewModel.customLessonsState.collectAsStateWithLifecycle()
    val customVocabState by viewModel.customVocabState.collectAsStateWithLifecycle()
    val customGrammarState by viewModel.customGrammarState.collectAsStateWithLifecycle()
    val appConfigState by viewModel.appConfigState.collectAsStateWithLifecycle()
    val plansState by viewModel.subscriptionPlansState.collectAsStateWithLifecycle()
    val adminSubscriptions by viewModel.adminSubscriptionsState.collectAsStateWithLifecycle()
    val adminOrders by viewModel.adminPaymentOrdersState.collectAsStateWithLifecycle()
    val adminTransactions by viewModel.adminPaymentTransactionsState.collectAsStateWithLifecycle()

    val announcements = (announcementsState as? UiState.Success<List<Announcement>>)?.data.orEmpty()
    val customLessons = (customLessonsState as? UiState.Success<List<CustomLesson>>)?.data.orEmpty()
    val customVocab = (customVocabState as? UiState.Success<List<CustomVocabulary>>)?.data.orEmpty()
    val customGrammar = (customGrammarState as? UiState.Success<List<CustomGrammar>>)?.data.orEmpty()
    val config = (appConfigState as? UiState.Success<AppConfig?>)?.data ?: AppConfig()
    val plans = (plansState as? UiState.Success)?.data.orEmpty()

    var tabIndex by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        // Live Admin / Staff Status & Sync Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClayPillBadge(
                    text = when {
                        config.maintenanceMode -> "MAINTENANCE"
                        isPrimaryAdmin -> "ADMIN LIVE"
                        else -> "STAFF LIVE"
                    },
                    accentColor = if (config.maintenanceMode) Coral500 else Emerald500,
                    containerColor = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = "${users.size} learners • ${reports.count { it.status != "RESOLVED" }} open",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .claySurface(
                        containerColor = MaterialTheme.colorScheme.surface,
                        cornerRadius = 50.dp,
                        shadowElevation = 6.dp
                    )
                    .clickable(enabled = !adminRefreshing) { viewModel.refreshAdminData() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("admin_refresh_button")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (adminRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Teal500)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync admin data", tint = Teal500, modifier = Modifier.size(16.dp))
                    }
                    Text("Sync", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (adminError != null) {
            ClayCard(
                containerColor = ClayPeachPastel,
                cornerRadius = 20.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Rose500, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = adminError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Sapphire950,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.clearAdminError() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss error", tint = Sapphire900, modifier = Modifier.size(16.dp))
                    }
                }
            }
        } else if (actionFeedback != null) {
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 20.dp,
                shadowElevation = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald500, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = actionFeedback.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Sapphire950,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.clearFeedback() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss status", tint = Sapphire900, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .claySurface(
                    containerColor = MaterialTheme.colorScheme.surface,
                    cornerRadius = 24.dp,
                    shadowElevation = 9.dp
                )
        ) {
            ScrollableTabRow(
                selectedTabIndex = tabIndex,
                edgePadding = 8.dp,
                containerColor = Color.Transparent,
                divider = {}
            ) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("Overview") },
                    icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("admin_tab_overview")
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("Users (${users.size})") },
                    icon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("admin_tab_users")
                )
                Tab(
                    selected = tabIndex == 2,
                    onClick = { tabIndex = 2 },
                    text = { Text("Content") },
                    icon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("admin_tab_content")
                )
                Tab(
                    selected = tabIndex == 3,
                    onClick = { tabIndex = 3 },
                    text = { Text("Reports (${reports.count { it.status != "RESOLVED" }})") },
                    icon = { Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("admin_tab_reports")
                )
                Tab(
                    selected = tabIndex == 4,
                    onClick = { tabIndex = 4 },
                    text = { Text("Controls") },
                    icon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("admin_tab_controls")
                )
                Tab(
                    selected = tabIndex == 5,
                    onClick = { tabIndex = 5 },
                    text = { Text("Plans & Pay") },
                    icon = { Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("admin_tab_subscriptions")
                )
            }
        }

        when (tabIndex) {
            0 -> AdminOverviewTab(
                users = users,
                reports = reports,
                announcements = announcements,
                customLessons = customLessons,
                customVocab = customVocab,
                customGrammar = customGrammar,
                adminAccounts = adminAccounts,
                config = config,
                isPrimaryAdmin = isPrimaryAdmin,
                onSaveConfig = { viewModel.adminSaveConfig(it) },
                onJumpTab = { tabIndex = it }
            )

            1 -> AdminUsersTab(
                users = users,
                adminAccounts = adminAccounts,
                currentAdminUid = viewModel.currentUserId,
                isPrimaryAdmin = isPrimaryAdmin,
                onUpdateUser = { uid, prem, tier, cefr, xp, streak, susp, reason ->
                    viewModel.adminUpdateUser(uid, prem, tier, cefr, xp, streak, susp, reason)
                },
                onChangeSubscription = { uid, tier -> viewModel.adminChangeSubscriptionStatus(uid, tier) },
                onSetBanStatus = { uid, banned, reason -> viewModel.adminSetUserBanStatus(uid, banned, reason) },
                onResetProgress = { uid -> viewModel.adminResetUserProgress(uid) },
                onDeleteUser = { uid -> viewModel.adminDeleteUserAccount(uid) },
                onPromoteAsStaff = { uid, label -> viewModel.adminPromoteAsStaff(uid, label) },
                onDispromoteStaff = { uid -> viewModel.adminDispromoteStaff(uid) }
            )

            2 -> AdminContentTab(
                announcements = announcements,
                customLessons = customLessons,
                customVocab = customVocab,
                customGrammar = customGrammar,
                viewModel = viewModel
            )

            3 -> AdminReportsTab(
                reports = reports,
                users = users,
                onUpdateStatus = { id, status -> viewModel.adminResolveReport(id, status) },
                onDeleteReport = { id -> viewModel.adminDeleteReport(id) }
            )

            4 -> AdminControlsTab(
                config = config,
                isPrimaryAdmin = isPrimaryAdmin,
                onSaveConfig = { viewModel.adminSaveConfig(it) }
            )

            else -> AdminSubscriptionsTab(
                plans = plans,
                subscriptions = adminSubscriptions,
                orders = adminOrders,
                transactions = adminTransactions,
                users = users,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun AdminOverviewTab(
    users: List<UserProfile>,
    reports: List<ReportedProblem>,
    announcements: List<Announcement>,
    customLessons: List<CustomLesson>,
    customVocab: List<CustomVocabulary>,
    customGrammar: List<CustomGrammar>,
    adminAccounts: List<AdminAccount>,
    config: AppConfig,
    isPrimaryAdmin: Boolean,
    onSaveConfig: (AppConfig) -> Unit,
    onJumpTab: (Int) -> Unit
) {
    val premiumCount = users.count { it.premiumActive }
    val suspendedCount = users.count { it.accountSuspended }
    val openReports = reports.count { it.status != "RESOLVED" }
    val totalContent = customLessons.size + customVocab.size + customGrammar.size
    val totalXp = users.sumOf { it.xp }

    val activeModulesCount = listOf(
        config.tutorEnabled,
        config.fluencyXRayEnabled,
        config.courseEnabled,
        config.grammarEnabled,
        config.vocabularyEnabled,
        config.readingLabEnabled,
        config.lessonGeneratorEnabled,
        config.aiTeacherEnabled,
        config.assessmentsEnabled,
        config.leaderboardEnabled,
        config.subscriptionsEnabled
    ).count { it }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Command Header (3D Clay Command Pod)
        item {
            ClayCard(
                containerColor = Sapphire900,
                cornerRadius = 28.dp,
                shadowElevation = 13.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Sapphire950, Sapphire800)))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isPrimaryAdmin) "SpeakMate Command Center" else "SpeakMate Staff Moderation",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "$activeModulesCount/11 modules active • Coach: ${config.defaultCoachStyle}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        ClayPillBadge(
                            text = if (config.maintenanceMode) "MAINTENANCE" else "LIVE",
                            accentColor = if (config.maintenanceMode) Coral500 else Emerald500,
                            containerColor = Sapphire800
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isPrimaryAdmin) {
                            ClayButton(
                                text = if (config.maintenanceMode) "Resume App" else "Maintenance",
                                icon = if (config.maintenanceMode) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                containerColor = if (config.maintenanceMode) Emerald500 else Sapphire700Color,
                                onClick = { onSaveConfig(config.copy(maintenanceMode = !config.maintenanceMode)) },
                                height = 46.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_maintenance_toggle")
                            )
                        } else {
                            ClayPillBadge(
                                text = "Staff Mode • Admin Lock",
                                icon = Icons.Default.Shield,
                                accentColor = Gold400,
                                containerColor = Sapphire800,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        ClayButton(
                            text = if (isPrimaryAdmin) "All Controls" else "View Controls",
                            icon = Icons.Default.Tune,
                            containerColor = Teal500,
                            onClick = { onJumpTab(4) },
                            height = 46.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClayPillBadge(
                            text = "Broadcast Alert",
                            accentColor = Gold400,
                            icon = Icons.Default.Campaign,
                            containerColor = Sapphire800,
                            onClick = { onJumpTab(2) },
                            modifier = Modifier.weight(1f)
                        )
                        ClayPillBadge(
                            text = if (openReports > 0) "$openReports Open Tickets" else "Inbox Clear",
                            accentColor = if (openReports > 0) Coral500 else Emerald500,
                            icon = Icons.Default.ReportProblem,
                            containerColor = Sapphire800,
                            onClick = { onJumpTab(3) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // KPI Cards Grid (Sculpted Clay Pastels)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiCard(
                        title = "Total Learners",
                        value = "${users.size}",
                        subtitle = "$premiumCount Premium",
                        icon = Icons.Default.People,
                        accent = Teal500,
                        containerColor = ClayMintPastel,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onJumpTab(1) }
                    )
                    AdminKpiCard(
                        title = "Open Reports",
                        value = "$openReports",
                        subtitle = "${reports.size} total tickets",
                        icon = Icons.Default.ReportProblem,
                        accent = if (openReports > 0) Coral500 else Emerald500,
                        containerColor = ClayPeachPastel,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onJumpTab(3) }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiCard(
                        title = "Published Content",
                        value = "$totalContent",
                        subtitle = "${announcements.count { it.active }} active alerts",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        accent = Color(0xFF6366F1),
                        containerColor = ClayLavenderPastel,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onJumpTab(2) }
                    )
                    AdminKpiCard(
                        title = "Platform XP & Trust",
                        value = "$totalXp",
                        subtitle = "$suspendedCount banned • ${adminAccounts.size} staff",
                        icon = Icons.Default.Shield,
                        accent = Gold500,
                        containerColor = ClayButterPastel,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onJumpTab(1) }
                    )
                }
            }
        }

        // Instant Whole-App Module Switchboard
        item {
            ClayCard(
                containerColor = MaterialTheme.colorScheme.surface,
                cornerRadius = 26.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Live Whole-App Switchboard",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isPrimaryAdmin) {
                            ClayPillBadge(
                                text = "Primary Admin Only",
                                accentColor = Gold500,
                                containerColor = ClayButterPastel
                            )
                        }
                    }
                    Text(
                        if (isPrimaryAdmin) {
                            "Toggle any learning module, AI engine, voice mode, or monetization switch in real time across all users."
                        } else {
                            "Read-only module status. Only the Primary Admin can change global app switches."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    AdminFeatureSwitchRow("AI Speaking Tutor", Icons.Default.RecordVoiceOver, config.tutorEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(tutorEnabled = it))
                    }
                    AdminFeatureSwitchRow("60s Fluency X-Ray", Icons.Default.GraphicEq, config.fluencyXRayEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(fluencyXRayEnabled = it))
                    }
                    AdminFeatureSwitchRow("120+ English Course", Icons.AutoMirrored.Filled.MenuBook, config.courseEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(courseEnabled = it))
                    }
                    AdminFeatureSwitchRow("Grammar Master", Icons.Default.Spellcheck, config.grammarEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(grammarEnabled = it))
                    }
                    AdminFeatureSwitchRow("Vocabulary Builder", Icons.Default.Translate, config.vocabularyEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(vocabularyEnabled = it))
                    }
                    AdminFeatureSwitchRow("Reading Lab", Icons.Default.Headphones, config.readingLabEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(readingLabEnabled = it))
                    }
                    AdminFeatureSwitchRow("AI Lesson Generator", Icons.Default.AutoAwesome, config.lessonGeneratorEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(lessonGeneratorEnabled = it))
                    }
                    AdminFeatureSwitchRow("AI Teacher & Grammar AI", Icons.Default.Psychology, config.aiTeacherEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(aiTeacherEnabled = it))
                    }
                    AdminFeatureSwitchRow("Assessments & Quizzes", Icons.Default.Quiz, config.assessmentsEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(assessmentsEnabled = it))
                    }
                    AdminFeatureSwitchRow("Gemini Neural AI Voice", Icons.Default.NotificationsActive, config.aiVoiceEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(aiVoiceEnabled = it))
                    }
                    AdminFeatureSwitchRow("Public Leaderboard", Icons.Default.Leaderboard, config.leaderboardEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(leaderboardEnabled = it))
                    }
                    AdminFeatureSwitchRow("Subscriptions & Upgrades", Icons.Default.WorkspacePremium, config.subscriptionsEnabled, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(subscriptionsEnabled = it))
                    }
                    AdminFeatureSwitchRow("Free-Tier Ads", Icons.Default.Bolt, config.adsEnabledForFree, enabled = isPrimaryAdmin) {
                        onSaveConfig(config.copy(adsEnabledForFree = it))
                    }
                }
            }
        }
    }
}

private val Sapphire700Color = Color(0xFF2E548A)

@Composable
private fun AdminKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    ClayCard(
        modifier = modifier,
        containerColor = containerColor,
        cornerRadius = 24.dp,
        shadowElevation = 9.dp
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = Sapphire900, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                ClayIconOrb(
                    icon = icon,
                    contentDescription = null,
                    accentColor = accent,
                    size = 34.dp
                )
            }
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Sapphire950)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Sapphire800, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AdminFeatureSwitchRow(
    label: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            ClayIconOrb(
                icon = icon,
                contentDescription = null,
                accentColor = if (checked) Teal500 else Coral500,
                size = 32.dp
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (checked) "Active for learners" else "Paused by Admin",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (checked) Emerald500 else Coral500
                )
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { if (enabled) onCheckedChange(it) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUsersTab(
    users: List<UserProfile>,
    adminAccounts: List<AdminAccount>,
    currentAdminUid: String,
    isPrimaryAdmin: Boolean,
    onUpdateUser: (String, Boolean, String, String, Long, Long, Boolean, String) -> Unit,
    onChangeSubscription: (String, String) -> Unit,
    onSetBanStatus: (String, Boolean, String) -> Unit,
    onResetProgress: (String) -> Unit,
    onDeleteUser: (String) -> Unit,
    onPromoteAsStaff: (String, String) -> Unit,
    onDispromoteStaff: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") } // ALL, PRO_MONTHLY, PRO_YEARLY, FREE, BANNED, STAFF
    var editingUser by remember { mutableStateOf<UserProfile?>(null) }
    var banTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var confirmingDeleteUser by remember { mutableStateOf<UserProfile?>(null) }
    var newStaffInput by remember { mutableStateOf("") }
    var newStaffLabel by remember { mutableStateOf("") }

    val staffUids = remember(adminAccounts) { adminAccounts.map { it.userId }.toSet() }
    val nowMs = remember { System.currentTimeMillis() }
    fun isEffectivelyPro(u: UserProfile): Boolean {
        if (!u.premiumActive) return false
        val exp = u.subscriptionExpiresAt?.toDate()?.time
        return exp == null || exp > nowMs
    }
    val filteredUsers = remember(users, query, filter, staffUids) {
        users.filter { u ->
            val uid = u.userId.ifBlank { u.id }
            val isTargetPrimaryAdmin = u.role.equals("ADMIN", ignoreCase = true)
            val isTargetStaff = !isTargetPrimaryAdmin && (uid in staffUids || u.role.equals("STAFF", ignoreCase = true))
            val isPro = isEffectivelyPro(u)
            val qMatch = query.isBlank() ||
                u.username.contains(query, ignoreCase = true) ||
                u.cefrLevel.contains(query, ignoreCase = true) ||
                u.subscriptionTier.contains(query, ignoreCase = true) ||
                u.role.contains(query, ignoreCase = true)
            val fMatch = when (filter) {
                "PRO_WEEKLY" -> isPro && u.subscriptionTier == "PREMIUM_WEEKLY"
                "PRO_MONTHLY" -> isPro && u.subscriptionTier == "PREMIUM_MONTHLY"
                "PRO_YEARLY" -> isPro && u.subscriptionTier == "PREMIUM_YEARLY"
                "FREE" -> !isPro || u.subscriptionTier == "FREE"
                "BANNED" -> u.accountSuspended
                "STAFF" -> isTargetStaff
                else -> true
            }
            qMatch && fMatch
        }
    }

    val proWeeklyCount = users.count { isEffectivelyPro(it) && it.subscriptionTier == "PREMIUM_WEEKLY" }
    val proMonthlyCount = users.count { isEffectivelyPro(it) && it.subscriptionTier == "PREMIUM_MONTHLY" }
    val proYearlyCount = users.count { isEffectivelyPro(it) && it.subscriptionTier == "PREMIUM_YEARLY" }
    val bannedCount = users.count { it.accountSuspended }
    val staffCount = users.count { u ->
        val uid = u.userId.ifBlank { u.id }
        !u.role.equals("ADMIN", ignoreCase = true) && (uid in staffUids || u.role.equals("STAFF", ignoreCase = true))
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("Search learners by name, tier, or CEFR") },
                shape = RoundedCornerShape(22.dp),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_user_search_input")
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All (${users.size})",
                    "PRO_WEEKLY" to "Pro Weekly ($proWeeklyCount)",
                    "PRO_MONTHLY" to "Pro Monthly ($proMonthlyCount)",
                    "PRO_YEARLY" to "Pro Yearly ($proYearlyCount)",
                    "FREE" to "Free",
                    "BANNED" to "Banned ($bannedCount)",
                    "STAFF" to "Staff ($staffCount)"
                ).forEach { (key, label) ->
                    ClayChip(
                        label = label,
                        selected = filter == key,
                        accentColor = if (key == "BANNED") Rose500 else Teal500,
                        onClick = { filter = key }
                    )
                }
            }
        }

        // Staff Role Management (only Primary Admin can promote/dispromote Staff; Staff view is read-only)
        item {
            ClayCard(
                containerColor = ClayLavenderPastel,
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ClayIconOrb(icon = Icons.Default.Shield, contentDescription = null, accentColor = Teal500, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Staff Role Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sapphire950)
                    }
                    Text(
                        if (isPrimaryAdmin) {
                            "Primary Admin + ${adminAccounts.size} staff member(s). Staff can moderate learners and reports, but cannot modify Admin or other Staff."
                        } else {
                            "${adminAccounts.size} active staff member(s). Only the Primary Admin can promote or dispromote Staff."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Sapphire900
                    )
                    adminAccounts.forEach { staffAcc ->
                        val matchedUser = users.firstOrNull { (it.userId.ifBlank { it.id }) == staffAcc.userId }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(staffAcc.label.ifBlank { "Staff" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Sapphire950)
                                Text(
                                    matchedUser?.username ?: "Staff Moderator",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Sapphire800,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isPrimaryAdmin) {
                                IconButton(
                                    onClick = { onDispromoteStaff(staffAcc.userId) },
                                    modifier = Modifier.testTag("dispromote_staff_${staffAcc.userId.take(8)}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Dispromote as Staff", tint = Rose500)
                                }
                            } else {
                                ClayPillBadge(
                                    text = "STAFF",
                                    accentColor = Teal500,
                                    containerColor = ClayMintPastel
                                )
                            }
                        }
                    }
                    if (isPrimaryAdmin) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newStaffInput,
                                onValueChange = { newStaffInput = it },
                                label = { Text("Learner Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = newStaffLabel,
                                onValueChange = { newStaffLabel = it },
                                label = { Text("Staff Title") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        ClayButton(
                            text = "Promote as Staff",
                            icon = Icons.Default.Shield,
                            enabled = newStaffInput.isNotBlank(),
                            onClick = {
                                val raw = newStaffInput.trim()
                                val matchedByExactName = users.firstOrNull { it.username.equals(raw, ignoreCase = true) }
                                val matchedByPartialName = users.filter { it.username.contains(raw, ignoreCase = true) }
                                    .takeIf { it.size == 1 }?.firstOrNull()
                                val matchedByUid = users.firstOrNull { (it.userId.ifBlank { it.id }) == raw }
                                val resolved = matchedByExactName ?: matchedByPartialName ?: matchedByUid
                                val targetUid = resolved?.let { it.userId.ifBlank { it.id } } ?: raw
                                val targetLabel = newStaffLabel.ifBlank { resolved?.username ?: "Staff" }
                                onPromoteAsStaff(targetUid, targetLabel)
                                newStaffInput = ""
                                newStaffLabel = ""
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("promote_staff_button")
                        )
                    }
                }
            }
        }

        if (filteredUsers.isEmpty()) {
            item {
                ClayCard(Modifier.fillMaxWidth()) {
                    Text(
                        "No learners match your search/filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        }

        items(filteredUsers, key = { it.id.ifBlank { it.userId } }) { u ->
            val uid = u.userId.ifBlank { u.id }
            val isTargetPrimaryAdmin = u.role.equals("ADMIN", ignoreCase = true)
            val isTargetStaff = !isTargetPrimaryAdmin && (uid in staffUids || u.role.equals("STAFF", ignoreCase = true))
            val canModerateThisUser = isPrimaryAdmin || (!isTargetPrimaryAdmin && !isTargetStaff && uid != currentAdminUid)
            val isPro = isEffectivelyPro(u)
            val activeTier = if (!isPro) "FREE" else u.subscriptionTier
            val tierLabel = when (activeTier) {
                "PREMIUM_YEARLY" -> "PRO YEARLY"
                "PREMIUM_MONTHLY" -> "PRO MONTHLY"
                "PREMIUM_WEEKLY" -> "PRO WEEKLY"
                else -> "FREE PLAN"
            }
            ClayCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                containerColor = if (u.accountSuspended) ClayPeachPastel else MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .claySurface(
                                        containerColor = when {
                                            u.accountSuspended -> ClayPeachPastel
                                            u.premiumActive -> ClayButterPastel
                                            else -> ClayMintPastel
                                        },
                                        cornerRadius = 22.dp,
                                        shadowElevation = 6.dp
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    u.username.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = when {
                                        u.accountSuspended -> Rose500
                                        u.premiumActive -> Gold500
                                        else -> Teal500
                                    }
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(u.username, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    ClayPillBadge(
                                        text = tierLabel,
                                        accentColor = if (u.premiumActive) Gold500 else Sapphire800,
                                        containerColor = if (u.premiumActive) ClayButterPastel else ClaySkyPastel
                                    )
                                    if (isTargetPrimaryAdmin) {
                                        ClayPillBadge(text = "PRIMARY ADMIN", accentColor = Gold500, containerColor = ClayButterPastel)
                                    } else if (isTargetStaff) {
                                        ClayPillBadge(text = "STAFF", accentColor = Teal500, containerColor = ClayMintPastel)
                                    }
                                    if (uid == currentAdminUid) {
                                        ClayPillBadge(text = "You", accentColor = Emerald500, containerColor = ClayMintPastel)
                                    }
                                    if (u.accountSuspended) {
                                        ClayPillBadge(text = "BANNED", accentColor = Rose500, containerColor = ClayPeachPastel)
                                    }
                                }
                                Text(
                                    "Native: ${u.nativeLanguage} • ${if (u.onboardingDone) "Active learner" else "Onboarding"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        "CEFR ${u.cefrLevel} • ${u.xp} XP • ${u.streakDays}d streak • ${u.lessonsCompletedCount} lessons",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )

                    if (u.accountSuspended && u.suspensionReason.isNotBlank()) {
                        Text(
                            "Ban reason: ${u.suspensionReason}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Rose500
                        )
                    }

                    if (canModerateThisUser) {
                        // 1-Tap Subscription Status Switcher
                        Text("Change Subscription Status:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "FREE" to "Free",
                                "PREMIUM_WEEKLY" to "Pro Weekly",
                                "PREMIUM_MONTHLY" to "Pro Monthly",
                                "PREMIUM_YEARLY" to "Pro Yearly"
                            ).forEach { (tCode, tName) ->
                                ClayChip(
                                    label = tName,
                                    selected = activeTier == tCode,
                                    accentColor = if (tCode == "FREE") Sapphire800 else Gold500,
                                    icon = Icons.Default.WorkspacePremium,
                                    onClick = { onChangeSubscription(uid, tCode) },
                                    modifier = Modifier.testTag("sub_chip_${tCode.lowercase()}_${uid.take(8)}")
                                )
                            }
                        }

                        // Ban / Unban, Manage & Staff Role Actions
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ClayPillBadge(
                                text = if (u.accountSuspended) "Unban User" else "Ban User",
                                accentColor = if (u.accountSuspended) Emerald500 else Rose500,
                                containerColor = if (u.accountSuspended) ClayMintPastel else ClayPeachPastel,
                                icon = if (u.accountSuspended) Icons.Default.CheckCircle else Icons.Default.Block,
                                onClick = {
                                    if (u.accountSuspended) {
                                        onSetBanStatus(uid, false, "")
                                    } else {
                                        banTargetUser = u
                                    }
                                },
                                modifier = Modifier.testTag("ban_toggle_${uid.take(8)}")
                            )
                            ClayPillBadge(
                                text = "Manage All",
                                accentColor = Teal500,
                                icon = Icons.Default.Edit,
                                onClick = { editingUser = u },
                                modifier = Modifier.testTag("manage_user_${uid.take(8)}")
                            )
                            if (isPrimaryAdmin && !isTargetPrimaryAdmin && uid != currentAdminUid) {
                                ClayPillBadge(
                                    text = if (isTargetStaff) "Dispromote as Staff" else "Promote as Staff",
                                    accentColor = if (isTargetStaff) Coral500 else Teal500,
                                    containerColor = if (isTargetStaff) ClayPeachPastel else ClayMintPastel,
                                    icon = Icons.Default.Shield,
                                    onClick = {
                                        if (isTargetStaff) onDispromoteStaff(uid)
                                        else onPromoteAsStaff(uid, u.username)
                                    },
                                    modifier = Modifier.testTag("staff_toggle_${uid.take(8)}")
                                )
                            }
                            if (uid != currentAdminUid && !isTargetPrimaryAdmin) {
                                ClayPillBadge(
                                    text = "Delete",
                                    accentColor = Rose500,
                                    icon = Icons.Default.DeleteOutline,
                                    onClick = { confirmingDeleteUser = u },
                                    modifier = Modifier.testTag("delete_user_${uid.take(8)}")
                                )
                            }
                        }
                    } else {
                        ClayPillBadge(
                            text = "Protected Account • Primary Admin Only",
                            accentColor = Sapphire800,
                            containerColor = ClaySkyPastel,
                            icon = Icons.Default.Shield
                        )
                    }
                }
            }
        }
    }

    val target = editingUser
    if (target != null) {
        val targetUid = target.userId.ifBlank { target.id }
        val targetIsPrimaryAdmin = target.role.equals("ADMIN", ignoreCase = true)
        val targetIsStaff = !targetIsPrimaryAdmin && (targetUid in staffUids || target.role.equals("STAFF", ignoreCase = true))
        val targetAllowed = isPrimaryAdmin || (!targetIsPrimaryAdmin && !targetIsStaff && targetUid != currentAdminUid)
        if (!targetAllowed) {
            editingUser = null
        } else {
        var prem by remember(targetUid) { mutableStateOf(target.premiumActive) }
        var tier by remember(targetUid) { mutableStateOf(if (target.premiumActive) target.subscriptionTier else "FREE") }
        var cefr by remember(targetUid) { mutableStateOf(target.cefrLevel) }
        var xpInput by remember(targetUid) { mutableStateOf(target.xp.toString()) }
        var streakInput by remember(targetUid) { mutableStateOf(target.streakDays.toString()) }
        var banned by remember(targetUid) { mutableStateOf(target.accountSuspended) }
        var reason by remember(targetUid) { mutableStateOf(target.suspensionReason) }

        val banPresetReasons = listOf(
            "Policy Violation",
            "Spam / Abuse",
            "Quota / Payment Abuse",
            "Temporary Suspension"
        )

        ClayDialog(
            onDismissRequest = { editingUser = null },
            title = "Manage ${target.username}",
            confirmButton = {
                ClayButton(
                    text = "Save Changes",
                    height = 44.dp,
                    onClick = {
                        onUpdateUser(
                            targetUid,
                            prem,
                            tier,
                            cefr,
                            xpInput.toLongOrNull() ?: target.xp,
                            streakInput.toLongOrNull() ?: target.streakDays,
                            banned,
                            reason
                        )
                        editingUser = null
                    },
                    modifier = Modifier.testTag("manage_user_save_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { editingUser = null }) { Text("Cancel") }
            }
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Native: ${target.nativeLanguage} • ${target.lessonsCompletedCount} lessons completed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Premium Subscription", fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = prem,
                        onCheckedChange = {
                            prem = it
                            tier = if (it && tier == "FREE") "PREMIUM_MONTHLY" else if (!it) "FREE" else tier
                        }
                    )
                }

                Text("Subscription Status", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "FREE" to "Free Plan",
                        "PREMIUM_WEEKLY" to "Pro Weekly",
                        "PREMIUM_MONTHLY" to "Pro Monthly",
                        "PREMIUM_YEARLY" to "Pro Yearly"
                    ).forEach { (tCode, tName) ->
                        ClayChip(
                            label = tName,
                            selected = tier == tCode,
                            accentColor = if (tCode == "FREE") Sapphire800 else Gold500,
                            onClick = {
                                tier = tCode
                                prem = tCode != "FREE"
                            }
                        )
                    }
                }

                Text("CEFR Level", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A1", "A2", "B1", "B2", "C1", "C2").forEach { lvl ->
                        ClayChip(label = lvl, selected = cefr == lvl, onClick = { cefr = lvl })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = xpInput,
                        onValueChange = { xpInput = it },
                        label = { Text("XP") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = streakInput,
                        onValueChange = { streakInput = it },
                        label = { Text("Streak (d)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClayChip(
                        label = "+100 XP",
                        selected = false,
                        accentColor = Teal500,
                        onClick = { xpInput = ((xpInput.toLongOrNull() ?: 0L) + 100L).toString() }
                    )
                    ClayChip(
                        label = "+500 XP",
                        selected = false,
                        accentColor = Gold500,
                        onClick = { xpInput = ((xpInput.toLongOrNull() ?: 0L) + 500L).toString() }
                    )
                    ClayChip(
                        label = "+7d Streak",
                        selected = false,
                        accentColor = Coral500,
                        onClick = { streakInput = ((streakInput.toLongOrNull() ?: 0L) + 7L).toString() }
                    )
                }

                HorizontalDivider()

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = Rose500, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (banned) "User Banned" else "Ban / Suspend User",
                            fontWeight = FontWeight.SemiBold,
                            color = if (banned) Rose500 else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Switch(checked = banned, onCheckedChange = { banned = it })
                }
                if (banned) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        banPresetReasons.forEach { preset ->
                            ClayChip(
                                label = preset,
                                selected = reason == preset,
                                accentColor = Rose500,
                                onClick = { reason = preset }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Ban / Suspension Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider()

                if (isPrimaryAdmin && !targetIsPrimaryAdmin && targetUid != currentAdminUid) {
                    ClayButton(
                        text = if (targetIsStaff) "Dispromote as Staff" else "Promote as Staff",
                        icon = Icons.Default.Shield,
                        containerColor = if (targetIsStaff) Coral500 else Teal500,
                        height = 44.dp,
                        onClick = {
                            if (targetIsStaff) onDispromoteStaff(targetUid)
                            else onPromoteAsStaff(targetUid, target.username)
                            editingUser = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("toggle_staff_role_button")
                    )
                }

                ClayButton(
                    text = "Reset XP, Streak & Onboarding",
                    icon = Icons.Default.RestartAlt,
                    containerColor = Gold500,
                    height = 44.dp,
                    onClick = {
                        onResetProgress(targetUid)
                        editingUser = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (targetUid != currentAdminUid && !targetIsPrimaryAdmin) {
                    ClayButton(
                        text = "Delete User Account",
                        icon = Icons.Default.DeleteOutline,
                        containerColor = Rose500,
                        height = 44.dp,
                        onClick = {
                            editingUser = null
                            confirmingDeleteUser = target
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        }
    }

    val banTarget = banTargetUser
    if (banTarget != null) {
        val banUid = banTarget.userId.ifBlank { banTarget.id }
        val banPresetReasons = listOf(
            "Policy Violation",
            "Spam / Abuse",
            "Quota / Payment Abuse",
            "Temporary Suspension"
        )
        var banReason by remember(banUid) {
            mutableStateOf(banTarget.suspensionReason.ifBlank { "Policy Violation" })
        }
        ClayDialog(
            onDismissRequest = { banTargetUser = null },
            title = "Ban ${banTarget.username}?",
            containerColor = ClayPeachPastel,
            confirmButton = {
                ClayButton(
                    text = "Confirm Ban",
                    icon = Icons.Default.Block,
                    containerColor = Rose500,
                    height = 44.dp,
                    onClick = {
                        onSetBanStatus(banUid, true, banReason.trim().ifBlank { "Banned by administrator" })
                        banTargetUser = null
                    },
                    modifier = Modifier.testTag("confirm_ban_user_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { banTargetUser = null }) { Text("Cancel") }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Choose or enter a reason shown on ${banTarget.username}'s lock screen:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Sapphire950
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    banPresetReasons.forEach { preset ->
                        ClayChip(
                            label = preset,
                            selected = banReason == preset,
                            accentColor = Rose500,
                            onClick = { banReason = preset }
                        )
                    }
                }
                OutlinedTextField(
                    value = banReason,
                    onValueChange = { banReason = it },
                    label = { Text("Ban Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    val deleteTarget = confirmingDeleteUser
    if (deleteTarget != null) {
        val delUid = deleteTarget.userId.ifBlank { deleteTarget.id }
        ClayDialog(
            onDismissRequest = { confirmingDeleteUser = null },
            title = "Delete ${deleteTarget.username}?",
            containerColor = ClayPeachPastel,
            confirmButton = {
                ClayButton(
                    text = "Delete Forever",
                    icon = Icons.Default.DeleteOutline,
                    containerColor = Rose500,
                    height = 44.dp,
                    onClick = {
                        onDeleteUser(delUid)
                        confirmingDeleteUser = null
                    },
                    modifier = Modifier.testTag("confirm_delete_user_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmingDeleteUser = null }) { Text("Cancel") }
            }
        ) {
            Text(
                "This permanently deletes ${deleteTarget.username}'s profile, saved words, progress, and leaderboard entry. This action cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = Sapphire950
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminContentTab(
    announcements: List<Announcement>,
    customLessons: List<CustomLesson>,
    customVocab: List<CustomVocabulary>,
    customGrammar: List<CustomGrammar>,
    viewModel: SpeakMateViewModel
) {
    var subSection by remember { mutableIntStateOf(0) } // 0=Ann, 1=Lessons, 2=Vocab, 3=Grammar

    var annTitle by remember { mutableStateOf("") }
    var annMsg by remember { mutableStateOf("") }
    var annPriority by remember { mutableStateOf("INFO") }

    var lessonTitle by remember { mutableStateOf("") }
    var lessonCat by remember { mutableStateOf("Spoken English") }
    var lessonCefr by remember { mutableStateOf("B1") }
    var lessonIntro by remember { mutableStateOf("") }
    var lessonExp by remember { mutableStateOf("") }
    var lessonEx by remember { mutableStateOf("") }

    var vocabWord by remember { mutableStateOf("") }
    var vocabBn by remember { mutableStateOf("") }
    var vocabDef by remember { mutableStateOf("") }
    var vocabEx by remember { mutableStateOf("") }
    var vocabCefr by remember { mutableStateOf("B1") }

    var gramTitle by remember { mutableStateOf("") }
    var gramExp by remember { mutableStateOf("") }
    var gramBn by remember { mutableStateOf("") }
    var gramEx by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClayChip(label = "Alerts (${announcements.size})", selected = subSection == 0, onClick = { subSection = 0 })
                ClayChip(label = "Lessons (${customLessons.size})", selected = subSection == 1, onClick = { subSection = 1 })
                ClayChip(label = "Vocab (${customVocab.size})", selected = subSection == 2, onClick = { subSection = 2 })
                ClayChip(label = "Grammar (${customGrammar.size})", selected = subSection == 3, onClick = { subSection = 3 })
            }
        }

        when (subSection) {
            0 -> {
                item {
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Publish Global Announcement", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("INFO", "IMPORTANT", "CHALLENGE").forEach { pr ->
                                    ClayChip(label = pr, selected = annPriority == pr, onClick = { annPriority = pr })
                                }
                            }
                            OutlinedTextField(annTitle, { annTitle = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(annMsg, { annMsg = it }, label = { Text("Message") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            ClayButton(
                                text = "Broadcast Announcement",
                                icon = Icons.Default.Campaign,
                                enabled = annTitle.isNotBlank() && annMsg.isNotBlank(),
                                onClick = {
                                    viewModel.adminPublishAnnouncement(annTitle, annMsg, annPriority)
                                    annTitle = ""
                                    annMsg = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(announcements, key = { it.id }) { ann ->
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("[${ann.priority}] ${ann.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(ann.message, style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(checked = ann.active, onCheckedChange = { viewModel.adminToggleAnnouncement(ann.id, it) })
                            IconButton(onClick = { viewModel.adminDeleteAnnouncement(ann.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete announcement", tint = Rose500)
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Create Custom Lesson", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OutlinedTextField(lessonTitle, { lessonTitle = it }, label = { Text("Lesson Title") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(lessonCat, { lessonCat = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("A1", "A2", "B1", "B2", "C1", "C2").forEach { lvl ->
                                    ClayChip(label = lvl, selected = lessonCefr == lvl, onClick = { lessonCefr = lvl })
                                }
                            }
                            OutlinedTextField(lessonIntro, { lessonIntro = it }, label = { Text("Introduction") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(lessonExp, { lessonExp = it }, label = { Text("Explanation") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(lessonEx, { lessonEx = it }, label = { Text("Examples (one per line)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            ClayButton(
                                text = "Publish Custom Lesson",
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                enabled = lessonTitle.isNotBlank() && lessonExp.isNotBlank(),
                                onClick = {
                                    viewModel.adminPublishLesson(lessonTitle, lessonCat, lessonCefr, lessonIntro.ifBlank { lessonTitle }, lessonExp, lessonEx)
                                    lessonTitle = ""
                                    lessonIntro = ""
                                    lessonExp = ""
                                    lessonEx = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(customLessons, key = { it.id }) { les ->
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${les.cefrLevel} • ${les.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(les.category, style = MaterialTheme.typography.labelMedium, color = Teal500)
                            }
                            Switch(checked = les.published, onCheckedChange = { viewModel.adminToggleCustomLesson(les.id, it) })
                            IconButton(onClick = { viewModel.adminDeleteCustomLesson(les.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete lesson", tint = Rose500)
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Add Custom Vocabulary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("A1", "A2", "B1", "B2", "C1", "C2").forEach { lvl ->
                                    ClayChip(label = lvl, selected = vocabCefr == lvl, onClick = { vocabCefr = lvl })
                                }
                            }
                            OutlinedTextField(vocabWord, { vocabWord = it }, label = { Text("Word") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(vocabBn, { vocabBn = it }, label = { Text("Bengali Meaning") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(vocabDef, { vocabDef = it }, label = { Text("English Definition") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(vocabEx, { vocabEx = it }, label = { Text("Example Sentence") }, modifier = Modifier.fillMaxWidth())
                            ClayButton(
                                text = "Add Vocabulary Word",
                                icon = Icons.Default.Translate,
                                enabled = vocabWord.isNotBlank() && vocabBn.isNotBlank(),
                                onClick = {
                                    viewModel.adminPublishVocabulary(vocabWord, vocabBn, vocabDef.ifBlank { vocabWord }, vocabEx.ifBlank { vocabWord }, "Featured", vocabCefr)
                                    vocabWord = ""
                                    vocabBn = ""
                                    vocabDef = ""
                                    vocabEx = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(customVocab, key = { it.id }) { voc ->
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${voc.word} (${voc.cefrLevel})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${voc.bengaliMeaning} — ${voc.englishDefinition}", style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = { viewModel.adminDeleteCustomVocabulary(voc.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete vocabulary", tint = Rose500)
                            }
                        }
                    }
                }
            }

            else -> {
                item {
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Add Grammar Note", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OutlinedTextField(gramTitle, { gramTitle = it }, label = { Text("Grammar Title") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(gramExp, { gramExp = it }, label = { Text("English Explanation") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(gramBn, { gramBn = it }, label = { Text("Bengali Explanation") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(gramEx, { gramEx = it }, label = { Text("Examples (one per line)") }, modifier = Modifier.fillMaxWidth())
                            ClayButton(
                                text = "Publish Grammar Topic",
                                icon = Icons.Default.Spellcheck,
                                enabled = gramTitle.isNotBlank() && gramExp.isNotBlank(),
                                onClick = {
                                    viewModel.adminPublishGrammar(gramTitle, gramExp, gramBn.ifBlank { gramExp }, gramEx)
                                    gramTitle = ""
                                    gramExp = ""
                                    gramBn = ""
                                    gramEx = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                items(customGrammar, key = { it.id }) { g ->
                    ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(g.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(g.explanation, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { viewModel.adminDeleteCustomGrammar(g.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete grammar", tint = Rose500)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminReportsTab(
    reports: List<ReportedProblem>,
    users: List<UserProfile>,
    onUpdateStatus: (String, String) -> Unit,
    onDeleteReport: (String) -> Unit
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    val filtered = remember(reports, statusFilter) {
        if (statusFilter == "ALL") reports else reports.filter { it.status == statusFilter }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "OPEN", "IN_REVIEW", "RESOLVED").forEach { st ->
                    ClayChip(
                        label = st,
                        selected = statusFilter == st,
                        onClick = { statusFilter = st }
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                ClayCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, shadowElevation = 8.dp) {
                    Text("No user reports in this queue.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(18.dp))
                }
            }
        }
        items(filtered, key = { it.id }) { rep ->
            val badgeColor = when (rep.status) {
                "RESOLVED" -> Emerald500
                "IN_REVIEW" -> Gold500
                else -> Coral500
            }
            val reporterName = users.firstOrNull { (it.userId.ifBlank { it.id }) == rep.userId }
                ?.username
                ?.takeIf { it.isNotBlank() }
                ?: "SpeakMate Learner"
            ClayCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, shadowElevation = 9.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(rep.category, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ClayPillBadge(
                            text = rep.status,
                            accentColor = badgeColor
                        )
                    }
                    Text(rep.description, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Submitted by $reporterName",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (rep.status == "OPEN") {
                            ClayButton(
                                text = "In Review",
                                height = 42.dp,
                                containerColor = Gold500,
                                onClick = { onUpdateStatus(rep.id, "IN_REVIEW") }
                            )
                        }
                        if (rep.status != "RESOLVED") {
                            ClayButton(
                                text = "Resolve",
                                icon = Icons.Default.CheckCircle,
                                height = 42.dp,
                                containerColor = Emerald500,
                                onClick = { onUpdateStatus(rep.id, "RESOLVED") }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onDeleteReport(rep.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete report", tint = Rose500)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminControlsTab(
    config: AppConfig,
    isPrimaryAdmin: Boolean,
    onSaveConfig: (AppConfig) -> Unit
) {
    var aiLimit by remember(config.freeDailyAiLimit) { mutableStateOf(config.freeDailyAiLimit.toString()) }
    var genLimit by remember(config.freeDailyLessonGeneratorLimit) { mutableStateOf(config.freeDailyLessonGeneratorLimit.toString()) }
    var monthlyPrice by remember(config.monthlyPriceDisplay) { mutableStateOf(config.monthlyPriceDisplay) }
    var yearlyPrice by remember(config.yearlyPriceDisplay) { mutableStateOf(config.yearlyPriceDisplay) }
    var maintenanceMode by remember(config.maintenanceMode) { mutableStateOf(config.maintenanceMode) }
    var maintenanceMsg by remember(config.maintenanceMessage) { mutableStateOf(config.maintenanceMessage) }
    var globalBanner by remember(config.globalBannerText) { mutableStateOf(config.globalBannerText) }
    var defaultReminderHour by remember(config.defaultReminderHour) { mutableIntStateOf(config.defaultReminderHour.toInt()) }

    var tutorEnabled by remember(config.tutorEnabled) { mutableStateOf(config.tutorEnabled) }
    var xrayEnabled by remember(config.fluencyXRayEnabled) { mutableStateOf(config.fluencyXRayEnabled) }
    var courseEnabled by remember(config.courseEnabled) { mutableStateOf(config.courseEnabled) }
    var grammarEnabled by remember(config.grammarEnabled) { mutableStateOf(config.grammarEnabled) }
    var vocabularyEnabled by remember(config.vocabularyEnabled) { mutableStateOf(config.vocabularyEnabled) }
    var readingLabEnabled by remember(config.readingLabEnabled) { mutableStateOf(config.readingLabEnabled) }
    var genEnabled by remember(config.lessonGeneratorEnabled) { mutableStateOf(config.lessonGeneratorEnabled) }
    var teacherEnabled by remember(config.aiTeacherEnabled) { mutableStateOf(config.aiTeacherEnabled) }
    var assessmentsEnabled by remember(config.assessmentsEnabled) { mutableStateOf(config.assessmentsEnabled) }
    var voiceEnabled by remember(config.aiVoiceEnabled) { mutableStateOf(config.aiVoiceEnabled) }
    var leaderboardEnabled by remember(config.leaderboardEnabled) { mutableStateOf(config.leaderboardEnabled) }
    var subscriptionsEnabled by remember(config.subscriptionsEnabled) { mutableStateOf(config.subscriptionsEnabled) }
    var adsEnabled by remember(config.adsEnabledForFree) { mutableStateOf(config.adsEnabledForFree) }

    var defaultCoachStyle by remember(config.defaultCoachStyle) { mutableStateOf(config.defaultCoachStyle) }
    var forceFastAiMode by remember(config.forceFastAiMode) { mutableStateOf(config.forceFastAiMode) }

    fun snapshotConfig(): AppConfig = AppConfig(
        freeDailyAiLimit = (aiLimit.toLongOrNull() ?: config.freeDailyAiLimit).coerceIn(1L, 100L),
        freeDailyLessonGeneratorLimit = (genLimit.toLongOrNull() ?: config.freeDailyLessonGeneratorLimit).coerceIn(1L, 50L),
        adsEnabledForFree = adsEnabled,
        monthlyPriceDisplay = monthlyPrice,
        yearlyPriceDisplay = yearlyPrice,
        maintenanceMode = maintenanceMode,
        maintenanceMessage = maintenanceMsg,
        tutorEnabled = tutorEnabled,
        fluencyXRayEnabled = xrayEnabled,
        lessonGeneratorEnabled = genEnabled,
        aiTeacherEnabled = teacherEnabled,
        aiVoiceEnabled = voiceEnabled,
        leaderboardEnabled = leaderboardEnabled,
        courseEnabled = courseEnabled,
        grammarEnabled = grammarEnabled,
        vocabularyEnabled = vocabularyEnabled,
        readingLabEnabled = readingLabEnabled,
        assessmentsEnabled = assessmentsEnabled,
        subscriptionsEnabled = subscriptionsEnabled,
        defaultCoachStyle = defaultCoachStyle,
        forceFastAiMode = forceFastAiMode,
        globalBannerText = globalBannerTextTrim(globalBanner),
        defaultReminderHour = defaultReminderHour.toLong()
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!isPrimaryAdmin) {
            item {
                ClayCard(
                    containerColor = ClayLavenderPastel,
                    cornerRadius = 24.dp,
                    shadowElevation = 9.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ClayIconOrb(
                            icon = Icons.Default.Security,
                            contentDescription = null,
                            accentColor = Sapphire800,
                            size = 42.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "Read-Only System Configuration",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Sapphire950
                            )
                            Text(
                                "App maintenance, module switches, AI coach defaults, and pricing are controlled exclusively by the Primary Admin. Staff can moderate learners, content, and user reports.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Sapphire900
                            )
                        }
                    }
                }
            }
        }

        // System & Maintenance Control
        item {
            ClayCard(
                containerColor = MaterialTheme.colorScheme.surface,
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("System & Maintenance Control", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("App Maintenance Mode", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text("Pauses non-admin learner access immediately.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = maintenanceMode,
                            enabled = isPrimaryAdmin,
                            onCheckedChange = {
                                if (isPrimaryAdmin) {
                                    maintenanceMode = it
                                    onSaveConfig(snapshotConfig())
                                }
                            }
                        )
                    }
                    OutlinedTextField(
                        value = maintenanceMsg,
                        onValueChange = { if (isPrimaryAdmin) maintenanceMsg = it },
                        enabled = isPrimaryAdmin,
                        label = { Text("Maintenance Notice") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = globalBanner,
                        onValueChange = { if (isPrimaryAdmin) globalBanner = it },
                        enabled = isPrimaryAdmin,
                        label = { Text("Global Home Banner (optional)") },
                        placeholder = { Text("e.g., Weekend 2x XP Challenge Live!") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Bulk Presets + Whole-App Module Governance (instant save on toggle)
        item {
            ClayCard(
                containerColor = MaterialTheme.colorScheme.surface,
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Whole-App Module Governance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (isPrimaryAdmin) "All toggles and presets sync immediately across the whole app:"
                        else "Viewing current module toggles (Primary Admin only):",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isPrimaryAdmin) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ClayChip(
                                label = "Enable All",
                                selected = tutorEnabled && xrayEnabled && courseEnabled && grammarEnabled && vocabularyEnabled && readingLabEnabled && genEnabled && teacherEnabled && assessmentsEnabled,
                                onClick = {
                                    tutorEnabled = true
                                    xrayEnabled = true
                                    courseEnabled = true
                                    grammarEnabled = true
                                    vocabularyEnabled = true
                                    readingLabEnabled = true
                                    genEnabled = true
                                    teacherEnabled = true
                                    assessmentsEnabled = true
                                    voiceEnabled = true
                                    leaderboardEnabled = true
                                    subscriptionsEnabled = true
                                    onSaveConfig(snapshotConfig())
                                }
                            )
                            ClayChip(
                                label = "Study Only (Pause AI)",
                                selected = !tutorEnabled && !xrayEnabled && !genEnabled && !teacherEnabled && courseEnabled,
                                accentColor = Gold500,
                                onClick = {
                                    tutorEnabled = false
                                    xrayEnabled = false
                                    genEnabled = false
                                    teacherEnabled = false
                                    courseEnabled = true
                                    grammarEnabled = true
                                    vocabularyEnabled = true
                                    readingLabEnabled = true
                                    assessmentsEnabled = true
                                    onSaveConfig(snapshotConfig())
                                }
                            )
                            ClayChip(
                                label = "Ad-Free Mode",
                                selected = !adsEnabled,
                                accentColor = Emerald500,
                                onClick = {
                                    adsEnabled = !adsEnabled
                                    onSaveConfig(snapshotConfig())
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    AdminFeatureSwitchRow("AI Speaking Tutor", Icons.Default.RecordVoiceOver, tutorEnabled, enabled = isPrimaryAdmin) {
                        tutorEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("60s Fluency X-Ray", Icons.Default.GraphicEq, xrayEnabled, enabled = isPrimaryAdmin) {
                        xrayEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("120+ English Course", Icons.AutoMirrored.Filled.MenuBook, courseEnabled, enabled = isPrimaryAdmin) {
                        courseEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Grammar Master", Icons.Default.Spellcheck, grammarEnabled, enabled = isPrimaryAdmin) {
                        grammarEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Vocabulary Builder", Icons.Default.Translate, vocabularyEnabled, enabled = isPrimaryAdmin) {
                        vocabularyEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Reading Lab", Icons.Default.Headphones, readingLabEnabled, enabled = isPrimaryAdmin) {
                        readingLabEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("AI Lesson Generator", Icons.Default.AutoAwesome, genEnabled, enabled = isPrimaryAdmin) {
                        genEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("AI Teacher & Grammar AI", Icons.Default.Psychology, teacherEnabled, enabled = isPrimaryAdmin) {
                        teacherEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Assessments & Quizzes", Icons.Default.Quiz, assessmentsEnabled, enabled = isPrimaryAdmin) {
                        assessmentsEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Gemini Neural AI Voice", Icons.Default.NotificationsActive, voiceEnabled, enabled = isPrimaryAdmin) {
                        voiceEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Public Leaderboard", Icons.Default.Leaderboard, leaderboardEnabled, enabled = isPrimaryAdmin) {
                        leaderboardEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Subscriptions & Upgrades", Icons.Default.WorkspacePremium, subscriptionsEnabled, enabled = isPrimaryAdmin) {
                        subscriptionsEnabled = it; onSaveConfig(snapshotConfig())
                    }
                    AdminFeatureSwitchRow("Enable Ads for Free Users", Icons.Default.Bolt, adsEnabled, enabled = isPrimaryAdmin) {
                        adsEnabled = it; onSaveConfig(snapshotConfig())
                    }
                }
            }
        }

        // Global AI Engine & Behavior Controls
        item {
            ClayCard(
                containerColor = ClaySkyPastel,
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Global AI Coach Behavior", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sapphire950)
                    Text("Set default AI coaching persona and latency profile across the whole app.", style = MaterialTheme.typography.bodyMedium, color = Sapphire900)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("FRIENDLY", "STRICT", "IELTS", "BUSINESS").forEach { style ->
                            ClayChip(
                                label = style,
                                selected = defaultCoachStyle == style,
                                onClick = {
                                    if (isPrimaryAdmin) {
                                        defaultCoachStyle = style
                                        onSaveConfig(snapshotConfig())
                                    }
                                }
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Force Ultra-Fast AI Mode", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Sapphire950)
                            Text("Prioritizes low-latency responses for every learner.", style = MaterialTheme.typography.labelMedium, color = Sapphire800)
                        }
                        Switch(
                            checked = forceFastAiMode,
                            enabled = isPrimaryAdmin,
                            onCheckedChange = {
                                if (isPrimaryAdmin) {
                                    forceFastAiMode = it
                                    onSaveConfig(snapshotConfig())
                                }
                            }
                        )
                    }
                }
            }
        }

        // Quotas, Reminders & Pricing
        item {
            ClayCard(
                containerColor = ClayMintPastel,
                cornerRadius = 24.dp,
                shadowElevation = 9.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Quotas, Reminders & Pricing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sapphire950)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = aiLimit,
                            onValueChange = { if (isPrimaryAdmin) aiLimit = it },
                            enabled = isPrimaryAdmin,
                            label = { Text("Free AI Limit/Day") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = genLimit,
                            onValueChange = { if (isPrimaryAdmin) genLimit = it },
                            enabled = isPrimaryAdmin,
                            label = { Text("Lesson Gen/Day") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = monthlyPrice,
                            onValueChange = { if (isPrimaryAdmin) monthlyPrice = it },
                            enabled = isPrimaryAdmin,
                            label = { Text("Monthly Display") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = yearlyPrice,
                            onValueChange = { if (isPrimaryAdmin) yearlyPrice = it },
                            enabled = isPrimaryAdmin,
                            label = { Text("Yearly Display") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Default Daily Reminder Hour", style = MaterialTheme.typography.labelLarge, color = Sapphire950)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(8 to "8 AM", 13 to "1 PM", 19 to "7 PM", 20 to "8 PM", 21 to "9 PM").forEach { (hr, lbl) ->
                            ClayChip(
                                label = lbl,
                                selected = defaultReminderHour == hr,
                                onClick = {
                                    if (isPrimaryAdmin) {
                                        defaultReminderHour = hr
                                        onSaveConfig(snapshotConfig())
                                    }
                                }
                            )
                        }
                    }

                    if (isPrimaryAdmin) {
                        Spacer(Modifier.height(6.dp))
                        ClayButton(
                            text = "Save Limits, Pricing & Notices",
                            icon = Icons.Default.Settings,
                            height = 54.dp,
                            onClick = { onSaveConfig(snapshotConfig()) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_save_full_config_button")
                        )

                        ClayButton(
                            text = "Reset Remote Config to Defaults",
                            icon = Icons.Default.RestartAlt,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = Sapphire900,
                            onClick = { onSaveConfig(AppConfig()) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private fun globalBannerTextTrim(text: String): String = text.trim()
