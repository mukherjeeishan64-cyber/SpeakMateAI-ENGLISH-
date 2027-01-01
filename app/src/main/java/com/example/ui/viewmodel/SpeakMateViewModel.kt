package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatMessage
import com.example.ai.AiVoiceSynthesisResult
import com.example.ai.FluencyXRayEvaluation
import com.example.ai.GeneratedLessonPayload
import com.example.ai.SpeakMateAiService
import com.example.ai.TutorReply
import com.example.ai.cleanTextForSpeech
import com.example.core.FirestoreUsageMonitor
import com.example.core.formatFirebaseAiError
import com.example.core.sanitizeTechnicalErrorText
import com.example.data.curriculum.AssessmentsCatalog
import com.example.data.curriculum.CurriculumLesson
import com.example.data.curriculum.VocabularyCatalog
import com.example.data.local.FirestoreCacheManager
import com.example.data.local.LocalAppPrefs
import com.example.data.local.LocalPrefsDataStore
import com.example.data.local.OfflineLessonDao
import com.example.data.local.OfflineLessonEntity
import com.example.data.model.AccessRole
import com.example.data.model.AdminAccount
import com.example.data.model.Announcement
import com.example.data.model.AppConfig
import com.example.data.model.CustomGrammar
import com.example.data.model.CustomLesson
import com.example.data.model.CustomVocabulary
import com.example.data.model.FluencyReport
import com.example.data.model.GeneratedLesson
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LessonProgress
import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentTransaction
import com.example.data.model.ReportedProblem
import com.example.data.model.SavedWord
import com.example.data.model.SubscriptionPlan
import com.example.data.model.TestResult
import com.example.data.model.TutorSession
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.data.remote.FamGatewayApiClient
import com.example.data.remote.SpeakMateRepository
import com.example.voice.VoiceEngine
import com.example.voice.containsBengaliScript
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "SpeakMateVM"
private const val STOP_TIMEOUT_MS = 5000L
private const val TUTOR_PERSIST_DEBOUNCE_MS = 2500L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiTaskState<out T> {
    data object Idle : AiTaskState<Nothing>
    data object Loading : AiTaskState<Nothing>
    data class Streaming(val partialText: String) : AiTaskState<Nothing>
    data class Success<T>(val data: T) : AiTaskState<T>
    data class Error(val message: String) : AiTaskState<Nothing>
}

data class TutorMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val replyDetails: TutorReply? = null
)

data class XRaySessionState(
    val topic: String = "Describe a memorable journey or achievement and why it mattered to you.",
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 60,
    val liveTranscript: String = "",
    val wordCount: Int = 0,
    val fillerCount: Int = 0,
    val estimatedWpm: Int = 0,
    val evaluationState: AiTaskState<FluencyReport> = AiTaskState.Idle
)

sealed interface PaymentFlowState {
    data object Idle : PaymentFlowState
    data class CreatingOrder(val planName: String) : PaymentFlowState
    data class AwaitingPayment(
        val order: FamGatewayApiClient.CreatedOrderResponse,
        val statusMessage: String = "Scan the QR code or tap a UPI app to pay."
    ) : PaymentFlowState
    data class Verifying(val orderId: String) : PaymentFlowState
    data class Success(
        val orderId: String,
        val tier: String,
        val utr: String,
        val expiresAtMs: Long?
    ) : PaymentFlowState
    data class Failed(
        val message: String,
        val orderId: String = "",
        val statusCode: String = "",
        val title: String = ""
    ) : PaymentFlowState
}

data class TrialEligibilityState(
    val loaded: Boolean = false,
    val eligible: Boolean = false,
    val trialUsed: Boolean = false,
    val ineligibilityReason: String = ""
)

class SpeakMateViewModel(
    private val repository: SpeakMateRepository,
    private val aiService: SpeakMateAiService,
    val voiceEngine: VoiceEngine,
    private val offlineDao: OfflineLessonDao,
    private val prefsDataStore: LocalPrefsDataStore,
    val currentUserId: String,
    initialDisplayName: String,
    initialPhotoUrl: String
) : ViewModel() {

    private fun safeUiMessage(raw: String?, fallback: String): String =
        sanitizeTechnicalErrorText(raw, fallback)

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Stream error", root)
                emit(UiState.Error(safeUiMessage(root.localizedMessage, "Unable to sync data right now. Please check your connection.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = initial
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow()

    val lessonProgressState: StateFlow<UiState<List<LessonProgress>>> =
        repository.observeLessonProgress(currentUserId).toUiStateFlow()

    val savedWordsState: StateFlow<UiState<List<SavedWord>>> =
        repository.observeSavedWords(currentUserId).toUiStateFlow()

    val tutorSessionsState: StateFlow<UiState<List<TutorSession>>> =
        repository.observeTutorSessions(currentUserId).toUiStateFlow()

    val fluencyReportsState: StateFlow<UiState<List<FluencyReport>>> =
        repository.observeFluencyReports(currentUserId).toUiStateFlow()

    val generatedLessonsState: StateFlow<UiState<List<GeneratedLesson>>> =
        repository.observeGeneratedLessons(currentUserId).toUiStateFlow()

    val testResultsState: StateFlow<UiState<List<TestResult>>> =
        repository.observeTestResults(currentUserId).toUiStateFlow()

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        repository.observeLeaderboard(currentUserId).toUiStateFlow()

    // Rarely changing public catalog & settings use TTL-cached one-shot reads instead of always-on listeners.
    private val _announcementsState = MutableStateFlow<UiState<List<Announcement>>>(
        repository.cache.loadFreshAnnouncements()?.let { UiState.Success(it) } ?: UiState.Loading
    )
    val announcementsState: StateFlow<UiState<List<Announcement>>> = _announcementsState.asStateFlow()

    private val _customLessonsState = MutableStateFlow<UiState<List<CustomLesson>>>(
        repository.cache.loadFreshCustomLessons()?.let { UiState.Success(it) } ?: UiState.Loading
    )
    val customLessonsState: StateFlow<UiState<List<CustomLesson>>> = _customLessonsState.asStateFlow()

    private val _customVocabState = MutableStateFlow<UiState<List<CustomVocabulary>>>(
        repository.cache.loadFreshCustomVocabulary()?.let { UiState.Success(it) } ?: UiState.Loading
    )
    val customVocabState: StateFlow<UiState<List<CustomVocabulary>>> = _customVocabState.asStateFlow()

    private val _customGrammarState = MutableStateFlow<UiState<List<CustomGrammar>>>(
        repository.cache.loadFreshCustomGrammar()?.let { UiState.Success(it) } ?: UiState.Loading
    )
    val customGrammarState: StateFlow<UiState<List<CustomGrammar>>> = _customGrammarState.asStateFlow()

    private val _appConfigState = MutableStateFlow<UiState<AppConfig?>>(
        repository.cache.loadFreshAppConfig()?.let { UiState.Success(it) } ?: UiState.Loading
    )
    val appConfigState: StateFlow<UiState<AppConfig?>> = _appConfigState.asStateFlow()

    val offlineLessons: StateFlow<List<OfflineLessonEntity>> =
        offlineDao.observeDownloadedLessons()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val offlineLessonIds: StateFlow<Set<String>> =
        offlineDao.observeDownloadedIds()
            .map { it.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val localPrefs: StateFlow<LocalAppPrefs> =
        prefsDataStore.prefsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LocalAppPrefs())

    private val _accessRole = MutableStateFlow(AccessRole.USER)
    val accessRole: StateFlow<AccessRole> = _accessRole.asStateFlow()

    val isAdmin: StateFlow<Boolean> = _accessRole
        .map { it.canAccessPanel }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isPrimaryAdmin: StateFlow<Boolean> = _accessRole
        .map { it.isPrimaryAdmin }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _adminUsersState = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminUsersState: StateFlow<List<UserProfile>> = _adminUsersState.asStateFlow()

    private val _adminReportsState = MutableStateFlow<List<ReportedProblem>>(emptyList())
    val adminReportsState: StateFlow<List<ReportedProblem>> = _adminReportsState.asStateFlow()

    private val _adminAccountsState = MutableStateFlow<List<AdminAccount>>(emptyList())
    val adminAccountsState: StateFlow<List<AdminAccount>> = _adminAccountsState.asStateFlow()

    private val _adminError = MutableStateFlow<String?>(null)
    val adminError: StateFlow<String?> = _adminError.asStateFlow()

    private val _adminRefreshing = MutableStateFlow(false)
    val adminRefreshing: StateFlow<Boolean> = _adminRefreshing.asStateFlow()

    // FamGateway Subscription & Payment Flows
    // Public plan display metadata is TTL-cached; user entitlement/orders stay server-verified.
    private val _subscriptionPlansState = MutableStateFlow<UiState<List<SubscriptionPlan>>>(
        repository.cache.loadFreshSubscriptionPlans()?.let { UiState.Success(it) } ?: UiState.Loading
    )
    val subscriptionPlansState: StateFlow<UiState<List<SubscriptionPlan>>> = _subscriptionPlansState.asStateFlow()

    val mySubscriptionState: StateFlow<UiState<UserSubscription?>> =
        repository.observeMySubscription(currentUserId).toUiStateFlow()

    val myPaymentOrdersState: StateFlow<UiState<List<PaymentOrder>>> =
        repository.observeMyPaymentOrders(currentUserId).toUiStateFlow()

    val myPaymentTransactionsState: StateFlow<UiState<List<PaymentTransaction>>> =
        repository.observeMyPaymentTransactions(currentUserId).toUiStateFlow()

    private val _paymentFlowState = MutableStateFlow<PaymentFlowState>(PaymentFlowState.Idle)
    val paymentFlowState: StateFlow<PaymentFlowState> = _paymentFlowState.asStateFlow()

    private val _trialEligibilityState = MutableStateFlow(TrialEligibilityState())
    val trialEligibilityState: StateFlow<TrialEligibilityState> = _trialEligibilityState.asStateFlow()

    private val _adminSubscriptionsState = MutableStateFlow<List<UserSubscription>>(emptyList())
    val adminSubscriptionsState: StateFlow<List<UserSubscription>> = _adminSubscriptionsState.asStateFlow()

    private val _adminPaymentOrdersState = MutableStateFlow<List<PaymentOrder>>(emptyList())
    val adminPaymentOrdersState: StateFlow<List<PaymentOrder>> = _adminPaymentOrdersState.asStateFlow()

    private val _adminPaymentTransactionsState = MutableStateFlow<List<PaymentTransaction>>(emptyList())
    val adminPaymentTransactionsState: StateFlow<List<PaymentTransaction>> = _adminPaymentTransactionsState.asStateFlow()

    private var paymentPollingJob: Job? = null
    private var adminSyncJob: Job? = null
    private var tutorPersistJob: Job? = null
    private var adminPanelActiveCount: Int = 0

    // Tutor Chat State
    private val _tutorMessages = MutableStateFlow<List<TutorMessage>>(emptyList())
    val tutorMessages: StateFlow<List<TutorMessage>> = _tutorMessages.asStateFlow()

    private val _tutorState = MutableStateFlow<AiTaskState<TutorReply>>(AiTaskState.Idle)
    val tutorState: StateFlow<AiTaskState<TutorReply>> = _tutorState.asStateFlow()

    private val _tutorScenario = MutableStateFlow("Daily life")
    val tutorScenario: StateFlow<String> = _tutorScenario.asStateFlow()

    private val _tutorDifficulty = MutableStateFlow("BEGINNER")
    val tutorDifficulty: StateFlow<String> = _tutorDifficulty.asStateFlow()

    val autoSpeakTutor: StateFlow<Boolean> = localPrefs
        .map { it.aiVoiceReplyEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val tutorHistory = mutableListOf<AiChatMessage>()
    private var activeTutorSessionId: String = ""
    private var aiVoiceJob: Job? = null

    // Live AI Voice Call State (SpeakX-style continuous call)
    private val _voiceCallState = MutableStateFlow(VoiceCallState())
    val voiceCallState: StateFlow<VoiceCallState> = _voiceCallState.asStateFlow()
    private val voiceCallHistory = mutableListOf<AiChatMessage>()
    private var voiceCallTimerJob: Job? = null
    private var voiceCallTurnJob: Job? = null

    // BetterSpeak-style Animated 3D AI Tutor State
    private val _animatedTutorState = MutableStateFlow(AnimatedTutorUiState())
    val animatedTutorState: StateFlow<AnimatedTutorUiState> = _animatedTutorState.asStateFlow()
    private val animatedTutorHistory = mutableListOf<AiChatMessage>()
    private var animatedTutorTurnJob: Job? = null

    // Fluency X-Ray State
    private val _xRayState = MutableStateFlow(XRaySessionState())
    val xRayState: StateFlow<XRaySessionState> = _xRayState.asStateFlow()
    private var xRayTimerJob: Job? = null

    // AI Lesson Generator State
    private val _lessonGenState = MutableStateFlow<AiTaskState<GeneratedLessonPayload>>(AiTaskState.Idle)
    val lessonGenState: StateFlow<AiTaskState<GeneratedLessonPayload>> = _lessonGenState.asStateFlow()

    // AI English Teacher State
    private val _teacherState = MutableStateFlow<AiTaskState<String>>(AiTaskState.Idle)
    val teacherState: StateFlow<AiTaskState<String>> = _teacherState.asStateFlow()

    // AI Grammar Assistant State
    private val _grammarAiState = MutableStateFlow<AiTaskState<String>>(AiTaskState.Idle)
    val grammarAiState: StateFlow<AiTaskState<String>> = _grammarAiState.asStateFlow()

    // Word Lookup Popup State
    private val _wordLookupState = MutableStateFlow<AiTaskState<Pair<String, String>>>(AiTaskState.Idle)
    val wordLookupState: StateFlow<AiTaskState<Pair<String, String>>> = _wordLookupState.asStateFlow()

    // Snackbar / Status feedback
    private val _actionFeedback = MutableStateFlow<String?>(null)
    val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfileExists(initialDisplayName, initialPhotoUrl)
            // Throttle startup server subscription checks so rapid reopens don't spam the backend.
            if (repository.cache.shouldSyncSubscription(currentUserId)) {
                FamGatewayApiClient.syncMySubscription().onSuccess { sync ->
                    repository.cache.markSubscriptionSynced(currentUserId)
                    applySubscriptionSync(sync)
                }.onFailure {
                    val sub = (mySubscriptionState.value as? UiState.Success)?.data
                    val usedTrial = sub?.trialUsed == true
                    _trialEligibilityState.value = TrialEligibilityState(
                        loaded = true,
                        eligible = false,
                        trialUsed = usedTrial,
                        ineligibilityReason = if (usedTrial) "trial_already_used" else "sync_unavailable"
                    )
                }
            }
            // Only verify access role on launch; do NOT attach heavy admin listeners until Admin panel opens!
            val role = repository.checkUserAccessRole(currentUserId)
            _accessRole.value = role
            if (role.isPrimaryAdmin) {
                refreshPaidCatalogData(forceRefresh = false)
            }
        }
        // Load public dashboard catalog & settings from TTL cache (zero reads when fresh)
        refreshCatalogData(forceRefresh = false)
        viewModelScope.launch {
            localPrefs.collect { prefs ->
                voiceEngine.setSpeechRate(prefs.speechSpeed)
                if (prefs.preferredVoiceName.isNotBlank()) {
                    voiceEngine.setVoice(prefs.preferredVoiceName)
                }
            }
        }
        viewModelScope.launch {
            voiceEngine.partialTranscript.collect { text ->
                if (_xRayState.value.isRunning) {
                    updateLiveXRayTelemetry(text)
                }
            }
        }
        seedWelcomeTutorMessage()
    }

    fun refreshCatalogData(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            launch { refreshAnnouncements(forceRefresh) }
            launch { refreshAppConfig(forceRefresh) }
            launch { refreshSubscriptionPlans(forceRefresh) }
            if (hasActiveSubscriptionAccess()) {
                launch { refreshCustomLessons(forceRefresh) }
                launch { refreshCustomVocabulary(forceRefresh) }
                launch { refreshCustomGrammar(forceRefresh) }
            }
        }
    }

    private fun refreshPaidCatalogData(forceRefresh: Boolean = false, verifiedEntitled: Boolean = false) {
        viewModelScope.launch {
            launch { refreshCustomLessons(forceRefresh, verifiedEntitled) }
            launch { refreshCustomVocabulary(forceRefresh, verifiedEntitled) }
            launch { refreshCustomGrammar(forceRefresh, verifiedEntitled) }
        }
    }

    fun refreshAnnouncements(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            repository.fetchAnnouncements(forceRefresh).onSuccess {
                _announcementsState.value = UiState.Success(it)
            }.onFailure { err ->
                if (_announcementsState.value !is UiState.Success) {
                    _announcementsState.value = UiState.Error(safeUiMessage(err.localizedMessage, "Unable to load announcements."))
                }
            }
        }
    }

    fun refreshAppConfig(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            repository.fetchAppConfig(forceRefresh).onSuccess {
                _appConfigState.value = UiState.Success(it)
            }.onFailure { err ->
                if (_appConfigState.value !is UiState.Success) {
                    _appConfigState.value = UiState.Error(safeUiMessage(err.localizedMessage, "Unable to load app settings."))
                }
            }
        }
    }

    fun refreshCustomLessons(forceRefresh: Boolean = false, verifiedEntitled: Boolean = false) {
        if (!verifiedEntitled && !hasActiveSubscriptionAccess()) return
        viewModelScope.launch {
            repository.fetchCustomLessons(
                forceRefresh = forceRefresh,
                includeDrafts = isPrimaryAdmin.value
            ).onSuccess {
                _customLessonsState.value = UiState.Success(it)
            }.onFailure { err ->
                if (_customLessonsState.value !is UiState.Success) {
                    _customLessonsState.value = UiState.Error(safeUiMessage(err.localizedMessage, "Unable to load custom lessons."))
                }
            }
        }
    }

    fun refreshCustomVocabulary(forceRefresh: Boolean = false, verifiedEntitled: Boolean = false) {
        if (!verifiedEntitled && !hasActiveSubscriptionAccess()) return
        viewModelScope.launch {
            repository.fetchCustomVocabulary(forceRefresh).onSuccess {
                _customVocabState.value = UiState.Success(it)
            }.onFailure { err ->
                if (_customVocabState.value !is UiState.Success) {
                    _customVocabState.value = UiState.Error(safeUiMessage(err.localizedMessage, "Unable to load custom vocabulary."))
                }
            }
        }
    }

    fun refreshCustomGrammar(forceRefresh: Boolean = false, verifiedEntitled: Boolean = false) {
        if (!verifiedEntitled && !hasActiveSubscriptionAccess()) return
        viewModelScope.launch {
            repository.fetchCustomGrammar(forceRefresh).onSuccess {
                _customGrammarState.value = UiState.Success(it)
            }.onFailure { err ->
                if (_customGrammarState.value !is UiState.Success) {
                    _customGrammarState.value = UiState.Error(safeUiMessage(err.localizedMessage, "Unable to load grammar notes."))
                }
            }
        }
    }

    fun refreshSubscriptionPlans(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            repository.fetchSubscriptionPlans(forceRefresh).onSuccess {
                _subscriptionPlansState.value = UiState.Success(it)
            }.onFailure { err ->
                if (_subscriptionPlansState.value !is UiState.Success) {
                    _subscriptionPlansState.value = UiState.Error(safeUiMessage(err.localizedMessage, "Unable to load plans."))
                }
            }
        }
    }

    /** Lazy lifecycle hook called when AdminDashboardScreen enters composition. */
    fun onEnterAdminPanel() {
        adminPanelActiveCount++
        if (_accessRole.value.canAccessPanel && (adminSyncJob == null || adminSyncJob?.isActive != true)) {
            startAdminSync()
            refreshCatalogData(forceRefresh = false)
        }
    }

    /** Cancels all heavy admin listeners immediately when leaving AdminDashboardScreen. */
    fun onExitAdminPanel() {
        adminPanelActiveCount = (adminPanelActiveCount - 1).coerceAtLeast(0)
        if (adminPanelActiveCount == 0) {
            adminSyncJob?.cancel()
            adminSyncJob = null
        }
    }

    private fun startAdminSync() {
        adminSyncJob?.cancel()
        adminSyncJob = viewModelScope.launch {
            launch {
                repository.observeAllUsersForAdmin(currentUserId, pageSize = 100L)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Admin users stream error", err)
                        _adminError.value = safeUiMessage(err.localizedMessage, "Unable to sync learners list.")
                    }
                    .collect {
                        _adminError.value = null
                        _adminUsersState.value = it
                    }
            }
            launch {
                repository.observeAllReportedProblemsForAdmin(currentUserId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Admin reports stream error", err)
                        _adminError.value = safeUiMessage(err.localizedMessage, "Unable to sync user reports.")
                    }
                    .collect { _adminReportsState.value = it }
            }
            launch {
                repository.observeAdminsForAdmin(currentUserId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Admin accounts stream error", err)
                        _adminError.value = safeUiMessage(err.localizedMessage, "Unable to sync staff roles.")
                    }
                    .collect { _adminAccountsState.value = it }
            }
            launch {
                repository.observeAllSubscriptions(currentUserId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Admin subscriptions stream error", err)
                    }
                    .collect { _adminSubscriptionsState.value = it }
            }
            launch {
                repository.observeAllPaymentOrders(currentUserId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Admin payment orders stream error", err)
                    }
                    .collect { _adminPaymentOrdersState.value = it }
            }
            launch {
                repository.observeAllPaymentTransactions(currentUserId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Admin payment transactions stream error", err)
                    }
                    .collect { _adminPaymentTransactionsState.value = it }
            }
        }
    }

    fun refreshAdminData() {
        viewModelScope.launch {
            _adminRefreshing.value = true
            _adminError.value = null
            try {
                val role = repository.checkUserAccessRole(currentUserId, forceRefresh = true)
                _accessRole.value = role
                if (role.canAccessPanel) {
                    startAdminSync()
                    refreshCatalogData(forceRefresh = true)
                    _actionFeedback.value = if (role.isPrimaryAdmin) {
                        "Admin Control Center synced with cloud."
                    } else {
                        "Staff Moderation Center synced with cloud."
                    }
                } else {
                    _adminError.value = "Control Center access could not be verified for this account."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _adminError.value = safeUiMessage(e.localizedMessage, "Failed to refresh console.")
            } finally {
                delay(250L)
                _adminRefreshing.value = false
            }
        }
    }

    fun getFirestoreUsageReportText(): String = FirestoreUsageMonitor.buildReport().toReadableText()

    fun resetFirestoreUsageReport() {
        FirestoreUsageMonitor.reset()
        _actionFeedback.value = "Firestore diagnostic counters reset."
    }

    fun clearAdminError() {
        _adminError.value = null
    }

    fun clearFeedback() {
        _actionFeedback.value = null
    }

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun effectiveAppConfig(): AppConfig =
        (appConfigState.value as? UiState.Success)?.data ?: AppConfig()

    private fun effectiveFastMode(prefs: LocalAppPrefs): Boolean =
        if (effectiveAppConfig().forceFastAiMode) true else prefs.fastAiMode

    private fun effectiveCoachStyle(prefs: LocalAppPrefs): String {
        val adminStyle = effectiveAppConfig().defaultCoachStyle
        return if (
            (prefs.aiCoachStyle == "ADVANCED_COACH" || prefs.aiCoachStyle == "FRIENDLY") &&
            adminStyle in setOf("FRIENDLY", "STRICT", "IELTS", "BUSINESS")
        ) {
            adminStyle
        } else {
            prefs.aiCoachStyle
        }
    }

    private fun applySubscriptionSync(sync: FamGatewayApiClient.SubscriptionSyncResult) {
        _trialEligibilityState.value = TrialEligibilityState(
            loaded = true,
            eligible = sync.trialEligible,
            trialUsed = sync.trialUsed,
            ineligibilityReason = sync.trialIneligibilityReason
        )
        if (sync.premiumActive) {
            refreshPaidCatalogData(forceRefresh = false)
        }
    }

    fun isEffectivePremiumActive(profile: UserProfile? = (profileState.value as? UiState.Success)?.data): Boolean {
        val sub = (mySubscriptionState.value as? UiState.Success)?.data
        val activeFlag = sub?.isEffectivelyActive ?: (profile?.premiumActive == true)
        val tier = sub?.tier?.takeIf { it.isNotBlank() } ?: profile?.subscriptionTier ?: "NONE"
        val expiresMs = sub?.effectiveEndDate?.toDate()?.time ?: profile?.subscriptionExpiresAt?.toDate()?.time
        return FirestoreCacheManager.isSubscriptionStillValid(activeFlag, expiresMs, tier = tier)
    }

    fun hasActiveSubscriptionAccess(profile: UserProfile? = (profileState.value as? UiState.Success)?.data): Boolean {
        return isPrimaryAdmin.value || isEffectivePremiumActive(profile)
    }

    private fun requireSubscriptionMessage(): String =
        "An active One-Day Trial or Premium plan is required to use SpeakMate AI. Visit Plans to unlock access."

    // --- Onboarding & Profile ---
    fun completeOnboardingProfile(
        username: String,
        nativeLanguage: String,
        goals: List<String>,
        dailyMinutes: Int,
        cefrLevel: String,
        photoUri: String,
        placementCompleted: Boolean
    ) {
        viewModelScope.launch {
            val cleanName = username.trim().let { if (it.length >= 2) it else "Learner" }.take(40)
            val fields = mapOf(
                "username" to cleanName,
                "nativeLanguage" to nativeLanguage,
                "learningGoals" to goals.take(10),
                "dailyGoalMinutes" to dailyMinutes.coerceIn(5, 180).toLong(),
                "cefrLevel" to cefrLevel,
                "photoUri" to photoUri.take(1000),
                "onboardingDone" to true
            )
            val res = repository.updateProfileFields(fields, knownCurrent = (profileState.value as? UiState.Success)?.data)
            if (res.isSuccess && placementCompleted) {
                repository.recordActivity("ONBOARDING_PLACEMENT", "onboarding")
            }
            _actionFeedback.value = if (res.isSuccess) {
                "Personalized $cefrLevel learning path ready!"
            } else {
                safeUiMessage(res.exceptionOrNull()?.localizedMessage, "Failed to save profile. Please try again.")
            }
        }
    }

    fun updateSettingsProfile(
        username: String? = null,
        nativeLanguage: String? = null,
        dailyMinutes: Int? = null,
        cefrLevel: String? = null,
        photoUri: String? = null,
        leaderboardOptIn: Boolean? = null,
        reminderEnabled: Boolean? = null,
        reminderHour: Int? = null,
        reminderMinute: Int? = null
    ) {
        viewModelScope.launch {
            val map = mutableMapOf<String, Any?>()
            if (username != null) {
                val trimmed = username.trim()
                if (trimmed.length < 2) {
                    _actionFeedback.value = "Display name must be at least 2 characters."
                    return@launch
                }
                map["username"] = trimmed.take(40)
            }
            nativeLanguage?.let { map["nativeLanguage"] = it }
            dailyMinutes?.let { map["dailyGoalMinutes"] = it.coerceIn(5, 180).toLong() }
            cefrLevel?.let { map["cefrLevel"] = it }
            photoUri?.let { map["photoUri"] = it.take(1000) }
            leaderboardOptIn?.let { map["leaderboardOptIn"] = it }
            reminderEnabled?.let { map["reminderEnabled"] = it }
            reminderHour?.let { map["reminderHour"] = it.coerceIn(0, 23).toLong() }
            reminderMinute?.let { map["reminderMinute"] = it.coerceIn(0, 59).toLong() }

            val currentProfile = (profileState.value as? UiState.Success)?.data
            val res = repository.updateProfileFields(map, knownCurrent = currentProfile)
            if (res.isSuccess && leaderboardOptIn != null) {
                if (leaderboardOptIn) {
                    repository.syncLeaderboardEntry()
                } else {
                    repository.removeLeaderboardEntry(currentUserId)
                }
            }
            if (res.isFailure) {
                _actionFeedback.value = safeUiMessage(res.exceptionOrNull()?.localizedMessage, "Update failed. Please try again.")
            }
        }
    }

    fun updateVoicePreferences(voiceName: String, speed: Float) {
        viewModelScope.launch {
            prefsDataStore.setVoiceSettings(voiceName, speed)
            repository.updateProfileFields(
                mapOf(
                    "preferredVoiceName" to voiceName.take(100),
                    "speechSpeed" to speed.coerceIn(0.5f, 2.0f).toDouble()
                ),
                knownCurrent = (profileState.value as? UiState.Success)?.data
            )
        }
    }

    fun setThemePreference(mode: String, dynamicColors: Boolean) {
        viewModelScope.launch {
            prefsDataStore.setThemeMode(mode)
            prefsDataStore.setDynamicColors(dynamicColors)
        }
    }

    fun setAppLanguage(language: com.example.core.AppLanguage) {
        viewModelScope.launch {
            val currentCode = localPrefs.value.appLanguage
            val currentProfile = (profileState.value as? UiState.Success)?.data
            val alreadySelected = currentCode.isNotBlank() &&
                com.example.core.AppLanguage.fromCode(currentCode) == language
            if (!alreadySelected) {
                prefsDataStore.setAppLanguage(language.code)
            }
            if (currentProfile != null && currentProfile.nativeLanguage != language.aiLanguageName) {
                repository.updateProfileFields(
                    mapOf("nativeLanguage" to language.aiLanguageName),
                    knownCurrent = currentProfile
                )
            }
            if (!alreadySelected) {
                _actionFeedback.value = when (language) {
                    com.example.core.AppLanguage.BENGALI -> "ভাষা পরিবর্তিত হয়েছে: বাংলা"
                    com.example.core.AppLanguage.HINDI -> "भाषा बदल दी गई है: हिन्दी"
                    com.example.core.AppLanguage.ENGLISH -> "Language switched to English"
                }
            }
        }
    }

    fun setLearningLanguage(language: com.example.core.LearningLanguage) {
        viewModelScope.launch {
            val current = effectiveLearningLanguage()
            prefsDataStore.setLearningLanguage(language.code)
            if (current != language) {
                tutorHistory.clear()
                activeTutorSessionId = ""
                voiceCallHistory.clear()
                seedWelcomeTutorMessage()
                val appLang = effectiveAppLanguage()
                _actionFeedback.value = when (language) {
                    com.example.core.LearningLanguage.HINDI -> when (appLang) {
                        com.example.core.AppLanguage.BENGALI -> "শেখার ভাষা: हिन्दी (ব্যাখ্যা বাংলায়)"
                        com.example.core.AppLanguage.HINDI -> "सीखने की भाषा: हिन्दी"
                        com.example.core.AppLanguage.ENGLISH -> "Learning language switched to Hindi (हिन्दी)"
                    }
                    com.example.core.LearningLanguage.BENGALI -> when (appLang) {
                        com.example.core.AppLanguage.BENGALI -> "শেখার ভাষা: বাংলা"
                        com.example.core.AppLanguage.HINDI -> "सीखने की भाषा: বাংলা (व्याख्या हिन्दी में)"
                        com.example.core.AppLanguage.ENGLISH -> "Learning language switched to Bengali (বাংলা)"
                    }
                    com.example.core.LearningLanguage.ENGLISH -> when (appLang) {
                        com.example.core.AppLanguage.BENGALI -> "শেখার ভাষা: English (ব্যাখ্যা বাংলায়)"
                        com.example.core.AppLanguage.HINDI -> "सीखने की भाषा: English (व्याख्या हिन्दी में)"
                        com.example.core.AppLanguage.ENGLISH -> "Learning language switched to English"
                    }
                }
            }
        }
    }

    internal fun effectiveAppLanguage(): com.example.core.AppLanguage {
        val savedCode = localPrefs.value.appLanguage
        if (savedCode.isNotBlank()) {
            return com.example.core.AppLanguage.fromCode(savedCode)
        }
        val profileLang = (profileState.value as? UiState.Success)?.data?.nativeLanguage
        return com.example.core.AppLanguage.fromCode(profileLang)
    }

    internal fun effectiveLearningLanguage(): com.example.core.LearningLanguage {
        return com.example.core.LearningLanguage.fromCode(localPrefs.value.learningLanguage)
    }

    private fun effectiveLearningLanguageName(): String {
        return effectiveLearningLanguage().aiLanguageName
    }

    private fun effectiveAiLanguageName(profile: UserProfile?): String {
        val savedCode = localPrefs.value.appLanguage
        if (savedCode.isNotBlank()) {
            return com.example.core.AppLanguage.fromCode(savedCode).aiLanguageName
        }
        return profile?.nativeLanguage?.takeIf { it.isNotBlank() } ?: "Bengali"
    }

    fun updateSubscriptionFromBilling(active: Boolean, tier: String) {
        // Premium entitlement fields are locked to server-verified writes in Firestore rules.
        // Kept for compatibility with BillingManager without writing directly from the client.
        Log.i(TAG, "Client-side billing entitlement callback ignored (server-verification enforced): active=$active tier=$tier")
    }

    // --- FamGateway UPI Subscription Checkout ---
    fun startUpiPurchase(plan: SubscriptionPlan) {
        if (!plan.isPublished) {
            _paymentFlowState.value = PaymentFlowState.Failed("This plan is temporarily unavailable. Please pick a published plan.")
            return
        }
        paymentPollingJob?.cancel()
        _paymentFlowState.value = PaymentFlowState.CreatingOrder(plan.name)
        viewModelScope.launch {
            val res = FamGatewayApiClient.createOrder(plan.planId.ifBlank { plan.id })
            res.onSuccess { order ->
                _paymentFlowState.value = PaymentFlowState.AwaitingPayment(
                    order = order,
                    statusMessage = FamGatewayApiClient.PaymentStatusUiMessages.PENDING
                )
                startPublicStatusPolling(order)
            }.onFailure { err ->
                when (err) {
                    is FamGatewayApiClient.PendingOrderConflictException -> {
                        when (err.status) {
                            "PAID" -> {
                                repository.cache.invalidateSubscriptionState(currentUserId)
                                refreshSubscriptionStatus(force = true)
                                _paymentFlowState.value = PaymentFlowState.Success(
                                    orderId = err.orderId,
                                    tier = err.tier.ifBlank { plan.tier },
                                    utr = err.utr,
                                    expiresAtMs = err.expiresAtMs
                                )
                                _actionFeedback.value = FamGatewayApiClient.PaymentStatusUiMessages.PAID
                            }
                            "PENDING" -> {
                                if (err.existingOrder != null) {
                                    _paymentFlowState.value = PaymentFlowState.AwaitingPayment(
                                        order = err.existingOrder,
                                        statusMessage = FamGatewayApiClient.PaymentStatusUiMessages.PENDING
                                    )
                                    startPublicStatusPolling(err.existingOrder)
                                } else {
                                    _paymentFlowState.value = PaymentFlowState.Failed(
                                        message = FamGatewayApiClient.PaymentStatusUiMessages.PENDING,
                                        orderId = err.orderId,
                                        statusCode = "PENDING",
                                        title = "Payment Awaiting Confirmation"
                                    )
                                }
                            }
                            "PROCESSING" -> {
                                _paymentFlowState.value = PaymentFlowState.Failed(
                                    message = FamGatewayApiClient.PaymentStatusUiMessages.PROCESSING,
                                    orderId = err.orderId,
                                    statusCode = "PROCESSING",
                                    title = "Payment Confirmation Pending"
                                )
                            }
                            "EXPIRED" -> {
                                _paymentFlowState.value = PaymentFlowState.Failed(
                                    message = FamGatewayApiClient.PaymentStatusUiMessages.EXPIRED,
                                    orderId = "",
                                    statusCode = "EXPIRED",
                                    title = "Payment Session Expired"
                                )
                            }
                            "FAILED" -> {
                                _paymentFlowState.value = PaymentFlowState.Failed(
                                    message = FamGatewayApiClient.PaymentStatusUiMessages.FAILED,
                                    orderId = "",
                                    statusCode = "FAILED",
                                    title = "Payment Unsuccessful"
                                )
                            }
                            else -> {
                                _paymentFlowState.value = PaymentFlowState.Failed(
                                    message = safeUiMessage(err.localizedMessage, "Could not start UPI checkout. Please try again.")
                                )
                            }
                        }
                    }
                    else -> {
                        _paymentFlowState.value = PaymentFlowState.Failed(
                            message = safeUiMessage(err.localizedMessage, "Could not start UPI checkout. Please try again.")
                        )
                    }
                }
            }
        }
    }

    private fun startPublicStatusPolling(order: FamGatewayApiClient.CreatedOrderResponse) {
        paymentPollingJob?.cancel()
        paymentPollingJob = viewModelScope.launch {
            val deadline = order.expiresAtMs.coerceAtLeast(System.currentTimeMillis() + 60_000L)
            while (System.currentTimeMillis() < deadline) {
                delay(4_000L)
                val poll = FamGatewayApiClient.pollPublicStatus(order.orderId).getOrNull() ?: continue
                when (poll.status) {
                    "success", "completed", "paid", "expired", "failed" -> {
                        // NEVER grant Premium directly from polling — trigger authoritative server verify
                        // so server reconciles PAID / EXPIRED / FAILED and releases locks safely.
                        verifyActiveOrderNow(order.orderId)
                        return@launch
                    }
                    "processing", "in_progress", "verifying", "authorized", "initiated" -> {
                        val current = _paymentFlowState.value
                        if (current is PaymentFlowState.AwaitingPayment && current.order.orderId == order.orderId) {
                            _paymentFlowState.value = current.copy(
                                statusMessage = FamGatewayApiClient.PaymentStatusUiMessages.PROCESSING
                            )
                        }
                    }
                }
            }
            // Reconcile server-side when timer elapses instead of assuming client-side expiry.
            verifyActiveOrderNow(order.orderId)
        }
    }

    fun verifyActiveOrderNow(orderId: String) {
        if (orderId.isBlank()) return
        paymentPollingJob?.cancel()
        _paymentFlowState.value = PaymentFlowState.Verifying(orderId)
        viewModelScope.launch {
            val res = FamGatewayApiClient.verifyOrder(orderId)
            res.onSuccess { v ->
                when (v.status) {
                    "PAID" -> {
                        repository.cache.invalidateSubscriptionState(currentUserId)
                        refreshSubscriptionStatus(force = true)
                        _paymentFlowState.value = PaymentFlowState.Success(
                            orderId = v.orderId,
                            tier = v.tier.ifBlank { "PREMIUM_MONTHLY" },
                            utr = v.utr,
                            expiresAtMs = v.expiresAtMs
                        )
                        _actionFeedback.value = FamGatewayApiClient.PaymentStatusUiMessages.PAID
                    }
                    "PROCESSING" -> {
                        _paymentFlowState.value = PaymentFlowState.Failed(
                            message = v.message.ifBlank { FamGatewayApiClient.PaymentStatusUiMessages.PROCESSING },
                            orderId = orderId,
                            statusCode = "PROCESSING",
                            title = "Payment Confirmation Pending"
                        )
                    }
                    "EXPIRED" -> {
                        _paymentFlowState.value = PaymentFlowState.Failed(
                            message = v.message.ifBlank { FamGatewayApiClient.PaymentStatusUiMessages.EXPIRED },
                            orderId = "",
                            statusCode = "EXPIRED",
                            title = "Payment Session Expired"
                        )
                    }
                    "FAILED" -> {
                        _paymentFlowState.value = PaymentFlowState.Failed(
                            message = v.message.ifBlank { FamGatewayApiClient.PaymentStatusUiMessages.FAILED },
                            orderId = "",
                            statusCode = "FAILED",
                            title = "Payment Unsuccessful"
                        )
                    }
                    else -> {
                        _paymentFlowState.value = PaymentFlowState.Failed(
                            message = v.message.ifBlank { FamGatewayApiClient.PaymentStatusUiMessages.PENDING },
                            orderId = orderId,
                            statusCode = "PENDING",
                            title = "Payment Awaiting Confirmation"
                        )
                    }
                }
            }.onFailure { err ->
                when (err) {
                    is FamGatewayApiClient.PendingOrderConflictException -> {
                        when (err.status) {
                            "EXPIRED" -> _paymentFlowState.value = PaymentFlowState.Failed(
                                message = FamGatewayApiClient.PaymentStatusUiMessages.EXPIRED,
                                orderId = "",
                                statusCode = "EXPIRED",
                                title = "Payment Session Expired"
                            )
                            "FAILED" -> _paymentFlowState.value = PaymentFlowState.Failed(
                                message = FamGatewayApiClient.PaymentStatusUiMessages.FAILED,
                                orderId = "",
                                statusCode = "FAILED",
                                title = "Payment Unsuccessful"
                            )
                            "PROCESSING" -> _paymentFlowState.value = PaymentFlowState.Failed(
                                message = FamGatewayApiClient.PaymentStatusUiMessages.PROCESSING,
                                orderId = orderId,
                                statusCode = "PROCESSING",
                                title = "Payment Confirmation Pending"
                            )
                            else -> _paymentFlowState.value = PaymentFlowState.Failed(
                                message = safeUiMessage(err.localizedMessage, FamGatewayApiClient.PaymentStatusUiMessages.PENDING),
                                orderId = orderId,
                                statusCode = err.status
                            )
                        }
                    }
                    else -> {
                        _paymentFlowState.value = PaymentFlowState.Failed(
                            message = safeUiMessage(err.localizedMessage, "Could not verify payment right now."),
                            orderId = orderId
                        )
                    }
                }
            }
        }
    }

    fun refreshSubscriptionStatus(force: Boolean = true) {
        viewModelScope.launch {
            if (!repository.cache.shouldSyncSubscription(currentUserId, force = force)) {
                return@launch
            }
            val res = FamGatewayApiClient.syncMySubscription()
            res.onSuccess { sync ->
                repository.cache.markSubscriptionSynced(currentUserId)
                applySubscriptionSync(sync)
                _actionFeedback.value = if (sync.premiumActive) {
                    "Subscription synced and active."
                } else {
                    "Subscription status up to date."
                }
            }.onFailure {
                val sub = (mySubscriptionState.value as? UiState.Success)?.data
                val usedTrial = sub?.trialUsed == true
                if (!_trialEligibilityState.value.loaded || usedTrial) {
                    _trialEligibilityState.value = TrialEligibilityState(
                        loaded = true,
                        eligible = false,
                        trialUsed = usedTrial,
                        ineligibilityReason = if (usedTrial) "trial_already_used" else "sync_unavailable"
                    )
                }
            }
        }
    }

    fun cancelPaymentFlow() {
        paymentPollingJob?.cancel()
        _paymentFlowState.value = PaymentFlowState.Idle
    }

    // --- AI Speaking Tutor ---
    private fun seedWelcomeTutorMessage() {
        val scenario = _tutorScenario.value
        val learningLang = effectiveLearningLanguage()
        val explanationLang = effectiveAppLanguage()
        val greeting = when (learningLang) {
            com.example.core.LearningLanguage.HINDI -> when (scenario) {
                "Job interviews" -> "नमस्ते! आपके मॉक इंटरव्यू अभ्यास में स्वागत है। कृपया अपने बारे में थोड़ा बताइए। (Namaste! Apne baare mein thoda bataiye.)"
                "Travelling" -> "नमस्ते! मान लीजिए हम नई दिल्ली स्टेशन पर हैं। आज आप कहाँ जाना चाहते हैं? (Aaj aap kahan jaana chahte hain?)"
                "Restaurants" -> "शुभ संध्या! SpeakMate रेस्टोरेंट में आपका स्वागत है। आप क्या ऑर्डर करना चाहेंगे? (Aap kya order karna chahenge?)"
                "Business English" -> "सुप्रभात! चलिए आज की मीटिंग शुरू करते हैं। इस हफ्ते आप किस काम पर ध्यान दे रहे हैं? (Is hafte aap kis kaam par dhyan de rahe hain?)"
                else -> "नमस्ते! मैं SpeakMate हूँ, आपका AI हिन्दी ट्यूटर। आपका दिन कैसा चल रहा है? (Aapka din kaisa chal raha hai?)"
            }
            com.example.core.LearningLanguage.BENGALI -> when (scenario) {
                "Job interviews" -> "নমস্কার! আপনার মক ইন্টারভিউ অনুশীলনে স্বাগতম। দয়া করে নিজের সম্পর্কে একটু বলুন। (Nomoshkar! Nijer shomporke ek-tu bolun.)"
                "Travelling" -> "নমস্কার! ধরুন আমরা হাওড়া স্টেশনে আছি। আজ আপনি কোথায় যেতে চান? (Aaj aapni kothaay jete chaan?)"
                "Restaurants" -> "শুভ সন্ধ্যা! SpeakMate রেস্টোরেন্টে স্বাগতম। আপনি কী অর্ডার করতে চান? (Aapni ki order korte chaan?)"
                "Business English" -> "সুপ্রভাত! চলুন আজকের মিটিং শুরু করি। এই সপ্তাহে আপনি কোন কাজে মনোযোগ দিচ্ছেন?"
                else -> "নমস্কার! আমি SpeakMate, আপনার AI বাংলা টিউটর। আজ আপনার দিনটা কেমন যাচ্ছে? (Aaj aapnaar din-taa kemon jaachhe?)"
            }
            com.example.core.LearningLanguage.ENGLISH -> when (scenario) {
                "Job interviews" -> "Hello! Welcome to your mock interview practice. Tell me a little about yourself and your goals."
                "Travelling" -> "Hi there! Imagine we just arrived at Heathrow Airport. Where are you traveling today?"
                "Restaurants" -> "Good evening! Welcome to SpeakMate Bistro. Would you like to see the menu or hear today's specials?"
                "Business English" -> "Good morning! Let's start our weekly project sync. What milestone are you focusing on this week?"
                else -> "Hello! I'm SpeakMate, your AI English tutor. How has your day been so far?"
            }
        }
        val helperNote = when (learningLang) {
            com.example.core.LearningLanguage.HINDI -> when (explanationLang) {
                com.example.core.AppLanguage.BENGALI -> "সহজে হিন্দি অনুশীলন শুরু করুন—বাংলায় লিখলেও বা হিন্দিতে বললেও আমি বাংলায় ব্যাখ্যা করব।"
                com.example.core.AppLanguage.HINDI -> "आसानी से शुरुआत करें—अपने बारे में या अपने दिन के बारे में कुछ वाक्य बोलें।"
                com.example.core.AppLanguage.ENGLISH -> "Start easily—speak or type in Hindi (or ask in English) and I will explain in English."
            }
            com.example.core.LearningLanguage.BENGALI -> when (explanationLang) {
                com.example.core.AppLanguage.BENGALI -> "সহজে বাংলা অনুশীলন শুরু করুন—আপনার দিনটি কেমন যাচ্ছে তা লিখুন বা বলুন।"
                com.example.core.AppLanguage.HINDI -> "आसानी से बांग्ला अभ्यास शुरू करें—हिन्दी में पूछें या बांग्ला में बोलें, मैं हिन्दी में समझाऊँगा।"
                com.example.core.AppLanguage.ENGLISH -> "Start easily—speak or type in Bengali (or ask in English) and I will explain in English."
            }
            com.example.core.LearningLanguage.ENGLISH -> when (explanationLang) {
                com.example.core.AppLanguage.BENGALI -> "সহজে শুরু করুন—আপনার নিজের সম্পর্কে বা আজকের দিনটি কেমন যাচ্ছে বলুন।"
                com.example.core.AppLanguage.HINDI -> "आसानी से शुरू करें—अपने बारे में या आज के दिन के बारे में अंग्रेजी में बताएं।"
                com.example.core.AppLanguage.ENGLISH -> "Start easily—tell me about yourself or how your day is going."
            }
        }
        val suggestions = when (learningLang) {
            com.example.core.LearningLanguage.HINDI -> listOf(
                "मेरा दिन बहुत अच्छा रहा! (Mera din bahut accha raha!)",
                "मैं हिन्दी बोलना सीख रहा हूँ। (Main Hindi bolna seekh raha hoon.)",
                "क्या हम बाज़ार में बातचीत का अभ्यास कर सकते हैं?"
            )
            com.example.core.LearningLanguage.BENGALI -> listOf(
                "আজ আমার দিনটা খুব ভালো কেটেছে! (Aaj aamaar din-taa khub bhaalo ketechhe!)",
                "আমি বাংলা বলতে শিখছি। (Aami Bangla bolte shikh-chhi.)",
                "আমরা কি বাজারে কথোপকথন অনুশীলন করতে পারি?"
            )
            com.example.core.LearningLanguage.ENGLISH -> listOf(
                "My day has been productive so far!",
                "I'm a bit tired, but excited to practice English.",
                "Can we practice polite conversation?"
            )
        }
        _tutorMessages.value = listOf(
            TutorMessage(
                id = "welcome_${System.currentTimeMillis()}",
                fromUser = false,
                text = greeting,
                replyDetails = TutorReply(
                    conversationalReply = greeting,
                    hasMistake = false,
                    intendedSentence = "",
                    originalSentence = "",
                    correctedSentence = "",
                    mistakeExplanation = "",
                    bengaliExplanation = helperNote,
                    naturalAlternative = "",
                    fluencyTip = "Tap the mic button to speak naturally, or tap a suggested reply below.",
                    repeatPrompt = "",
                    suggestedReplies = suggestions
                )
            )
        )
    }

    fun selectTutorConfig(scenario: String, difficulty: String) {
        _tutorScenario.value = scenario
        _tutorDifficulty.value = difficulty
        tutorHistory.clear()
        activeTutorSessionId = ""
        seedWelcomeTutorMessage()
    }

    fun setFastAiMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsDataStore.setFastAiMode(enabled)
        }
    }

    fun setAiCoachStyle(style: String) {
        viewModelScope.launch {
            prefsDataStore.setAiCoachStyle(style)
        }
    }

    fun setStartupSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsDataStore.setStartupSoundEnabled(enabled)
        }
    }

    fun setAiVoiceConfig(
        enabled: Boolean? = null,
        mode: String? = null,
        persona: String? = null
    ) {
        viewModelScope.launch {
            prefsDataStore.setAiVoicePreferences(enabled = enabled, mode = mode, persona = persona)
            if (enabled == false) {
                aiVoiceJob?.cancel()
                voiceEngine.stopSpeaking()
            }
        }
    }

    fun toggleAutoSpeakTutor(enabled: Boolean) {
        setAiVoiceConfig(enabled = enabled)
    }

    fun speakWithAiVoice(
        rawText: String,
        utteranceId: String,
        forceSpeak: Boolean = true
    ) {
        val spoken = cleanTextForSpeech(rawText)
        if (spoken.isBlank()) return
        if (!forceSpeak && voiceEngine.isListening.value) return

        aiVoiceJob?.cancel()
        if (forceSpeak) {
            voiceEngine.stopSpeaking()
        }

        if (!hasActiveSubscriptionAccess()) {
            _actionFeedback.value = requireSubscriptionMessage()
            return
        }

        val prefs = localPrefs.value
        val appCfg = (appConfigState.value as? UiState.Success)?.data
        val geminiVoiceAllowed = appCfg?.aiVoiceEnabled ?: true
        val hasBn = containsBengaliScript(spoken)
        val hasHi = com.example.voice.containsDevanagariScript(spoken)
        val learningLangName = effectiveLearningLanguageName()
        val forceGeminiForMissingLocalScript =
            ((hasBn && !voiceEngine.isBengaliTtsAvailable) || (hasHi && !voiceEngine.isHindiTtsAvailable)) &&
                geminiVoiceAllowed
        val isShortWord = spoken.length <= 24 && !spoken.contains(' ')
        if (!forceGeminiForMissingLocalScript && (!geminiVoiceAllowed || prefs.aiVoiceMode == "DEVICE_FAST" || isShortWord)) {
            val preferredScript = when {
                hasBn -> com.example.voice.SpeechScript.BENGALI
                hasHi -> com.example.voice.SpeechScript.DEVANAGARI
                else -> null
            }
            voiceEngine.speak(spoken, utteranceId, preferBengali = hasBn, preferredScript = preferredScript)
            return
        }

        aiVoiceJob = viewModelScope.launch {
            try {
                voiceEngine.setSynthesizingAiVoice(true)
                val result = aiService.synthesizeAiVoice(spoken, prefs.aiVoicePersona, learningLanguage = learningLangName)
                voiceEngine.setSynthesizingAiVoice(false)
                if (!forceSpeak && voiceEngine.isListening.value) return@launch

                when (result) {
                    is AiVoiceSynthesisResult.Audio -> {
                        voiceEngine.playAiAudio(
                            audioBytes = result.bytes,
                            mimeType = result.mimeType,
                            utteranceId = utteranceId,
                            onFallbackNeeded = {
                                if (forceSpeak || !voiceEngine.isListening.value) {
                                    voiceEngine.speak(spoken, utteranceId)
                                }
                            }
                        )
                    }
                    is AiVoiceSynthesisResult.AppCheckError -> {
                        _actionFeedback.value = result.message
                        if (forceSpeak) {
                            voiceEngine.speak(spoken, utteranceId)
                        }
                    }
                    AiVoiceSynthesisResult.FallbackToDeviceTts -> {
                        voiceEngine.speak(spoken, utteranceId)
                    }
                }
            } catch (e: CancellationException) {
                voiceEngine.setSynthesizingAiVoice(false)
                throw e
            } catch (e: Exception) {
                voiceEngine.setSynthesizingAiVoice(false)
                Log.w(TAG, "AI voice playback fallback to device TTS", e)
                if (forceSpeak || !voiceEngine.isListening.value) {
                    voiceEngine.speak(spoken, utteranceId)
                }
            }
        }
    }

    fun sendTutorMessage(userText: String) {
        val cleaned = userText.trim()
        if (cleaned.isBlank()) return
        if (!hasActiveSubscriptionAccess()) {
            _tutorState.value = AiTaskState.Error(requireSubscriptionMessage())
            return
        }

        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()

        val userMsg = TutorMessage(
            id = "u_${System.currentTimeMillis()}",
            fromUser = true,
            text = cleaned
        )
        _tutorMessages.value = _tutorMessages.value + userMsg
        _tutorState.value = AiTaskState.Loading

        viewModelScope.launch {
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val prefs = localPrefs.value
                val reply = aiService.generateTutorTurn(
                    userMessage = cleaned,
                    history = tutorHistory.toList(),
                    scenario = _tutorScenario.value,
                    difficulty = _tutorDifficulty.value,
                    nativeLanguage = effectiveAiLanguageName(profile),
                    cefrLevel = profile?.cefrLevel ?: "A2",
                    fastMode = effectiveFastMode(prefs),
                    coachStyle = effectiveCoachStyle(prefs),
                    learningLanguage = effectiveLearningLanguageName(),
                    onPartialReply = { partial ->
                        _tutorState.value = AiTaskState.Streaming(partial)
                    }
                )
                tutorHistory.add(AiChatMessage("user", cleaned))
                tutorHistory.add(AiChatMessage("model", reply.conversationalReply))

                val aiMsg = TutorMessage(
                    id = "a_${System.currentTimeMillis()}",
                    fromUser = false,
                    text = reply.conversationalReply,
                    replyDetails = reply
                )
                _tutorMessages.value = _tutorMessages.value + aiMsg
                _tutorState.value = AiTaskState.Success(reply)

                if (prefs.aiVoiceReplyEnabled && !voiceEngine.isListening.value) {
                    speakWithAiVoice(reply.conversationalReply, aiMsg.id, forceSpeak = false)
                }

                prefsDataStore.recordAiUsage(todayIso(), isLessonGen = false)
                repository.recordActivity("AI_TUTOR_TURN", aiMsg.id)
                persistActiveTutorSession()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tutor timed out", e)
                _tutorState.value = AiTaskState.Error("AI tutor timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor error", e)
                _tutorState.value = AiTaskState.Error(
                    formatFirebaseAiError(e, "Unable to reach AI tutor.")
                )
            }
        }
    }

    private fun persistActiveTutorSession() {
        tutorPersistJob?.cancel()
        tutorPersistJob = viewModelScope.launch {
            delay(TUTOR_PERSIST_DEBOUNCE_MS)
            val msgs = _tutorMessages.value
            val summary = msgs.takeLast(8).joinToString("\n") {
                "${if (it.fromUser) "You" else "Tutor"}: ${it.text}"
            }
            val session = TutorSession(
                id = activeTutorSessionId,
                mode = "TUTOR",
                scenario = _tutorScenario.value,
                difficulty = _tutorDifficulty.value,
                title = "${_tutorScenario.value} (${_tutorDifficulty.value})",
                transcriptSummary = summary,
                messageCount = msgs.size.toLong()
            )
            repository.saveTutorSession(session).onSuccess { savedId ->
                if (activeTutorSessionId.isBlank() && savedId.isNotBlank()) {
                    activeTutorSessionId = savedId
                }
            }
        }
    }

    // --- Live AI Voice Call (SpeakX-style ultra-fast realistic call) ---
    fun startVoiceCall(scenarioOverride: String? = null) {
        if (_voiceCallState.value.isActive) return
        if (!hasActiveSubscriptionAccess()) {
            _voiceCallState.value = _voiceCallState.value.copy(
                errorMessage = requireSubscriptionMessage()
            )
            _actionFeedback.value = requireSubscriptionMessage()
            return
        }
        voiceCallTurnJob?.cancel()
        voiceCallTimerJob?.cancel()
        aiVoiceJob?.cancel()
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        voiceEngine.clearTranscript()
        voiceEngine.clearError()
        voiceCallHistory.clear()

        val current = _voiceCallState.value
        val activeScenario = scenarioOverride?.takeIf { it.isNotBlank() } ?: _tutorScenario.value
        val persona = current.selectedPersona
        val greeting = when (effectiveLearningLanguage()) {
            com.example.core.LearningLanguage.HINDI -> when (activeScenario) {
                "Job interviews" -> "नमस्ते! मैं ${persona.displayName} हूँ। क्या आप मॉक इंटरव्यू के लिए तैयार हैं? अपने बारे में थोड़ा बताइए।"
                "Travelling" -> "नमस्ते! मैं ${persona.displayName} हूँ। आप अगली बार कहाँ घूमने जाना चाहते हैं?"
                "Business English" -> "नमस्ते! मैं ${persona.displayName} हूँ। आज आप काम या पढ़ाई में किस चीज़ पर ध्यान दे रहे हैं?"
                else -> "नमस्ते! मैं ${persona.displayName} हूँ, आपका हिन्दी प्रैक्टिस पार्टनर। आज आपका दिन कैसा चल रहा है?"
            }
            com.example.core.LearningLanguage.BENGALI -> when (activeScenario) {
                "Job interviews" -> "নমস্কার! আমি ${persona.displayName}। আপনি কি মক ইন্টারভিউয়ের জন্য প্রস্তুত? নিজের সম্পর্কে একটু বলুন।"
                "Travelling" -> "নমস্কার! আমি ${persona.displayName}। এরপর আপনি কোথায় ঘুরতে যেতে চান?"
                "Business English" -> "নমস্কার! আমি ${persona.displayName}। আজ কাজ বা পড়াশোনায় কোন বিষয়ে মনোযোগ দিচ্ছেন?"
                else -> "নমস্কার! আমি ${persona.displayName}, আপনার বাংলা প্র্যাকটিস পার্টনার। আজ আপনার দিনটা কেমন যাচ্ছে?"
            }
            com.example.core.LearningLanguage.ENGLISH -> when (activeScenario) {
                "Job interviews" -> "Hi, I'm ${persona.displayName}! Ready for a quick mock interview? Tell me a bit about yourself."
                "Travelling" -> "Hey, I'm ${persona.displayName}! Where are you hoping to travel next?"
                "Business English" -> "Hi, I'm ${persona.displayName}! What are you focusing on at work or college today?"
                else -> "Hi! I'm ${persona.displayName}, your speaking partner. How's your day going?"
            }
        }
        voiceCallHistory.add(AiChatMessage("model", greeting))

        _voiceCallState.value = VoiceCallState(
            isActive = true,
            phase = CallConnectionPhase.CONNECTING,
            isMuted = false,
            speakerEnabled = true,
            voiceMode = current.voiceMode,
            isProcessingTurn = false,
            selectedPersona = persona,
            scenario = activeScenario,
            elapsedSeconds = 0,
            statusLabel = "Connecting HD audio...",
            liveUserCaption = "",
            liveAiCaption = "",
            correctionTip = "",
            bengaliHint = "",
            turnCount = 0,
            summary = null,
            errorMessage = null
        )

        voiceCallTimerJob = viewModelScope.launch {
            delay(460L)
            if (!_voiceCallState.value.isActive) return@launch
            _voiceCallState.value = _voiceCallState.value.copy(
                phase = CallConnectionPhase.CONNECTED,
                liveAiCaption = greeting,
                statusLabel = "${persona.displayName} is speaking..."
            )
            if (_voiceCallState.value.speakerEnabled) {
                speakVoiceCallReply(
                    rawText = greeting,
                    utteranceId = "call_greet_${System.currentTimeMillis()}",
                    persona = persona
                )
            }
            while (_voiceCallState.value.isActive && _voiceCallState.value.phase == CallConnectionPhase.CONNECTED) {
                delay(1000L)
                if (_voiceCallState.value.isActive && _voiceCallState.value.phase == CallConnectionPhase.CONNECTED) {
                    _voiceCallState.value = _voiceCallState.value.copy(
                        elapsedSeconds = _voiceCallState.value.elapsedSeconds + 1
                    )
                }
            }
        }
    }

    fun endVoiceCall(showSummaryIfTurns: Boolean = true) {
        val state = _voiceCallState.value
        val completedTurns = state.turnCount
        val duration = state.elapsedSeconds
        val scenario = state.scenario
        val persona = state.selectedPersona
        val lastCaption = state.liveAiCaption
        val lastUser = state.liveUserCaption
        val lastTip = state.correctionTip
        val mode = state.voiceMode

        voiceCallTimerJob?.cancel()
        voiceCallTimerJob = null
        voiceCallTurnJob?.cancel()
        voiceCallTurnJob = null
        aiVoiceJob?.cancel()
        aiVoiceJob = null

        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        voiceEngine.clearTranscript()
        voiceEngine.clearError()

        val shouldShowSummary = showSummaryIfTurns && completedTurns > 0
        _voiceCallState.value = VoiceCallState(
            isActive = false,
            phase = if (shouldShowSummary) CallConnectionPhase.ENDED else CallConnectionPhase.CONNECTING,
            voiceMode = mode,
            selectedPersona = persona,
            scenario = scenario,
            summary = if (shouldShowSummary) {
                VoiceCallSummary(
                    durationSeconds = duration,
                    turnCount = completedTurns,
                    xpEarned = completedTurns * 15,
                    personaName = persona.displayName,
                    scenario = scenario,
                    lastCorrectionTip = lastTip,
                    lastUserSentence = lastUser
                )
            } else {
                null
            }
        )

        if (completedTurns > 0) {
            viewModelScope.launch {
                val summaryText = listOfNotNull(
                    lastUser.takeIf { it.isNotBlank() }?.let { "You: $it" },
                    lastCaption.takeIf { it.isNotBlank() }?.let { "${persona.displayName}: $it" }
                ).joinToString("\n")
                repository.saveTutorSession(
                    TutorSession(
                        id = "call_${System.currentTimeMillis()}",
                        mode = "VOICE_CALL",
                        scenario = scenario,
                        difficulty = _tutorDifficulty.value,
                        title = "Call with ${persona.displayName} • $scenario",
                        transcriptSummary = summaryText,
                        messageCount = completedTurns.toLong()
                    )
                )
            }
        }
        voiceCallHistory.clear()
    }

    fun dismissVoiceCallSummary() {
        val current = _voiceCallState.value
        _voiceCallState.value = VoiceCallState(
            isActive = false,
            phase = CallConnectionPhase.CONNECTING,
            voiceMode = current.voiceMode,
            selectedPersona = current.selectedPersona,
            scenario = current.scenario
        )
    }

    fun toggleVoiceCallMute() {
        val nextMuted = !_voiceCallState.value.isMuted
        if (nextMuted) {
            voiceEngine.stopListening()
        }
        _voiceCallState.value = _voiceCallState.value.copy(
            isMuted = nextMuted,
            statusLabel = if (nextMuted) "Mic muted" else "Listening..."
        )
    }

    fun toggleVoiceCallSpeaker() {
        val nextSpeaker = !_voiceCallState.value.speakerEnabled
        if (!nextSpeaker) {
            aiVoiceJob?.cancel()
            voiceEngine.stopSpeaking()
        }
        _voiceCallState.value = _voiceCallState.value.copy(speakerEnabled = nextSpeaker)
    }

    fun toggleVoiceCallSpeedMode() {
        val current = _voiceCallState.value
        val nextMode = if (current.voiceMode == CallVoiceSpeedMode.INSTANT) {
            CallVoiceSpeedMode.STUDIO
        } else {
            CallVoiceSpeedMode.INSTANT
        }
        _voiceCallState.value = current.copy(voiceMode = nextMode)
    }

    fun interruptAiAndListen() {
        val current = _voiceCallState.value
        if (!current.isActive || current.phase != CallConnectionPhase.CONNECTED) return
        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()
        voiceEngine.clearError()
        voiceEngine.clearTranscript()
        _voiceCallState.value = current.copy(
            isMuted = false,
            isProcessingTurn = false,
            statusLabel = "Listening..."
        )
        voiceEngine.startListening(
            continuous = false,
            fastEndpoint = true,
            languageTag = effectiveLearningLanguage().speechLocaleTag
        )
    }

    fun replayLastAiSlowly() {
        val current = _voiceCallState.value
        val caption = cleanTextForSpeech(current.liveAiCaption, maxChars = 340)
        if (!current.isActive || caption.isBlank() || !current.speakerEnabled) return
        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()
        voiceEngine.speak(
            text = caption,
            utteranceId = "call_slow_${System.currentTimeMillis()}",
            pitch = current.selectedPersona.voicePitch,
            rateOverride = 0.78f
        )
    }

    fun selectVoiceCallPersona(persona: VoiceCallPersona) {
        val wasActive = _voiceCallState.value.isActive
        _voiceCallState.value = _voiceCallState.value.copy(
            selectedPersona = persona,
            statusLabel = if (wasActive) "Switched to ${persona.displayName}" else _voiceCallState.value.statusLabel
        )
    }

    fun selectVoiceCallScenario(scenario: String) {
        _voiceCallState.value = _voiceCallState.value.copy(scenario = scenario)
    }

    fun clearVoiceCallError() {
        _voiceCallState.value = _voiceCallState.value.copy(errorMessage = null)
    }

    fun sendVoiceCallUtterance(spokenText: String) {
        val cleaned = spokenText.trim()
        val call = _voiceCallState.value
        if (!call.isActive || cleaned.isBlank() || call.isProcessingTurn) return

        if (!hasActiveSubscriptionAccess()) {
            voiceEngine.stopListening()
            _voiceCallState.value = call.copy(
                isMuted = true,
                statusLabel = "Subscription required",
                errorMessage = requireSubscriptionMessage()
            )
            return
        }

        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()
        voiceCallTurnJob?.cancel()

        _voiceCallState.value = call.copy(
            phase = CallConnectionPhase.CONNECTED,
            isProcessingTurn = true,
            liveUserCaption = cleaned,
            statusLabel = "${call.selectedPersona.displayName} is replying...",
            errorMessage = null
        )

        voiceCallTurnJob = viewModelScope.launch {
            var startedSpeakingEarly = false
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val persona = _voiceCallState.value.selectedPersona
                val turnResult = aiService.streamVoiceCallTurn(
                    userMessage = cleaned,
                    history = voiceCallHistory.toList(),
                    personaName = persona.displayName,
                    scenario = _voiceCallState.value.scenario,
                    difficulty = _tutorDifficulty.value,
                    nativeLanguage = effectiveAiLanguageName(profile),
                    cefrLevel = profile?.cefrLevel ?: "A2",
                    learningLanguage = effectiveLearningLanguageName(),
                    onPartialReply = { partial ->
                        if (_voiceCallState.value.isActive) {
                            _voiceCallState.value = _voiceCallState.value.copy(
                                liveAiCaption = partial,
                                statusLabel = "${persona.displayName} is replying..."
                            )
                        }
                    },
                    onReplyReadyToSpeak = { readyReply ->
                        if (!startedSpeakingEarly && _voiceCallState.value.isActive && _voiceCallState.value.speakerEnabled) {
                            startedSpeakingEarly = true
                            _voiceCallState.value = _voiceCallState.value.copy(
                                liveAiCaption = readyReply,
                                statusLabel = "${persona.displayName} is speaking..."
                            )
                            speakVoiceCallReply(
                                rawText = readyReply,
                                utteranceId = "call_ai_${System.currentTimeMillis()}",
                                persona = persona
                            )
                        }
                    }
                )
                if (!_voiceCallState.value.isActive) return@launch

                voiceCallHistory.add(AiChatMessage("user", cleaned))
                voiceCallHistory.add(AiChatMessage("model", turnResult.reply))

                val nextEmotion = TutorEmotion.fromTag(turnResult.emotion)
                _voiceCallState.value = _voiceCallState.value.copy(
                    isProcessingTurn = false,
                    liveAiCaption = turnResult.reply,
                    correctionTip = turnResult.correctionTip,
                    bengaliHint = turnResult.bengaliHint,
                    turnCount = _voiceCallState.value.turnCount + 1,
                    currentEmotion = nextEmotion,
                    statusLabel = if (_voiceCallState.value.speakerEnabled) {
                        "${persona.displayName} is speaking..."
                    } else {
                        "Listening..."
                    }
                )

                if (!startedSpeakingEarly && _voiceCallState.value.speakerEnabled) {
                    speakVoiceCallReply(
                        rawText = turnResult.reply,
                        utteranceId = "call_ai_${System.currentTimeMillis()}",
                        persona = persona
                    )
                }

                prefsDataStore.recordAiUsage(todayIso(), isLessonGen = false)
                repository.recordActivity("AI_VOICE_CALL_TURN", "call_${System.currentTimeMillis()}")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice call AI timed out", e)
                if (_voiceCallState.value.isActive) {
                    _voiceCallState.value = _voiceCallState.value.copy(
                        isProcessingTurn = false,
                        statusLabel = "Listening...",
                        errorMessage = "Connection timed out. Speak again whenever ready."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice call turn failed", e)
                if (_voiceCallState.value.isActive) {
                    _voiceCallState.value = _voiceCallState.value.copy(
                        isProcessingTurn = false,
                        statusLabel = "Tap mic to retry",
                        errorMessage = formatFirebaseAiError(e, "Unable to reach AI speaking partner.")
                    )
                }
            }
        }
    }

    private fun speakVoiceCallReply(
        rawText: String,
        utteranceId: String,
        persona: VoiceCallPersona
    ) {
        val spoken = cleanTextForSpeech(rawText, maxChars = 320)
        if (spoken.isBlank() || !_voiceCallState.value.isActive || !_voiceCallState.value.speakerEnabled) return

        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()

        val appCfg = (appConfigState.value as? UiState.Success)?.data
        val geminiVoiceAllowed = appCfg?.aiVoiceEnabled ?: true
        val speedMode = _voiceCallState.value.voiceMode
        val hasBn = containsBengaliScript(spoken)
        val hasHi = com.example.voice.containsDevanagariScript(spoken)
        val learningLangName = effectiveLearningLanguageName()
        val forceGeminiForMissingLocalScript =
            ((hasBn && !voiceEngine.isBengaliTtsAvailable) || (hasHi && !voiceEngine.isHindiTtsAvailable)) &&
                geminiVoiceAllowed
        if (!forceGeminiForMissingLocalScript && (!geminiVoiceAllowed || speedMode == CallVoiceSpeedMode.INSTANT)) {
            val preferredScript = when {
                hasBn -> com.example.voice.SpeechScript.BENGALI
                hasHi -> com.example.voice.SpeechScript.DEVANAGARI
                else -> null
            }
            voiceEngine.speak(
                text = spoken,
                utteranceId = utteranceId,
                pitch = persona.voicePitch,
                preferBengali = hasBn,
                preferredScript = preferredScript
            )
            return
        }

        aiVoiceJob = viewModelScope.launch {
            try {
                voiceEngine.setSynthesizingAiVoice(true)
                val result = aiService.synthesizeAiVoice(spoken, persona.voiceName, learningLanguage = learningLangName)
                voiceEngine.setSynthesizingAiVoice(false)
                if (!_voiceCallState.value.isActive || !_voiceCallState.value.speakerEnabled) return@launch

                when (result) {
                    is AiVoiceSynthesisResult.Audio -> {
                        voiceEngine.playAiAudio(
                            audioBytes = result.bytes,
                            mimeType = result.mimeType,
                            utteranceId = utteranceId,
                            onFallbackNeeded = {
                                if (_voiceCallState.value.isActive && _voiceCallState.value.speakerEnabled) {
                                    voiceEngine.speak(spoken, utteranceId, pitch = persona.voicePitch)
                                }
                            }
                        )
                    }
                    is AiVoiceSynthesisResult.AppCheckError -> {
                        _voiceCallState.value = _voiceCallState.value.copy(errorMessage = result.message)
                        if (_voiceCallState.value.isActive && _voiceCallState.value.speakerEnabled) {
                            voiceEngine.speak(spoken, utteranceId, pitch = persona.voicePitch)
                        }
                    }
                    AiVoiceSynthesisResult.FallbackToDeviceTts -> {
                        voiceEngine.speak(spoken, utteranceId, pitch = persona.voicePitch)
                    }
                }
            } catch (e: CancellationException) {
                voiceEngine.setSynthesizingAiVoice(false)
                throw e
            } catch (e: Exception) {
                voiceEngine.setSynthesizingAiVoice(false)
                Log.w(TAG, "Voice call TTS fallback to device voice", e)
                if (_voiceCallState.value.isActive && _voiceCallState.value.speakerEnabled) {
                    voiceEngine.speak(spoken, utteranceId, pitch = persona.voicePitch)
                }
            }
        }
    }

    // --- BetterSpeak-style Animated 3D AI Tutor ---
    fun startAnimatedTutorSession(topicOverride: String? = null) {
        if (_animatedTutorState.value.isActive) return
        animatedTutorTurnJob?.cancel()
        aiVoiceJob?.cancel()
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        voiceEngine.clearTranscript()
        voiceEngine.clearError()
        animatedTutorHistory.clear()

        val current = _animatedTutorState.value
        val avatar = current.selectedAvatar
        val activeTopic = topicOverride?.takeIf { it.isNotBlank() } ?: _tutorScenario.value
        val welcomeText = "Welcome"
        val promptText = "Would you like to learn in your native language, or English to English?"

        animatedTutorHistory.add(AiChatMessage("model", "$welcomeText! $promptText"))

        _animatedTutorState.value = AnimatedTutorUiState(
            isActive = true,
            selectedAvatar = avatar,
            languageMode = null,
            topic = activeTopic,
            messages = listOf(
                AnimatedTutorMessage(
                    id = "anim_welcome_1",
                    fromUser = false,
                    text = welcomeText
                ),
                AnimatedTutorMessage(
                    id = "anim_welcome_2",
                    fromUser = false,
                    text = promptText,
                    showLanguageChoices = true
                )
            ),
            streamingReply = "",
            isProcessing = false,
            isSpeakingEnabled = current.isSpeakingEnabled,
            fastMode = current.fastMode,
            activeHint = "",
            quickSuggestions = listOf(
                "English to English, please!",
                "Explain in my native language when needed",
                "Let's start with daily conversation"
            ),
            errorMessage = null
        )

        if (_animatedTutorState.value.isSpeakingEnabled) {
            speakAnimatedTutorReply(
                rawText = "$welcomeText! $promptText",
                utteranceId = "anim_greet_${System.currentTimeMillis()}",
                avatar = avatar
            )
        }
    }

    fun endAnimatedTutorSession() {
        animatedTutorTurnJob?.cancel()
        animatedTutorTurnJob = null
        aiVoiceJob?.cancel()
        aiVoiceJob = null
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        voiceEngine.clearTranscript()
        voiceEngine.clearError()
        animatedTutorHistory.clear()
        val current = _animatedTutorState.value
        _animatedTutorState.value = AnimatedTutorUiState(
            isActive = false,
            selectedAvatar = current.selectedAvatar,
            isSpeakingEnabled = current.isSpeakingEnabled,
            fastMode = current.fastMode
        )
    }

    fun selectAnimatedTutorAvatar(avatar: AnimatedTutorAvatar) {
        _animatedTutorState.value = _animatedTutorState.value.copy(selectedAvatar = avatar)
    }

    fun cycleAnimatedTutorAvatar() {
        val current = _animatedTutorState.value.selectedAvatar
        val idx = ANIMATED_TUTOR_AVATARS.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
        val next = ANIMATED_TUTOR_AVATARS[(idx + 1) % ANIMATED_TUTOR_AVATARS.size]
        _animatedTutorState.value = _animatedTutorState.value.copy(selectedAvatar = next)
    }

    fun selectAnimatedTutorTopic(topic: String) {
        _animatedTutorState.value = _animatedTutorState.value.copy(topic = topic)
    }

    fun toggleAnimatedTutorSpeaking() {
        val next = !_animatedTutorState.value.isSpeakingEnabled
        if (!next) {
            aiVoiceJob?.cancel()
            voiceEngine.stopSpeaking()
        }
        _animatedTutorState.value = _animatedTutorState.value.copy(isSpeakingEnabled = next)
    }

    fun toggleAnimatedTutorSpeedMode() {
        _animatedTutorState.value = _animatedTutorState.value.copy(
            fastMode = !_animatedTutorState.value.fastMode
        )
    }

    fun toggleAnimatedTutorMicLanguage() {
        val current = _animatedTutorState.value.micLanguageTag
        val next = when {
            current.startsWith("en", ignoreCase = true) -> "hi-IN"
            current.startsWith("hi", ignoreCase = true) -> "bn-BD"
            else -> "en-US"
        }
        _animatedTutorState.value = _animatedTutorState.value.copy(micLanguageTag = next)
    }

    fun interruptAnimatedTutorAndListen() {
        if (!_animatedTutorState.value.isActive) return
        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()
        voiceEngine.clearError()
        voiceEngine.clearTranscript()
        voiceEngine.startListening(
            continuous = false,
            fastEndpoint = true,
            languageTag = _animatedTutorState.value.micLanguageTag
        )
    }

    fun selectAnimatedTutorLanguage(mode: AnimatedTutorLanguageMode) {
        val state = _animatedTutorState.value
        if (!state.isActive || state.isProcessing) return
        val nextMicTag = when (mode) {
            AnimatedTutorLanguageMode.LEARN_BENGALI -> "bn-BD"
            AnimatedTutorLanguageMode.LEARN_HINDI -> "hi-IN"
            else -> effectiveLearningLanguage().speechLocaleTag
        }
        _animatedTutorState.value = state.copy(
            languageMode = mode,
            micLanguageTag = nextMicTag,
            activeHint = ""
        )
        val explanationLang = effectiveAppLanguage().aiLanguageName
        val userChoiceText = when (mode) {
            AnimatedTutorLanguageMode.ENGLISH_ONLY ->
                "I'd like to practice English to English."
            AnimatedTutorLanguageMode.LEARN_BENGALI ->
                "Please teach me spoken Bengali (বাংলা) with explanations in $explanationLang!"
            AnimatedTutorLanguageMode.LEARN_HINDI ->
                "Please teach me spoken Hindi (हिन्दी) with explanations in $explanationLang!"
            else ->
                "Please help me with ${mode.chipLabel} (${mode.nativeLanguageName}) explanations and daily replies when needed."
        }
        sendAnimatedTutorMessage(userChoiceText)
    }

    fun requestAnimatedTutorHint() {
        val state = _animatedTutorState.value
        if (!state.isActive) return
        val hintText = state.quickSuggestions.firstOrNull().orEmpty()
            .ifBlank { "I'd love to practice speaking about my day today." }
        _animatedTutorState.value = state.copy(
            activeHint = "Try saying: \"$hintText\""
        )
    }

    fun dismissAnimatedTutorHint() {
        _animatedTutorState.value = _animatedTutorState.value.copy(activeHint = "")
    }

    fun clearAnimatedTutorError() {
        _animatedTutorState.value = _animatedTutorState.value.copy(errorMessage = null)
    }

    fun replayAnimatedTutorText(text: String) {
        val avatar = _animatedTutorState.value.selectedAvatar
        speakAnimatedTutorReply(
            rawText = text,
            utteranceId = "anim_replay_${System.currentTimeMillis()}",
            avatar = avatar,
            forceDeviceTtsSlow = false
        )
    }

    fun speakBengaliText(rawText: String) {
        val cleaned = cleanTextForSpeech(rawText, maxChars = 340)
        if (cleaned.isBlank()) return
        if (_animatedTutorState.value.isActive) {
            speakAnimatedTutorReply(
                rawText = cleaned,
                utteranceId = "bn_tip_${System.currentTimeMillis()}",
                avatar = _animatedTutorState.value.selectedAvatar
            )
        } else {
            speakWithAiVoice(cleaned, "bn_tip_${System.currentTimeMillis()}", forceSpeak = true)
        }
    }

    fun sendAnimatedTutorMessage(userText: String) {
        val cleaned = userText.trim()
        val state = _animatedTutorState.value
        if (!state.isActive || cleaned.isBlank() || state.isProcessing) return

        if (!hasActiveSubscriptionAccess()) {
            _animatedTutorState.value = state.copy(
                errorMessage = requireSubscriptionMessage()
            )
            return
        }

        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()
        animatedTutorTurnJob?.cancel()

        val userMsg = AnimatedTutorMessage(
            id = "anim_u_${System.currentTimeMillis()}",
            fromUser = true,
            text = cleaned
        )

        _animatedTutorState.value = state.copy(
            messages = state.messages + userMsg,
            streamingReply = "",
            isProcessing = true,
            currentEmotion = TutorEmotion.CURIOUS,
            activeHint = "",
            errorMessage = null
        )

        animatedTutorTurnJob = viewModelScope.launch {
            var startedSpeakingEarly = false
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val cur = _animatedTutorState.value
                val avatar = cur.selectedAvatar
                val langMode = cur.languageMode
                val learningLang = when (langMode) {
                    AnimatedTutorLanguageMode.LEARN_HINDI -> "Hindi"
                    AnimatedTutorLanguageMode.ENGLISH_ONLY -> "English"
                    AnimatedTutorLanguageMode.LEARN_BENGALI -> "Bengali"
                    else -> effectiveLearningLanguageName()
                }
                val nativeLang = when (langMode) {
                    AnimatedTutorLanguageMode.LEARN_HINDI,
                    AnimatedTutorLanguageMode.LEARN_BENGALI -> effectiveAiLanguageName(profile)
                    else -> langMode?.nativeLanguageName ?: effectiveAiLanguageName(profile)
                }
                val englishOnly = langMode == AnimatedTutorLanguageMode.ENGLISH_ONLY
                val learnBengali = langMode == AnimatedTutorLanguageMode.LEARN_BENGALI

                val result = aiService.streamAnimatedTutorTurn(
                    userMessage = cleaned,
                    history = animatedTutorHistory.toList(),
                    tutorName = avatar.displayName,
                    topic = cur.topic,
                    nativeLanguage = nativeLang,
                    cefrLevel = profile?.cefrLevel ?: "A2",
                    englishOnlyMode = englishOnly,
                    learnBengaliMode = learnBengali,
                    learningLanguage = learningLang,
                    onPartialReply = { partial ->
                        if (_animatedTutorState.value.isActive) {
                            _animatedTutorState.value = _animatedTutorState.value.copy(
                                streamingReply = partial
                            )
                        }
                    },
                    onReplyReadyToSpeak = { ready ->
                        if (!startedSpeakingEarly &&
                            _animatedTutorState.value.isActive &&
                            _animatedTutorState.value.isSpeakingEnabled
                        ) {
                            startedSpeakingEarly = true
                            speakAnimatedTutorReply(
                                rawText = ready,
                                utteranceId = "anim_ai_${System.currentTimeMillis()}",
                                avatar = avatar
                            )
                        }
                    }
                )
                if (!_animatedTutorState.value.isActive) return@launch

                animatedTutorHistory.add(AiChatMessage("user", cleaned))
                animatedTutorHistory.add(AiChatMessage("model", result.reply))

                val nextEmotion = TutorEmotion.fromTag(result.emotion)
                val aiMsg = AnimatedTutorMessage(
                    id = "anim_a_${System.currentTimeMillis()}",
                    fromUser = false,
                    text = result.reply,
                    correctionTip = result.correctionTip,
                    nativeTip = result.nativeTip,
                    emotion = nextEmotion,
                    suggestedReplies = result.toSuggestedList()
                )

                _animatedTutorState.value = _animatedTutorState.value.copy(
                    messages = _animatedTutorState.value.messages + aiMsg,
                    streamingReply = "",
                    isProcessing = false,
                    currentEmotion = nextEmotion,
                    quickSuggestions = result.toSuggestedList().ifEmpty {
                        _animatedTutorState.value.quickSuggestions
                    }
                )

                if (!startedSpeakingEarly && _animatedTutorState.value.isSpeakingEnabled) {
                    speakAnimatedTutorReply(
                        rawText = result.reply,
                        utteranceId = aiMsg.id,
                        avatar = avatar
                    )
                }

                prefsDataStore.recordAiUsage(todayIso(), isLessonGen = false)
                repository.recordActivity("AI_ANIMATED_TUTOR_TURN", aiMsg.id)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Animated tutor timed out", e)
                if (_animatedTutorState.value.isActive) {
                    _animatedTutorState.value = _animatedTutorState.value.copy(
                        streamingReply = "",
                        isProcessing = false,
                        errorMessage = "Connection timed out. Tap the mic or send again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Animated tutor error", e)
                if (_animatedTutorState.value.isActive) {
                    _animatedTutorState.value = _animatedTutorState.value.copy(
                        streamingReply = "",
                        isProcessing = false,
                        errorMessage = formatFirebaseAiError(e, "Unable to reach Animated AI Tutor.")
                    )
                }
            }
        }
    }

    private fun speakAnimatedTutorReply(
        rawText: String,
        utteranceId: String,
        avatar: AnimatedTutorAvatar,
        forceDeviceTtsSlow: Boolean = false
    ) {
        val spoken = cleanTextForSpeech(rawText, maxChars = 340)
        if (spoken.isBlank() || !_animatedTutorState.value.isActive || !_animatedTutorState.value.isSpeakingEnabled) return

        aiVoiceJob?.cancel()
        voiceEngine.stopSpeaking()

        val appCfg = (appConfigState.value as? UiState.Success)?.data
        val geminiVoiceAllowed = appCfg?.aiVoiceEnabled ?: true
        val fastMode = _animatedTutorState.value.fastMode
        val hasBn = containsBengaliScript(spoken)
        val hasHi = com.example.voice.containsDevanagariScript(spoken)
        val learningLangName = when (_animatedTutorState.value.languageMode) {
            AnimatedTutorLanguageMode.LEARN_HINDI -> "Hindi"
            AnimatedTutorLanguageMode.LEARN_BENGALI -> "Bengali"
            else -> effectiveLearningLanguageName()
        }
        val forceGeminiForMissingLocalScript =
            ((hasBn && !voiceEngine.isBengaliTtsAvailable) || (hasHi && !voiceEngine.isHindiTtsAvailable)) &&
                geminiVoiceAllowed
        if (!forceGeminiForMissingLocalScript && (forceDeviceTtsSlow || !geminiVoiceAllowed || fastMode)) {
            val preferredScript = when {
                hasBn -> com.example.voice.SpeechScript.BENGALI
                hasHi -> com.example.voice.SpeechScript.DEVANAGARI
                else -> null
            }
            voiceEngine.speak(
                text = spoken,
                utteranceId = utteranceId,
                pitch = avatar.voicePitch,
                rateOverride = if (forceDeviceTtsSlow) 0.78f else null,
                preferBengali = hasBn,
                preferredScript = preferredScript
            )
            return
        }

        aiVoiceJob = viewModelScope.launch {
            try {
                voiceEngine.setSynthesizingAiVoice(true)
                val result = aiService.synthesizeAiVoice(spoken, avatar.voiceName, learningLanguage = learningLangName)
                voiceEngine.setSynthesizingAiVoice(false)
                if (!_animatedTutorState.value.isActive || !_animatedTutorState.value.isSpeakingEnabled) return@launch

                when (result) {
                    is AiVoiceSynthesisResult.Audio -> {
                        voiceEngine.playAiAudio(
                            audioBytes = result.bytes,
                            mimeType = result.mimeType,
                            utteranceId = utteranceId,
                            onFallbackNeeded = {
                                if (_animatedTutorState.value.isActive && _animatedTutorState.value.isSpeakingEnabled) {
                                    voiceEngine.speak(spoken, utteranceId, pitch = avatar.voicePitch)
                                }
                            }
                        )
                    }
                    is AiVoiceSynthesisResult.AppCheckError -> {
                        _animatedTutorState.value = _animatedTutorState.value.copy(errorMessage = result.message)
                        if (_animatedTutorState.value.isActive && _animatedTutorState.value.isSpeakingEnabled) {
                            voiceEngine.speak(spoken, utteranceId, pitch = avatar.voicePitch)
                        }
                    }
                    AiVoiceSynthesisResult.FallbackToDeviceTts -> {
                        voiceEngine.speak(spoken, utteranceId, pitch = avatar.voicePitch)
                    }
                }
            } catch (e: CancellationException) {
                voiceEngine.setSynthesizingAiVoice(false)
                throw e
            } catch (e: Exception) {
                voiceEngine.setSynthesizingAiVoice(false)
                Log.w(TAG, "Animated tutor voice fallback", e)
                if (_animatedTutorState.value.isActive && _animatedTutorState.value.isSpeakingEnabled) {
                    voiceEngine.speak(spoken, utteranceId, pitch = avatar.voicePitch)
                }
            }
        }
    }

    // --- 60-Second Fluency X-Ray ---
    fun setXRayTopic(topic: String) {
        if (!_xRayState.value.isRunning) {
            _xRayState.value = _xRayState.value.copy(topic = topic)
        }
    }

    fun startFluencyXRay() {
        voiceEngine.stopSpeaking()
        voiceEngine.clearTranscript()
        xRayTimerJob?.cancel()
        _xRayState.value = _xRayState.value.copy(
            isRunning = true,
            remainingSeconds = 60,
            liveTranscript = "",
            wordCount = 0,
            fillerCount = 0,
            estimatedWpm = 0,
            evaluationState = AiTaskState.Idle
        )
        voiceEngine.startListening(continuous = true)
        xRayTimerJob = viewModelScope.launch {
            for (sec in 59 downTo 0) {
                delay(1000L)
                if (!_xRayState.value.isRunning) return@launch
                _xRayState.value = _xRayState.value.copy(remainingSeconds = sec)
            }
            finishAndAnalyzeFluencyXRay()
        }
    }

    fun stopFluencyXRayEarly() {
        if (_xRayState.value.isRunning) {
            xRayTimerJob?.cancel()
            finishAndAnalyzeFluencyXRay()
        }
    }

    private fun updateLiveXRayTelemetry(transcript: String) {
        val words = transcript.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val elapsedSec = (60 - _xRayState.value.remainingSeconds).coerceAtLeast(1)
        val wpm = ((words.size * 60f) / elapsedSec).toInt()
        val fillers = countFillerWords(transcript)
        _xRayState.value = _xRayState.value.copy(
            liveTranscript = transcript,
            wordCount = words.size,
            fillerCount = fillers,
            estimatedWpm = wpm
        )
    }

    private fun countFillerWords(text: String): Int {
        val regex = Regex("\\b(um+|uh+|er+|ah+|like|basically|actually|you know|sort of|kind of)\\b", RegexOption.IGNORE_CASE)
        return regex.findAll(text).count()
    }

    fun analyzeManualOrCapturedXRay(overrideTranscript: String? = null) {
        val transcript = (overrideTranscript ?: _xRayState.value.liveTranscript.ifBlank { voiceEngine.finalTranscript.value }).trim()
        val duration = (60 - _xRayState.value.remainingSeconds).coerceIn(5, 60)
        if (transcript.split(Regex("\\s+")).count { it.isNotBlank() } < 4) {
            _xRayState.value = _xRayState.value.copy(
                isRunning = false,
                evaluationState = AiTaskState.Error("Not enough spoken words captured yet. Speak at least a few sentences and try again.")
            )
            return
        }
        if (!hasActiveSubscriptionAccess()) {
            _xRayState.value = _xRayState.value.copy(
                isRunning = false,
                evaluationState = AiTaskState.Error(requireSubscriptionMessage())
            )
            return
        }

        val words = transcript.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        val wpm = ((words * 60f) / duration).toInt()
        val fillers = countFillerWords(transcript)

        _xRayState.value = _xRayState.value.copy(
            isRunning = false,
            liveTranscript = transcript,
            wordCount = words,
            fillerCount = fillers,
            estimatedWpm = wpm,
            evaluationState = AiTaskState.Loading
        )

        viewModelScope.launch {
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val cefr = profile?.cefrLevel ?: "B1"
                val eval: FluencyXRayEvaluation = aiService.evaluateFluencyXRay(
                    topic = _xRayState.value.topic,
                    transcript = transcript,
                    durationSeconds = duration,
                    wordsPerMinute = wpm,
                    fillerCount = fillers,
                    cefrLevel = cefr,
                    fastMode = effectiveFastMode(localPrefs.value),
                    nativeLanguage = effectiveAiLanguageName(profile),
                    learningLanguage = effectiveLearningLanguageName()
                )
                val report = FluencyReport(
                    topic = _xRayState.value.topic,
                    transcript = transcript,
                    durationSeconds = duration.toLong(),
                    wordsPerMinute = wpm.toLong(),
                    fillerWordCount = fillers.toLong(),
                    overallScore = eval.overallScore.toLong(),
                    fluencyScore = eval.fluencyScore.toLong(),
                    grammarScore = eval.grammarScore.toLong(),
                    vocabularyScore = eval.vocabularyScore.toLong(),
                    confidenceScore = eval.confidenceScore.toLong(),
                    strengths = eval.strengths,
                    weaknesses = eval.weaknesses,
                    correctedSentences = eval.correctedSentences,
                    recommendations = eval.recommendations + eval.suggestedExercises
                )
                repository.saveFluencyReport(report)
                prefsDataStore.recordAiUsage(todayIso(), isLessonGen = false)
                _xRayState.value = _xRayState.value.copy(evaluationState = AiTaskState.Success(report))
            } catch (e: TimeoutCancellationException) {
                _xRayState.value = _xRayState.value.copy(
                    evaluationState = AiTaskState.Error("Fluency analysis timed out. Please retry.")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Fluency X-Ray evaluation failed", e)
                _xRayState.value = _xRayState.value.copy(
                    evaluationState = AiTaskState.Error(
                        formatFirebaseAiError(e, "Failed to evaluate fluency.")
                    )
                )
            }
        }
    }

    private fun finishAndAnalyzeFluencyXRay() {
        voiceEngine.stopListening()
        analyzeManualOrCapturedXRay()
    }

    // --- Curriculum Lessons & Offline ---
    fun completeLesson(lesson: CurriculumLesson, score: Int, feedback: String) {
        viewModelScope.launch {
            val safeId = lesson.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
            val existingList = (lessonProgressState.value as? UiState.Success)?.data
            val alreadyCompleted = existingList?.any { it.lessonId == safeId && it.completed }
            val res = repository.saveLessonProgress(
                lessonId = lesson.id,
                category = lesson.category,
                cefrLevel = lesson.cefrLevel,
                score = score,
                feedback = feedback,
                knownAlreadyCompleted = if (existingList != null) alreadyCompleted else null,
                knownProfile = (profileState.value as? UiState.Success)?.data
            )
            _actionFeedback.value = if (res.isSuccess) {
                "Lesson completed (+35 XP)!"
            } else {
                safeUiMessage(res.exceptionOrNull()?.localizedMessage, "Unable to sync progress right now.")
            }
        }
    }

    fun toggleOfflineDownload(lesson: CurriculumLesson, currentlyDownloaded: Boolean) {
        viewModelScope.launch {
            if (currentlyDownloaded) {
                offlineDao.deleteLesson(lesson.id)
                _actionFeedback.value = "Removed '${lesson.title}' from offline storage."
            } else {
                offlineDao.saveLesson(
                    OfflineLessonEntity(
                        lessonId = lesson.id,
                        title = lesson.title,
                        category = lesson.category,
                        cefrLevel = lesson.cefrLevel,
                        introduction = lesson.introduction,
                        explanation = lesson.explanation,
                        bengaliNote = lesson.bengaliNote,
                        examplesJoined = lesson.examples.joinToString("\n"),
                        vocabularyJoined = lesson.vocabulary.joinToString("\n") { "${it.word}: ${it.bengaliMeaning}" },
                        speakingPrompt = lesson.speakingPrompt
                    )
                )
                _actionFeedback.value = "Saved '${lesson.title}' for offline study!"
            }
        }
    }

    // --- Vocabulary & Spaced Repetition ---
    fun saveWordToWordbook(
        word: String,
        bengali: String,
        englishDef: String,
        example: String,
        category: String,
        cefr: String,
        favorite: Boolean
    ) {
        viewModelScope.launch {
            val epochDay = System.currentTimeMillis() / 86_400_000L
            val existingWord = (savedWordsState.value as? UiState.Success)?.data
                ?.firstOrNull { it.word.equals(word, ignoreCase = true) }
            repository.saveOrToggleWord(
                SavedWord(
                    word = word,
                    bengaliMeaning = bengali,
                    englishDefinition = englishDef,
                    exampleSentence = example,
                    category = category,
                    cefrLevel = cefr,
                    favorite = favorite,
                    masteryLevel = existingWord?.masteryLevel ?: 1L,
                    repetitions = existingWord?.repetitions ?: 1L,
                    nextReviewEpochDay = existingWord?.nextReviewEpochDay ?: epochDay
                ),
                knownExisting = existingWord
            )
            _actionFeedback.value = if (favorite) "Saved '$word' to Favourites!" else "Added '$word' to your Wordbook."
        }
    }

    fun reviewSpacedWord(word: SavedWord, rememberedWell: Boolean) {
        viewModelScope.launch {
            val todayDay = System.currentTimeMillis() / 86_400_000L
            val newReps = if (rememberedWell) word.repetitions + 1L else 0L
            val newMastery = if (rememberedWell) (word.masteryLevel + 1L).coerceAtMost(10L) else 1L
            val intervalDays = when {
                !rememberedWell -> 0L
                newReps <= 1L -> 1L
                newReps == 2L -> 3L
                else -> (newReps * 2L).coerceAtMost(30L)
            }
            repository.saveOrToggleWord(
                word.copy(
                    repetitions = newReps,
                    masteryLevel = newMastery,
                    nextReviewEpochDay = todayDay + intervalDays
                ),
                knownExisting = word
            )
            if (rememberedWell) {
                val wordId = word.id.ifBlank { word.word.lowercase(Locale.US).replace(Regex("[^a-z0-9_\\-]"), "_") }
                repository.recordActivity(
                    "VOCAB_REVIEW",
                    wordId.take(80).ifBlank { "word" },
                    knownProfile = (profileState.value as? UiState.Success)?.data
                )
            }
        }
    }

    fun lookupWordQuick(word: String, contextSentence: String) {
        val clean = word.trim().trim(',', '.', '!', '?', '"', '\'', ':', ';')
        if (clean.isBlank()) return
        if (!hasActiveSubscriptionAccess()) {
            _wordLookupState.value = AiTaskState.Error(requireSubscriptionMessage())
            return
        }
        if (effectiveLearningLanguage() == com.example.core.LearningLanguage.ENGLISH) {
            val localHit = VocabularyCatalog.quickLookupDictionary[clean.lowercase(Locale.US)]
            if (localHit != null) {
                _wordLookupState.value = AiTaskState.Success(
                    clean to "${localHit.first}\nবাংলা: ${localHit.second}"
                )
                return
            }
        }
        _wordLookupState.value = AiTaskState.Loading
        viewModelScope.launch {
            try {
                val targetLang = effectiveAiLanguageName((profileState.value as? UiState.Success)?.data)
                val meaning = aiService.quickTranslateWord(
                    word = clean,
                    contextSentence = contextSentence,
                    targetLanguage = targetLang,
                    learningLanguage = effectiveLearningLanguageName()
                )
                _wordLookupState.value = AiTaskState.Success(clean to meaning)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Word lookup failed", e)
                _wordLookupState.value = AiTaskState.Error(
                    formatFirebaseAiError(e, "Lookup failed.")
                )
            }
        }
    }

    fun clearWordLookup() {
        _wordLookupState.value = AiTaskState.Idle
    }

    // --- AI Lesson Generator ---
    fun generatePersonalizedLesson(cefrLevel: String, goal: String, topic: String, durationMinutes: Int) {
        if (topic.isBlank()) return
        if (!hasActiveSubscriptionAccess()) {
            _lessonGenState.value = AiTaskState.Error(requireSubscriptionMessage())
            return
        }
        _lessonGenState.value = AiTaskState.Loading
        viewModelScope.launch {
            try {
                val nativeLang = effectiveAiLanguageName((profileState.value as? UiState.Success)?.data)
                val generated = aiService.generateCustomLesson(
                    cefrLevel = cefrLevel,
                    goal = goal.ifBlank { "Fluent Speaking" },
                    topic = topic.trim(),
                    durationMinutes = durationMinutes,
                    nativeLanguage = nativeLang,
                    fastMode = effectiveFastMode(localPrefs.value),
                    learningLanguage = effectiveLearningLanguageName()
                )
                prefsDataStore.recordAiUsage(todayIso(), isLessonGen = true)
                _lessonGenState.value = AiTaskState.Success(generated)
            } catch (e: TimeoutCancellationException) {
                _lessonGenState.value = AiTaskState.Error("Lesson generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Lesson generation failed", e)
                _lessonGenState.value = AiTaskState.Error(
                    formatFirebaseAiError(e, "Failed to generate lesson.")
                )
            }
        }
    }

    fun saveGeneratedLesson(cefrLevel: String, goal: String, topic: String, durationMinutes: Int, payload: GeneratedLessonPayload) {
        viewModelScope.launch {
            val res = repository.saveGeneratedLesson(
                GeneratedLesson(
                    title = payload.title,
                    cefrLevel = cefrLevel,
                    goal = goal,
                    topic = topic,
                    durationMinutes = durationMinutes.toLong(),
                    introduction = payload.introduction,
                    grammarSummary = payload.grammarSummary,
                    vocabulary = payload.vocabulary,
                    dialogueLines = payload.dialogueLines,
                    exercises = payload.exercises,
                    speakingTask = payload.speakingTask,
                    completed = false
                )
            )
            _actionFeedback.value = if (res.isSuccess) "Lesson saved to your library!" else "Failed to save lesson."
        }
    }

    fun markGeneratedLessonDone(lessonId: String) {
        viewModelScope.launch {
            repository.markGeneratedLessonCompleted(lessonId)
            _actionFeedback.value = "Generated lesson completed (+40 XP)!"
        }
    }

    // --- AI English Teacher & Grammar Assistant ---
    fun askAiTeacher(question: String, isGrammarAssistant: Boolean = false) {
        val cleaned = question.trim()
        if (cleaned.isBlank()) return
        val targetState = if (isGrammarAssistant) _grammarAiState else _teacherState
        if (!hasActiveSubscriptionAccess()) {
            targetState.value = AiTaskState.Error(requireSubscriptionMessage())
            return
        }
        targetState.value = AiTaskState.Loading
        viewModelScope.launch {
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val prefs = localPrefs.value
                val full = aiService.streamTeacherAnswer(
                    question = cleaned,
                    nativeLanguage = effectiveAiLanguageName(profile),
                    cefrLevel = profile?.cefrLevel ?: "B1",
                    fastMode = effectiveFastMode(prefs),
                    coachStyle = effectiveCoachStyle(prefs),
                    learningLanguage = effectiveLearningLanguageName(),
                    onPartialText = { partial ->
                        targetState.value = AiTaskState.Streaming(partial)
                    }
                )
                if (full.isNotBlank()) {
                    targetState.value = AiTaskState.Success(full)
                    prefsDataStore.recordAiUsage(todayIso(), isLessonGen = false)
                    repository.recordActivity("AI_TEACHER_QA", "qa_${System.currentTimeMillis()}")
                    if (prefs.aiVoiceReplyEnabled && !voiceEngine.isListening.value) {
                        val uttId = if (isGrammarAssistant) "grammar_ans" else "teacher_ans"
                        speakWithAiVoice(full, uttId, forceSpeak = false)
                    }
                } else {
                    targetState.value = AiTaskState.Error("Empty response from AI Teacher.")
                }
            } catch (e: TimeoutCancellationException) {
                targetState.value = AiTaskState.Error("AI Teacher timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Teacher failed", e)
                targetState.value = AiTaskState.Error(
                    formatFirebaseAiError(e, "AI Teacher failed.")
                )
            }
        }
    }

    // --- Assessments ---
    fun submitAssessmentResult(
        testType: String,
        title: String,
        correct: Int,
        total: Int,
        timeTakenSeconds: Int
    ) {
        viewModelScope.launch {
            val score = if (total == 0) 0 else ((correct * 100f) / total).toInt().coerceIn(0, 100)
            val recLevel = if (testType == "PLACEMENT") {
                AssessmentsCatalog.recommendLevelFromPlacement(correct, total)
            } else {
                (profileState.value as? UiState.Success)?.data?.cefrLevel ?: "B1"
            }
            val summary = "Scored $correct/$total ($score%) in ${timeTakenSeconds}s."
            repository.saveTestResult(
                TestResult(
                    testType = testType,
                    title = title,
                    score = score.toLong(),
                    correctCount = correct.toLong(),
                    totalCount = total.toLong(),
                    timeTakenSeconds = timeTakenSeconds.toLong(),
                    recommendedLevel = recLevel,
                    summary = summary
                )
            )
            if (testType == "PLACEMENT") {
                repository.updateProfileFields(mapOf("cefrLevel" to recLevel))
            }
            _actionFeedback.value = "Assessment saved! Score: $score%"
        }
    }

    // --- Problem Reports, Export, Delete ---
    fun reportProblem(category: String, description: String) {
        viewModelScope.launch {
            val res = repository.submitProblemReport(category, description)
            _actionFeedback.value = if (res.isSuccess) "Report submitted. Thank you!" else "Unable to submit report."
        }
    }

    fun exportMyData(onExportReady: (String) -> Unit) {
        viewModelScope.launch {
            val res = repository.exportUserDataSummary(currentUserId)
            res.onSuccess(onExportReady)
            res.onFailure { _actionFeedback.value = safeUiMessage(it.localizedMessage, "Export failed. Please try again.") }
        }
    }

    fun deleteAllMyAccountData(onDeleted: () -> Unit) {
        viewModelScope.launch {
            val res = repository.deleteAccountData(currentUserId)
            if (res.isSuccess) {
                onDeleted()
            } else {
                _actionFeedback.value = safeUiMessage(res.exceptionOrNull()?.localizedMessage, "Deletion failed. Please try again.")
            }
        }
    }

    // --- Admin Actions ---
    private fun handleAdminResult(res: Result<Unit>, successMessage: String) {
        if (res.isSuccess) {
            _adminError.value = null
            _actionFeedback.value = successMessage
        } else {
            val msg = safeUiMessage(res.exceptionOrNull()?.localizedMessage, "Admin action could not be completed. Please sync and try again.")
            _adminError.value = msg
            _actionFeedback.value = msg
        }
    }

    private fun isProtectedTargetForStaff(targetUid: String): Boolean {
        if (_accessRole.value.isPrimaryAdmin) return false
        if (targetUid == currentUserId) return true
        if (_adminAccountsState.value.any { it.userId == targetUid }) return true
        val targetUser = _adminUsersState.value.firstOrNull { (it.userId.ifBlank { it.id }) == targetUid }
        return targetUser != null && !targetUser.role.equals("USER", ignoreCase = true)
    }

    private fun rejectStaffProtectedTarget() {
        val msg = "Staff cannot modify Primary Admin or other Staff accounts."
        _adminError.value = msg
        _actionFeedback.value = msg
    }

    fun adminUpdateUser(
        targetUid: String,
        premiumActive: Boolean,
        subscriptionTier: String,
        cefrLevel: String,
        xp: Long,
        streakDays: Long,
        accountSuspended: Boolean,
        suspensionReason: String
    ) {
        if (isProtectedTargetForStaff(targetUid)) {
            rejectStaffProtectedTarget()
            return
        }
        viewModelScope.launch {
            val targetSnapshot = _adminUsersState.value.firstOrNull { (it.userId.ifBlank { it.id }) == targetUid }
            val res = repository.adminUpdateUserProfile(
                targetUid = targetUid,
                premiumActive = premiumActive,
                subscriptionTier = subscriptionTier,
                cefrLevel = cefrLevel,
                xp = xp,
                streakDays = streakDays,
                accountSuspended = accountSuspended,
                suspensionReason = suspensionReason,
                knownCurrent = targetSnapshot
            )
            handleAdminResult(res, "User settings updated!")
        }
    }

    fun adminChangeSubscriptionStatus(targetUid: String, tier: String) {
        if (isProtectedTargetForStaff(targetUid)) {
            rejectStaffProtectedTarget()
            return
        }
        viewModelScope.launch {
            val res = repository.adminUpdateSubscriptionStatus(targetUid, tier)
            val label = when (tier) {
                "TRIAL_1DAY" -> "One-Day Trial"
                "PREMIUM_YEARLY" -> "Pro Yearly"
                "PREMIUM_MONTHLY" -> "Pro Monthly"
                "PREMIUM_WEEKLY" -> "Pro Weekly"
                else -> "No Active Plan"
            }
            handleAdminResult(res, "Subscription changed to $label!")
        }
    }

    fun adminSetUserBanStatus(targetUid: String, banned: Boolean, reason: String) {
        if (isProtectedTargetForStaff(targetUid)) {
            rejectStaffProtectedTarget()
            return
        }
        viewModelScope.launch {
            val res = repository.adminSetUserBanStatus(targetUid, banned, reason)
            handleAdminResult(res, if (banned) "User account banned." else "User account unbanned & restored!")
        }
    }

    fun adminResetUserProgress(targetUid: String) {
        if (isProtectedTargetForStaff(targetUid)) {
            rejectStaffProtectedTarget()
            return
        }
        viewModelScope.launch {
            val res = repository.adminResetUserProgress(targetUid)
            handleAdminResult(res, "User XP, streak, and onboarding reset.")
        }
    }

    fun adminDeleteUserAccount(targetUid: String) {
        if (targetUid == currentUserId) {
            _adminError.value = "You cannot delete your active account from here."
            _actionFeedback.value = _adminError.value
            return
        }
        if (isProtectedTargetForStaff(targetUid)) {
            rejectStaffProtectedTarget()
            return
        }
        viewModelScope.launch {
            val res = repository.adminDeleteUserAccount(targetUid)
            handleAdminResult(res, "User account and learning data removed.")
        }
    }

    fun adminPromoteAsStaff(targetUid: String, label: String) {
        if (!_accessRole.value.isPrimaryAdmin) {
            val msg = "Only Primary Admin can promote users as Staff."
            _adminError.value = msg
            _actionFeedback.value = msg
            return
        }
        viewModelScope.launch {
            val res = repository.adminPromoteAsStaff(targetUid, label)
            handleAdminResult(res, "Promoted as Staff!")
        }
    }

    fun adminDispromoteStaff(targetUid: String) {
        if (!_accessRole.value.isPrimaryAdmin) {
            val msg = "Only Primary Admin can dispromote Staff members."
            _adminError.value = msg
            _actionFeedback.value = msg
            return
        }
        viewModelScope.launch {
            val res = repository.adminDispromoteStaff(targetUid)
            handleAdminResult(res, "Dispromoted as Staff.")
        }
    }

    fun adminPublishAnnouncement(title: String, message: String, priority: String) {
        viewModelScope.launch {
            val res = repository.adminPublishAnnouncement(title, message, priority)
            if (res.isSuccess) refreshAnnouncements(forceRefresh = true)
            handleAdminResult(res, "Announcement published!")
        }
    }

    fun adminToggleAnnouncement(announcementId: String, active: Boolean) {
        viewModelScope.launch {
            val res = repository.adminToggleAnnouncementActive(announcementId, active)
            if (res.isSuccess) refreshAnnouncements(forceRefresh = true)
            handleAdminResult(res, if (active) "Announcement activated." else "Announcement paused.")
        }
    }

    fun adminDeleteAnnouncement(announcementId: String) {
        viewModelScope.launch {
            val res = repository.adminDeleteAnnouncement(announcementId)
            if (res.isSuccess) refreshAnnouncements(forceRefresh = true)
            handleAdminResult(res, "Announcement deleted.")
        }
    }

    fun adminPublishLesson(title: String, category: String, cefr: String, intro: String, explanation: String, examplesText: String) {
        viewModelScope.launch {
            val res = repository.adminPublishCustomLesson(
                CustomLesson(
                    title = title,
                    category = category,
                    cefrLevel = cefr,
                    introduction = intro,
                    explanation = explanation,
                    examples = examplesText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                )
            )
            if (res.isSuccess) refreshCustomLessons(forceRefresh = true)
            handleAdminResult(res, "Custom lesson published!")
        }
    }

    fun adminToggleCustomLesson(lessonId: String, published: Boolean) {
        viewModelScope.launch {
            val res = repository.adminToggleCustomLessonPublished(lessonId, published)
            if (res.isSuccess) refreshCustomLessons(forceRefresh = true)
            handleAdminResult(res, if (published) "Lesson published." else "Lesson unpublished.")
        }
    }

    fun adminDeleteCustomLesson(lessonId: String) {
        viewModelScope.launch {
            val res = repository.adminDeleteCustomLesson(lessonId)
            if (res.isSuccess) refreshCustomLessons(forceRefresh = true)
            handleAdminResult(res, "Lesson deleted.")
        }
    }

    fun adminPublishVocabulary(word: String, bengali: String, definition: String, example: String, category: String, cefr: String) {
        viewModelScope.launch {
            val res = repository.adminPublishVocabulary(
                CustomVocabulary(
                    word = word,
                    bengaliMeaning = bengali,
                    englishDefinition = definition,
                    exampleSentence = example,
                    category = category,
                    cefrLevel = cefr
                )
            )
            if (res.isSuccess) refreshCustomVocabulary(forceRefresh = true)
            handleAdminResult(res, "Vocabulary added!")
        }
    }

    fun adminDeleteCustomVocabulary(wordId: String) {
        viewModelScope.launch {
            val res = repository.adminDeleteCustomVocabulary(wordId)
            if (res.isSuccess) refreshCustomVocabulary(forceRefresh = true)
            handleAdminResult(res, "Vocabulary deleted.")
        }
    }

    fun adminPublishGrammar(title: String, explanation: String, bengaliExplanation: String, examplesText: String) {
        viewModelScope.launch {
            val res = repository.adminPublishGrammar(
                CustomGrammar(
                    title = title,
                    explanation = explanation,
                    bengaliExplanation = bengaliExplanation,
                    examples = examplesText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                )
            )
            if (res.isSuccess) refreshCustomGrammar(forceRefresh = true)
            handleAdminResult(res, "Grammar topic published!")
        }
    }

    fun adminDeleteCustomGrammar(topicId: String) {
        viewModelScope.launch {
            val res = repository.adminDeleteCustomGrammar(topicId)
            if (res.isSuccess) refreshCustomGrammar(forceRefresh = true)
            handleAdminResult(res, "Grammar topic deleted.")
        }
    }

    fun adminResolveReport(reportId: String, status: String) {
        viewModelScope.launch {
            val res = repository.adminResolveProblem(reportId, status)
            handleAdminResult(res, "Report marked $status.")
        }
    }

    fun adminDeleteReport(reportId: String) {
        viewModelScope.launch {
            val res = repository.adminDeleteReportedProblem(reportId)
            handleAdminResult(res, "Report removed.")
        }
    }

    fun adminSaveConfig(config: AppConfig) {
        if (!_accessRole.value.isPrimaryAdmin) {
            val msg = "Only Primary Admin can change app-wide system controls."
            _adminError.value = msg
            _actionFeedback.value = msg
            return
        }
        viewModelScope.launch {
            val res = repository.adminUpdateAppConfig(config)
            if (res.isSuccess) _appConfigState.value = UiState.Success(config)
            handleAdminResult(res, "App-wide configuration updated!")
        }
    }

    // --- Admin Subscription Plan Management (Firebase Spark direct Firestore write) ---
    fun adminSeedDefaultPlans() {
        viewModelScope.launch {
            val res = repository.adminSeedDefaultSparkPlans()
            if (res.isSuccess) {
                repository.cache.invalidate(FirestoreCacheManager.KEY_SUBSCRIPTION_PLANS)
                refreshSubscriptionPlans(forceRefresh = true)
                val count = res.getOrNull() ?: 0
                _actionFeedback.value = if (count > 0) "Seeded $count default plans to Firestore." else "Default plans already exist."
                _adminError.value = null
            } else {
                val msg = safeUiMessage(res.exceptionOrNull()?.localizedMessage, "Could not seed default plans.")
                _adminError.value = msg
                _actionFeedback.value = msg
            }
        }
    }

    fun adminSavePlan(
        planId: String,
        name: String,
        tier: String,
        priceInr: Double,
        durationDays: Long,
        badge: String,
        description: String,
        benefits: List<String>,
        fairUseDailyAiLimit: Long,
        sortOrder: Long,
        active: Boolean
    ) {
        viewModelScope.launch {
            val res = repository.adminUpsertSparkPlan(
                planId = planId,
                name = name,
                tier = tier,
                priceInr = priceInr,
                durationDays = durationDays,
                badge = badge,
                description = description,
                features = benefits,
                fairUseDailyAiLimit = fairUseDailyAiLimit,
                sortOrder = sortOrder,
                published = active
            )
            if (res.isSuccess) {
                repository.cache.invalidate(FirestoreCacheManager.KEY_SUBSCRIPTION_PLANS)
                refreshSubscriptionPlans(forceRefresh = true)
            }
            handleAdminResult(res, "Subscription plan saved to Firestore!")
        }
    }

    fun adminTogglePlanActive(planId: String, active: Boolean) {
        viewModelScope.launch {
            val res = repository.adminSetSparkPlanPublished(planId, active)
            if (res.isSuccess) {
                repository.cache.invalidate(FirestoreCacheManager.KEY_SUBSCRIPTION_PLANS)
                refreshSubscriptionPlans(forceRefresh = true)
            }
            handleAdminResult(
                res,
                if (active) "Plan published for purchases." else "Plan unpublished. Existing subscribers keep valid access."
            )
        }
    }

    fun adminDeletePlan(planId: String) {
        viewModelScope.launch {
            val res = repository.adminDeleteSparkPlan(planId)
            if (res.isSuccess) {
                repository.cache.invalidate(FirestoreCacheManager.KEY_SUBSCRIPTION_PLANS)
                refreshSubscriptionPlans(forceRefresh = true)
            }
            handleAdminResult(res, "Plan deleted from Firestore.")
        }
    }

    fun adminMarkRefund(transactionId: String, refundStatus: String, refundNote: String) {
        viewModelScope.launch {
            val res = FamGatewayApiClient.adminMarkRefund(transactionId, refundStatus, refundNote)
            handleAdminResult(res, "Refund status updated to $refundStatus.")
        }
    }

    override fun onCleared() {
        super.onCleared()
        paymentPollingJob?.cancel()
        adminSyncJob?.cancel()
        tutorPersistJob?.cancel()
        aiVoiceJob?.cancel()
        xRayTimerJob?.cancel()
        voiceCallTimerJob?.cancel()
        voiceCallTurnJob?.cancel()
        voiceEngine.release()
    }
}
