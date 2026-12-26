package com.example

import android.Manifest
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.example.core.AppLanguage
import com.example.core.AppLocaleHelper
import com.example.update.AppUpdateController
import com.example.update.AppUpdateDialog
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ai.SpeakMateAiService
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.core.NetworkMonitor
import com.example.core.ReminderScheduler
import com.example.core.configureAppCheck
import com.example.data.local.LocalAppPrefs
import com.example.data.local.LocalPrefsDataStore
import com.example.data.local.SpeakMateOfflineDb
import com.example.data.model.AppConfig
import com.example.data.remote.SpeakMateRepository
import com.example.monetization.AdManager
import com.example.monetization.BillingManager
import com.example.ui.navigation.Route
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AiLessonGeneratorScreen
import com.example.ui.screens.AiTeacherScreen
import com.example.ui.screens.AiVoiceCallScreen
import com.example.ui.screens.AnimatedAiTutorScreen
import com.example.ui.screens.AnimatedSplashScreen
import com.example.ui.screens.AssessmentsScreen
import com.example.ui.screens.AuthWelcomeScreen
import com.example.ui.screens.CourseScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FluencyXRayScreen
import com.example.ui.screens.GrammarMasterScreen
import com.example.ui.screens.LessonDetailScreen
import com.example.ui.screens.NotificationPermissionGateScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.ProfileSetupAndPlacementScreen
import com.example.ui.screens.ProgressGamificationScreen
import com.example.ui.screens.ReadingLabScreen
import com.example.ui.screens.SubscriptionPlansScreen
import com.example.ui.screens.TutorScreen
import com.example.ui.screens.VocabularyBuilderScreen
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayIconOrb
import com.example.ui.theme.ClayPeachPastel
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.SpeakMateTheme
import com.example.ui.theme.Teal400
import com.example.ui.theme.Teal500
import com.example.ui.theme.claySurface
import com.example.ui.viewmodel.SpeakMateViewModel
import com.example.ui.viewmodel.UiState
import com.example.voice.StartupSoundPlayer
import com.example.voice.VoiceEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private data class NavTab(
    val label: String,
    val icon: ImageVector,
    val route: Route,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private lateinit var billingManager: BillingManager
    private lateinit var adManager: AdManager
    private val verifiedBillingEntitlement = MutableStateFlow<Pair<Boolean, String>?>(null)
    private val configurationRevision = MutableStateFlow(0)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleHelper.applySavedLocaleOnAttach(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // App Check MUST be configured before any Firebase service calls or setContent
        configureAppCheck(this, intent)

        ReminderScheduler.ensureChannel(this)
        adManager = AdManager(this)
        billingManager = BillingManager(this) { active, tier ->
            verifiedBillingEntitlement.value = active to tier
        }.apply { startConnection() }

        setContent {
            // Keep LocalContext pointing directly to MainActivity so Activity lookups,
            // CredentialManager, ActivityResult launchers, BackHandler, and startActivity()
            // all continue to work reliably.
            val activityContext = LocalContext.current
            val prefsStore = remember(activityContext) { LocalPrefsDataStore(activityContext) }
            val savedInitialLang = remember(activityContext) { AppLocaleHelper.getSavedLanguage(activityContext) }
            val localPrefs by prefsStore.prefsFlow.collectAsStateWithLifecycle(
                initialValue = LocalAppPrefs(appLanguage = savedInitialLang.code)
            )
            val activeLanguage = remember(localPrefs.appLanguage, savedInitialLang) {
                if (localPrefs.appLanguage.isNotBlank()) {
                    AppLanguage.fromCode(localPrefs.appLanguage)
                } else {
                    savedInitialLang
                }
            }
            val configRevision by configurationRevision.collectAsStateWithLifecycle()
            val localizedConfig = remember(activityContext, activeLanguage, configRevision) {
                AppLocaleHelper.applyLocaleInPlace(activityContext, activeLanguage)
            }

            val darkTheme = when (localPrefs.themeMode) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemInDarkTheme()
            }

            CompositionLocalProvider(
                LocalConfiguration provides localizedConfig
            ) {
                SpeakMateTheme(
                    darkTheme = darkTheme,
                    dynamicColor = localPrefs.dynamicColors,
                    languageCode = activeLanguage.code
                ) {
                    SpeakMateRoot(
                        prefsStore = prefsStore,
                        localPrefs = localPrefs,
                        activeLanguage = activeLanguage,
                        billingManager = billingManager,
                        adManager = adManager,
                        verifiedBillingEntitlement = verifiedBillingEntitlement
                    )
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Update saved preference if user changed app language from Android 13+ system settings,
        // then trigger Compose resource refresh without destroying/recreating the Activity.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val appLocales = getSystemService(LocaleManager::class.java)?.applicationLocales
                val tag = appLocales?.takeIf { !it.isEmpty }?.get(0)?.language
                if (!tag.isNullOrBlank()) {
                    val sysLang = AppLanguage.fromCode(tag)
                    if (sysLang != AppLocaleHelper.getSavedLanguage(this)) {
                        val store = LocalPrefsDataStore(this)
                        lifecycleScope.launch {
                            store.setAppLanguage(sysLang.code)
                        }
                    }
                }
            }
        }
        configurationRevision.value += 1
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        StartupSoundPlayer.stop()
        if (::billingManager.isInitialized) {
            billingManager.endConnection()
        }
    }
}

@Composable
private fun SpeakMateRoot(
    prefsStore: LocalPrefsDataStore,
    localPrefs: LocalAppPrefs,
    activeLanguage: AppLanguage,
    billingManager: BillingManager,
    adManager: AdManager,
    verifiedBillingEntitlement: MutableStateFlow<Pair<Boolean, String>?>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    fun checkNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var autoSignInAttempted by rememberSaveable { mutableStateOf(false) }
    var hasNotifPermission by remember { mutableStateOf(checkNotificationPermission()) }

    val updateController = remember(context) {
        AppUpdateController(context = context.applicationContext, scope = scope)
    }
    val updateUiState by updateController.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(updateController) {
        updateController.checkForUpdates(force = false, showUpToDateFeedback = false)
    }

    DisposableEffect(lifecycleOwner, updateController) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = checkNotificationPermission()
                updateController.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val needsNotificationGate = !hasNotifPermission || !localPrefs.notificationPromptCompleted

    val authUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(showSplash, needsNotificationGate) {
        if (!showSplash && !needsNotificationGate && !autoSignInAttempted && authUser == null) {
            autoSignInAttempted = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    when {
        showSplash -> {
            AnimatedSplashScreen(
                soundEnabled = localPrefs.startupSoundEnabled,
                onToggleSound = { enabled ->
                    scope.launch { prefsStore.setStartupSoundEnabled(enabled) }
                },
                onFinished = { showSplash = false }
            )
        }

        needsNotificationGate -> {
            NotificationPermissionGateScreen(
                soundEnabled = localPrefs.startupSoundEnabled,
                initialHour = localPrefs.localReminderHour,
                initialMinute = localPrefs.localReminderMinute,
                selectedLanguage = activeLanguage,
                onSelectLanguage = { lang ->
                    scope.launch { prefsStore.setAppLanguage(lang.code) }
                },
                onPermissionGranted = { hr, min ->
                    hasNotifPermission = checkNotificationPermission()
                    scope.launch {
                        prefsStore.saveNotificationReminderChoice(
                            completed = true,
                            enabled = true,
                            hour = hr,
                            minute = min
                        )
                    }
                }
            )
        }

        authUser == null -> {
            AuthWelcomeScreen(
                soundEnabled = localPrefs.startupSoundEnabled,
                selectedLanguage = activeLanguage,
                onSelectLanguage = { lang ->
                    scope.launch { prefsStore.setAppLanguage(lang.code) }
                },
                onToggleSound = { enabled ->
                    scope.launch { prefsStore.setStartupSoundEnabled(enabled) }
                },
                onAuthSuccess = {}
            )
        }

        else -> {
            val user = authUser!!
            key(user.uid) {
                val vm: SpeakMateViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            SpeakMateViewModel(
                                repository = SpeakMateRepository(context),
                                aiService = SpeakMateAiService(),
                                voiceEngine = VoiceEngine(context),
                                offlineDao = SpeakMateOfflineDb.getInstance(context).offlineLessonDao(),
                                prefsDataStore = prefsStore,
                                currentUserId = user.uid,
                                initialDisplayName = user.displayName ?: "SpeakMate Learner",
                                initialPhotoUrl = user.photoUrl?.toString().orEmpty()
                            )
                        }
                    }
                )

                val entitlement by verifiedBillingEntitlement.collectAsStateWithLifecycle()
                LaunchedEffect(user.uid, entitlement) {
                    val activePair = entitlement
                    if (activePair != null) {
                        vm.updateSubscriptionFromBilling(activePair.first, activePair.second)
                    }
                }

                SpeakMateAuthenticatedApp(
                    viewModel = vm,
                    billingManager = billingManager,
                    adManager = adManager,
                    activeLanguage = activeLanguage,
                    hasNotifPermission = hasNotifPermission,
                    fallbackUsername = user.displayName.orEmpty(),
                    fallbackPhoto = user.photoUrl?.toString().orEmpty(),
                    onCheckForUpdates = {
                        updateController.checkForUpdates(force = true, showUpToDateFeedback = true)
                    }
                )
            }
        }
    }

    if (!showSplash) {
        AppUpdateDialog(
            state = updateUiState,
            onUpdateNow = { updateController.startDownload() },
            onLater = { updateController.onLater() },
            onRetry = { updateController.retry() },
            onOpenSettings = { updateController.openUnknownSourcesSettings() },
            onInstallNow = { updateController.launchPendingInstaller() }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeakMateAuthenticatedApp(
    viewModel: SpeakMateViewModel,
    billingManager: BillingManager,
    adManager: AdManager,
    activeLanguage: AppLanguage,
    hasNotifPermission: Boolean,
    fallbackUsername: String,
    fallbackPhoto: String,
    onCheckForUpdates: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val networkMonitor = remember(context) { NetworkMonitor(context) }
    val isOnline by networkMonitor.observeOnlineStatus()
        .collectAsStateWithLifecycle(initialValue = networkMonitor.isCurrentlyOnline())

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val mySubState by viewModel.mySubscriptionState.collectAsStateWithLifecycle()
    val progressState by viewModel.lessonProgressState.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val appConfigState by viewModel.appConfigState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isPrimaryAdmin by viewModel.isPrimaryAdmin.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionFeedback) {
        val msg = actionFeedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        is UiState.Success -> {
            val profile = pState.data
            val appCfg = (appConfigState as? UiState.Success<AppConfig?>)?.data

            var syncedLaunchReminder by remember { mutableStateOf(false) }
            LaunchedEffect(profile?.userId, profile?.reminderEnabled, localPrefs.localReminderEnabled, hasNotifPermission) {
                if (!syncedLaunchReminder && localPrefs.localReminderEnabled && profile != null && !profile.reminderEnabled) {
                    syncedLaunchReminder = true
                    viewModel.updateSettingsProfile(
                        reminderEnabled = true,
                        reminderHour = localPrefs.localReminderHour,
                        reminderMinute = localPrefs.localReminderMinute
                    )
                }
                if (hasNotifPermission && (profile?.reminderEnabled == true || localPrefs.localReminderEnabled)) {
                    val hr = if (profile?.reminderEnabled == true) profile.reminderHour.toInt() else localPrefs.localReminderHour
                    val min = if (profile?.reminderEnabled == true) profile.reminderMinute.toInt() else localPrefs.localReminderMinute
                    ReminderScheduler.scheduleDailyReminder(context, hr, min)
                }
            }

            val hasActiveAccess = viewModel.hasActiveSubscriptionAccess(profile)
            val waitingForSubscription = mySubState is UiState.Loading && !isAdmin && !hasActiveAccess

            if (profile?.accountSuspended == true && !isAdmin) {
                AccessGateScreen(
                    icon = Icons.Default.Block,
                    title = stringResource(R.string.gate_banned_title),
                    message = profile.suspensionReason.ifBlank {
                        stringResource(R.string.gate_banned_desc)
                    },
                    onSignOut = {
                        signOut(credentialManager = credentialManager, scope = scope)
                    }
                )
            } else if (appCfg?.maintenanceMode == true && !isAdmin) {
                AccessGateScreen(
                    icon = Icons.Default.Build,
                    title = stringResource(R.string.gate_maintenance_title),
                    message = appCfg.maintenanceMessage.ifBlank {
                        stringResource(R.string.gate_maintenance_desc)
                    },
                    onSignOut = {
                        signOut(credentialManager = credentialManager, scope = scope)
                    }
                )
            } else if (waitingForSubscription) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (!hasActiveAccess && !isAdmin) {
                LaunchedEffect(Unit) {
                    adManager.initializeIfNeeded(isPremium = true, adsEnabled = false)
                }
                SpeakMatePaywallShell(
                    viewModel = viewModel,
                    billingManager = billingManager,
                    adManager = adManager,
                    activeLanguage = activeLanguage,
                    snackbarHostState = snackbarHostState,
                    onSignOut = {
                        signOut(credentialManager = credentialManager, scope = scope)
                    },
                    onCheckForUpdates = onCheckForUpdates
                )
            } else if (profile != null && !profile.onboardingDone) {
                ProfileSetupAndPlacementScreen(
                    initialUsername = profile.username.ifBlank { fallbackUsername },
                    initialPhotoUri = profile.photoUri.ifBlank { fallbackPhoto },
                    onCompleteSetup = { username, nativeLang, goals, mins, cefr, photo, placed ->
                        viewModel.completeOnboardingProfile(
                            username = username,
                            nativeLanguage = nativeLang,
                            goals = goals,
                            dailyMinutes = mins,
                            cefrLevel = cefr,
                            photoUri = photo,
                            placementCompleted = placed
                        )
                    }
                )
            } else {
                LaunchedEffect(profile?.premiumActive, profile?.subscriptionExpiresAt) {
                    adManager.initializeIfNeeded(
                        isPremium = true,
                        adsEnabled = false
                    )
                }
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentDest = backStackEntry?.destination

                val tabs = listOf(
                    NavTab(stringResource(R.string.nav_home), Icons.Default.Home, Route.Dashboard, "nav_home"),
                    NavTab(stringResource(R.string.nav_tutor), Icons.Default.RecordVoiceOver, Route.Tutor, "nav_tutor"),
                    NavTab(stringResource(R.string.nav_course), Icons.AutoMirrored.Filled.MenuBook, Route.Course, "nav_course"),
                    NavTab(stringResource(R.string.nav_xray), Icons.Default.GraphicEq, Route.FluencyXRay, "nav_xray"),
                    NavTab(stringResource(R.string.nav_profile), Icons.Default.Person, Route.ProfileSettings, "nav_profile")
                )

                val isFullScreenCall = currentDest?.hasRoute<Route.AiVoiceCall>() == true ||
                    currentDest?.hasRoute<Route.AnimatedTutor>() == true

                val isTopLevel = isFullScreenCall ||
                    currentDest?.hasRoute<Route.Dashboard>() == true ||
                    currentDest?.hasRoute<Route.Tutor>() == true ||
                    currentDest?.hasRoute<Route.Course>() == true ||
                    currentDest?.hasRoute<Route.FluencyXRay>() == true ||
                    currentDest?.hasRoute<Route.ProfileSettings>() == true

                val screenTitle = when {
                    currentDest?.hasRoute<Route.Dashboard>() == true -> stringResource(R.string.app_name)
                    currentDest?.hasRoute<Route.Tutor>() == true -> stringResource(R.string.title_tutor)
                    currentDest?.hasRoute<Route.AiVoiceCall>() == true -> stringResource(R.string.title_voice_call)
                    currentDest?.hasRoute<Route.AnimatedTutor>() == true -> stringResource(R.string.title_animated_tutor)
                    currentDest?.hasRoute<Route.Course>() == true -> stringResource(R.string.title_course)
                    currentDest?.hasRoute<Route.LessonDetail>() == true -> stringResource(R.string.title_lesson_study)
                    currentDest?.hasRoute<Route.FluencyXRay>() == true -> stringResource(R.string.title_fluency_xray)
                    currentDest?.hasRoute<Route.GrammarMaster>() == true -> stringResource(R.string.title_grammar)
                    currentDest?.hasRoute<Route.VocabularyBuilder>() == true -> stringResource(R.string.title_vocabulary)
                    currentDest?.hasRoute<Route.ReadingLab>() == true -> stringResource(R.string.title_reading_lab)
                    currentDest?.hasRoute<Route.AiLessonGenerator>() == true -> stringResource(R.string.title_lesson_gen)
                    currentDest?.hasRoute<Route.AiTeacher>() == true -> stringResource(R.string.title_ai_teacher)
                    currentDest?.hasRoute<Route.Assessments>() == true -> stringResource(R.string.title_assessments)
                    currentDest?.hasRoute<Route.ProgressGamification>() == true -> stringResource(R.string.title_progress)
                    currentDest?.hasRoute<Route.SubscriptionPlans>() == true -> stringResource(R.string.title_plans_billing)
                    currentDest?.hasRoute<Route.ProfileSettings>() == true -> stringResource(R.string.title_profile_settings)
                    currentDest?.hasRoute<Route.AdminDashboard>() == true -> if (isPrimaryAdmin) stringResource(R.string.title_admin_dashboard) else stringResource(R.string.title_staff_console)
                    else -> stringResource(R.string.app_name)
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 720.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = if (isFullScreenCall) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            if (!isTopLevel) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                        .claySurface(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            cornerRadius = 24.dp,
                                            shadowElevation = 9.dp
                                        )
                                ) {
                                    TopAppBar(
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = Color.Transparent
                                        ),
                                        windowInsets = WindowInsets(0, 0, 0, 0),
                                        title = { Text(screenTitle, fontWeight = FontWeight.ExtraBold) },
                                        navigationIcon = {
                                            IconButton(
                                                onClick = { navController.navigateUp() },
                                                modifier = Modifier
                                                    .padding(start = 6.dp)
                                                    .size(48.dp)
                                                    .claySurface(
                                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        cornerRadius = 24.dp,
                                                        shadowElevation = 5.dp
                                                    )
                                                    .testTag("topbar_back_button")
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.ArrowBack,
                                                    contentDescription = stringResource(R.string.action_back)
                                                )
                                            }
                                        },
                                        actions = {
                                            if (isAdmin && currentDest?.hasRoute<Route.AdminDashboard>() != true) {
                                                ClayPillBadge(
                                                    text = if (isPrimaryAdmin) stringResource(R.string.badge_admin) else stringResource(R.string.badge_staff),
                                                    accentColor = Teal400,
                                                    icon = Icons.Default.AdminPanelSettings,
                                                    containerColor = MaterialTheme.colorScheme.secondary,
                                                    onClick = { navController.navigate(Route.AdminDashboard) },
                                                    modifier = Modifier.padding(end = 10.dp)
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        },
                        bottomBar = {
                            if (!useRail && !isFullScreenCall) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                        .claySurface(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            cornerRadius = 28.dp,
                                            shadowElevation = 11.dp
                                        )
                                ) {
                                    NavigationBar(
                                        containerColor = Color.Transparent,
                                        tonalElevation = 0.dp,
                                        windowInsets = WindowInsets(0, 0, 0, 0)
                                    ) {
                                        tabs.forEach { tab ->
                                            val selected = when (tab.route) {
                                                Route.Dashboard -> currentDest?.hasRoute<Route.Dashboard>() == true
                                                Route.Tutor -> currentDest?.hasRoute<Route.Tutor>() == true
                                                Route.Course -> currentDest?.hasRoute<Route.Course>() == true
                                                Route.FluencyXRay -> currentDest?.hasRoute<Route.FluencyXRay>() == true
                                                Route.ProfileSettings -> currentDest?.hasRoute<Route.ProfileSettings>() == true
                                                else -> false
                                            }
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = {
                                                    navController.navigate(tab.route) {
                                                        popUpTo<Route.Dashboard> { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                                label = { Text(tab.label) },
                                                modifier = Modifier.testTag(tab.testTag)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail && !isFullScreenCall) {
                                Box(
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .claySurface(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            cornerRadius = 28.dp,
                                            shadowElevation = 10.dp
                                        )
                                ) {
                                    NavigationRail(containerColor = Color.Transparent) {
                                        tabs.forEach { tab ->
                                            val selected = when (tab.route) {
                                                Route.Dashboard -> currentDest?.hasRoute<Route.Dashboard>() == true
                                                Route.Tutor -> currentDest?.hasRoute<Route.Tutor>() == true
                                                Route.Course -> currentDest?.hasRoute<Route.Course>() == true
                                                Route.FluencyXRay -> currentDest?.hasRoute<Route.FluencyXRay>() == true
                                                Route.ProfileSettings -> currentDest?.hasRoute<Route.ProfileSettings>() == true
                                                else -> false
                                            }
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = {
                                                    navController.navigate(tab.route) {
                                                        popUpTo<Route.Dashboard> { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                                label = { Text(tab.label) },
                                                modifier = Modifier.testTag(tab.testTag)
                                            )
                                        }
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                                if (appCfg?.maintenanceMode == true && isAdmin) {
                                    ClayCard(
                                        containerColor = ClayPeachPastel,
                                        cornerRadius = 20.dp,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    Icons.Default.AdminPanelSettings,
                                                    contentDescription = null,
                                                    tint = Coral500,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    if (isPrimaryAdmin) stringResource(R.string.maintenance_admin_preview) else stringResource(R.string.maintenance_staff_preview),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Coral500,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            TextButton(
                                                onClick = { navController.navigate(Route.AdminDashboard) }
                                            ) {
                                                Text(stringResource(R.string.action_controls))
                                            }
                                        }
                                    }
                                }
                                NavHost(
                                    navController = navController,
                                    startDestination = Route.Dashboard,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    composable<Route.Dashboard> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else {
                                            val lessons = (progressState as? UiState.Success)?.data.orEmpty()
                                            val announcements = (announcementsState as? UiState.Success)?.data.orEmpty()
                                            val config = (appConfigState as? UiState.Success<AppConfig?>)?.data
                                            DashboardScreen(
                                                profile = profile,
                                                lessonProgress = lessons,
                                                announcements = announcements,
                                                appConfig = config,
                                                isOnline = isOnline,
                                                isAdmin = isAdmin,
                                                isPrimaryAdmin = isPrimaryAdmin,
                                                learningLanguage = com.example.core.LearningLanguage.fromCode(localPrefs.learningLanguage),
                                                onSelectLearningLanguage = { lang -> viewModel.setLearningLanguage(lang) },
                                                onNavigate = { route ->
                                                    navController.navigate(route) {
                                                        launchSingleTop = true
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    composable<Route.Tutor> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.tutorEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "AI Speaking Tutor",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            TutorScreen(
                                                viewModel = viewModel,
                                                onStartVoiceCall = { navController.navigate(Route.AiVoiceCall) },
                                                onStartAnimatedTutor = { navController.navigate(Route.AnimatedTutor) }
                                            )
                                        }
                                    }
                                    composable<Route.AiVoiceCall> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.tutorEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "Live AI Voice Call",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            AiVoiceCallScreen(
                                                viewModel = viewModel,
                                                onEndCall = { navController.navigateUp() }
                                            )
                                        }
                                    }
                                    composable<Route.AnimatedTutor> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.tutorEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "Animated AI Tutor",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            AnimatedAiTutorScreen(
                                                viewModel = viewModel,
                                                onClose = { navController.navigateUp() }
                                            )
                                        }
                                    }
                                    composable<Route.FluencyXRay> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.fluencyXRayEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "60-Second Fluency X-Ray",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            FluencyXRayScreen(viewModel = viewModel)
                                        }
                                    }
                                    composable<Route.Course> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.courseEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "120+ English Course",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            CourseScreen(
                                                viewModel = viewModel,
                                                onOpenLesson = { lessonId ->
                                                    navController.navigate(Route.LessonDetail(lessonId))
                                                }
                                            )
                                        }
                                    }
                                    composable<Route.LessonDetail> { entry ->
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.courseEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "120+ English Course",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            val args = entry.toRoute<Route.LessonDetail>()
                                            LessonDetailScreen(
                                                lessonId = args.lessonId,
                                                viewModel = viewModel,
                                                onCompletedBack = { navController.navigateUp() }
                                            )
                                        }
                                    }
                                    composable<Route.GrammarMaster> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.grammarEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "Grammar Master",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            GrammarMasterScreen(viewModel = viewModel)
                                        }
                                    }
                                    composable<Route.VocabularyBuilder> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.vocabularyEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "Vocabulary Builder",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            VocabularyBuilderScreen(viewModel = viewModel)
                                        }
                                    }
                                    composable<Route.ReadingLab> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.readingLabEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "Reading Lab",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            ReadingLabScreen(viewModel = viewModel)
                                        }
                                    }
                                    composable<Route.AiLessonGenerator> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.lessonGeneratorEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "AI Lesson Generator",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            AiLessonGeneratorScreen(viewModel = viewModel)
                                        }
                                    }
                                    composable<Route.AiTeacher> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.aiTeacherEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "AI English Teacher",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            AiTeacherScreen(viewModel = viewModel)
                                        }
                                    }
                                    composable<Route.Assessments> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else if (appCfg?.assessmentsEnabled == false && !isAdmin) {
                                            AdminPausedModuleView(
                                                moduleName = "Assessments & Quizzes",
                                                onBack = { navController.navigateUp() }
                                            )
                                        } else {
                                            AssessmentsScreen(
                                                viewModel = viewModel,
                                                onLaunchFluencyXRay = { navController.navigate(Route.FluencyXRay) }
                                            )
                                        }
                                    }
                                    composable<Route.ProgressGamification> {
                                        if (!hasActiveAccess) {
                                            SubscriptionPlansScreen(viewModel = viewModel, billingManager = billingManager, adManager = adManager, isPaywallMode = true)
                                        } else {
                                            ProgressGamificationScreen(viewModel = viewModel)
                                        }
                                    }
                                    composable<Route.SubscriptionPlans> {
                                        SubscriptionPlansScreen(
                                            viewModel = viewModel,
                                            billingManager = billingManager,
                                            adManager = adManager
                                        )
                                    }
                                    composable<Route.ProfileSettings> {
                                        ProfileSettingsScreen(
                                            viewModel = viewModel,
                                            selectedLanguage = activeLanguage,
                                            onOpenSubscription = {
                                                navController.navigate(Route.SubscriptionPlans) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onOpenAdmin = {
                                                navController.navigate(Route.AdminDashboard) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onCheckForUpdates = onCheckForUpdates
                                        )
                                    }
                                    composable<Route.AdminDashboard> {
                                        AdminDashboardScreen(viewModel = viewModel)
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

@Composable
private fun SpeakMatePaywallShell(
    viewModel: SpeakMateViewModel,
    billingManager: BillingManager,
    adManager: AdManager,
    activeLanguage: AppLanguage,
    snackbarHostState: SnackbarHostState,
    onSignOut: () -> Unit,
    onCheckForUpdates: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Paywall / Plans, 1 = Profile & Support
    var showPlans by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showPlans || selectedTab != 0) {
        if (selectedTab != 0) {
            selectedTab = 0
        } else {
            showPlans = false
        }
    }

    val plansState by viewModel.subscriptionPlansState.collectAsStateWithLifecycle()
    val mySubState by viewModel.mySubscriptionState.collectAsStateWithLifecycle()
    val mySub = (mySubState as? com.example.ui.viewmodel.UiState.Success)?.data
    val publishedPlans = (plansState as? com.example.ui.viewmodel.UiState.Success)?.data
        ?.filter { it.isPublished }
        .orEmpty()
    val plansLoaded = plansState is com.example.ui.viewmodel.UiState.Success
    val hasPublishedPlans = publishedPlans.isNotEmpty()
    val trialUsed = mySub?.trialUsed == true

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .claySurface(
                                containerColor = MaterialTheme.colorScheme.surface,
                                cornerRadius = 28.dp,
                                shadowElevation = 11.dp
                            )
                    ) {
                        NavigationBar(
                            containerColor = Color.Transparent,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets(0, 0, 0, 0)
                        ) {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.WorkspacePremium, contentDescription = stringResource(R.string.title_plans_billing)) },
                                label = { Text(if (showPlans) stringResource(R.string.nav_plans) else stringResource(R.string.nav_paywall)) },
                                modifier = Modifier.testTag("paywall_nav_plans")
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Person, contentDescription = stringResource(R.string.nav_profile_support)) },
                                label = { Text(stringResource(R.string.nav_profile_support)) },
                                modifier = Modifier.testTag("paywall_nav_profile")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    Box(
                        modifier = Modifier
                            .padding(10.dp)
                            .claySurface(
                                containerColor = MaterialTheme.colorScheme.surface,
                                cornerRadius = 28.dp,
                                shadowElevation = 10.dp
                            )
                    ) {
                        NavigationRail(containerColor = Color.Transparent) {
                            NavigationRailItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.WorkspacePremium, contentDescription = stringResource(R.string.title_plans_billing)) },
                                label = { Text(if (showPlans) stringResource(R.string.nav_plans) else stringResource(R.string.nav_paywall)) },
                                modifier = Modifier.testTag("paywall_nav_plans")
                            )
                            NavigationRailItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Person, contentDescription = stringResource(R.string.nav_profile_support)) },
                                label = { Text(stringResource(R.string.nav_profile)) },
                                modifier = Modifier.testTag("paywall_nav_profile")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (selectedTab == 0) {
                        if (!showPlans) {
                            PaywallIntroScreen(
                                plansLoaded = plansLoaded,
                                hasPublishedPlans = hasPublishedPlans,
                                trialUsed = trialUsed,
                                onViewPlans = { showPlans = true },
                                onSignOut = onSignOut
                            )
                        } else {
                            SubscriptionPlansScreen(
                                viewModel = viewModel,
                                billingManager = billingManager,
                                adManager = adManager,
                                isPaywallMode = true,
                                onSignOut = onSignOut,
                                onBack = { showPlans = false }
                            )
                        }
                    } else {
                        ProfileSettingsScreen(
                            viewModel = viewModel,
                            selectedLanguage = activeLanguage,
                            onOpenSubscription = {
                                showPlans = true
                                selectedTab = 0
                            },
                            onOpenAdmin = { },
                            onCheckForUpdates = onCheckForUpdates
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaywallIntroScreen(
    plansLoaded: Boolean,
    hasPublishedPlans: Boolean,
    trialUsed: Boolean,
    onViewPlans: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ClayCard(
            cornerRadius = 30.dp,
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("paywall_intro_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ClayIconOrb(
                    icon = Icons.Default.Lock,
                    contentDescription = stringResource(R.string.paywall_unlock_title),
                    accentColor = Sapphire800,
                    size = 64.dp
                )
                Text(
                    stringResource(R.string.paywall_unlock_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    stringResource(R.string.paywall_unlock_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        stringResource(R.string.paywall_feature_1),
                        stringResource(R.string.paywall_feature_2),
                        stringResource(R.string.paywall_feature_3),
                        stringResource(R.string.paywall_feature_4)
                    ).forEach { feature ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Emerald500,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(feature, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (plansLoaded && !hasPublishedPlans) {
                    ClayCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        cornerRadius = 16.dp,
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(R.string.paywall_plans_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Text(
                        if (trialUsed) {
                            stringResource(R.string.paywall_promo_returning)
                        } else {
                            stringResource(R.string.paywall_promo_new)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Sapphire800,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }

                ClayButton(
                    text = stringResource(R.string.action_view_plans),
                    containerColor = Sapphire800,
                    contentColor = Color.White,
                    onClick = onViewPlans,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paywall_view_plans_button")
                )

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paywall_intro_sign_out_button")
                ) {
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        }
    }
}

@Composable
private fun AccessGateScreen(
    icon: ImageVector,
    title: String,
    message: String,
    onSignOut: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ClayCard(
                cornerRadius = 30.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.widthIn(max = 480.dp)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ClayIconOrb(
                        icon = icon,
                        contentDescription = null,
                        accentColor = Coral500,
                        size = 64.dp
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    ClayButton(
                        text = stringResource(R.string.action_sign_out),
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        containerColor = Sapphire800,
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("access_gate_signout_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminPausedModuleView(
    moduleName: String,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        ClayCard(
            cornerRadius = 28.dp,
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ClayIconOrb(
                    icon = Icons.Default.PauseCircle,
                    contentDescription = null,
                    accentColor = Coral500,
                    size = 58.dp
                )
                Text(
                    text = stringResource(R.string.module_paused_title, moduleName),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.module_paused_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                ClayButton(
                    text = stringResource(R.string.action_back_dashboard),
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
