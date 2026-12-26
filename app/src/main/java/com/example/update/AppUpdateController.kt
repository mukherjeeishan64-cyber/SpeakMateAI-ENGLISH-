package com.example.update

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Lifecycle-aware controller coordinating automatic remote update checks,
 * optional dismissal, HTTPS APK download with progress, verification,
 * unknown-app-sources permission flow, and official system installer handoff.
 */
class AppUpdateController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: AppUpdateRepository = AppUpdateRepository.create(context),
    private val installManager: ApkDownloadAndInstallManager = ApkDownloadAndInstallManager(context),
    private val installedPackageName: String = context.packageName,
    private val installedVersionCode: Int = resolveInstalledVersionCode(context),
    private val installedVersionName: String = resolveInstalledVersionName(context)
) {
    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Hidden)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private var activeJob: Job? = null
    private var lastConfig: AppUpdateConfig? = null
    private var lastMandatory: Boolean = false
    private var pendingApkFile: File? = null

    fun checkForUpdates(force: Boolean = false, showUpToDateFeedback: Boolean = false) {
        if (_isChecking.value) return
        val currentState = _uiState.value
        // Don't clobber an active download, verification, or permission prompt.
        if (currentState is UpdateUiState.Downloading ||
            currentState is UpdateUiState.Verifying ||
            currentState is UpdateUiState.PermissionRequired
        ) {
            return
        }

        activeJob = scope.launch {
            _isChecking.value = true
            try {
                when (
                    val result = repository.checkForUpdate(
                        installedVersionCode = installedVersionCode,
                        installedVersionName = installedVersionName,
                        installedPackageName = installedPackageName,
                        force = force
                    )
                ) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        lastConfig = result.config
                        lastMandatory = result.isMandatory
                        _uiState.value = UpdateUiState.UpdateAvailable(
                            currentVersionName = result.currentVersionName,
                            currentVersionCode = result.currentVersionCode,
                            config = result.config,
                            isMandatory = result.isMandatory
                        )
                    }
                    is UpdateCheckResult.NoUpdate -> {
                        if (showUpToDateFeedback) {
                            _uiState.value = UpdateUiState.Error(
                                currentVersionName = installedVersionName,
                                config = null,
                                isMandatory = false,
                                errorKind = UpdateErrorKind.NO_UPDATE_AVAILABLE
                            )
                        }
                    }
                    is UpdateCheckResult.Error -> {
                        if (showUpToDateFeedback) {
                            _uiState.value = UpdateUiState.Error(
                                currentVersionName = installedVersionName,
                                config = null,
                                isMandatory = false,
                                errorKind = UpdateErrorKind.NETWORK_ERROR,
                                detail = result.message
                            )
                        }
                    }
                }
            } finally {
                _isChecking.value = false
            }
        }
    }

    fun onAppResumed() {
        val current = _uiState.value
        val pendingFile = pendingApkFile
        if (current is UpdateUiState.PermissionRequired && pendingFile != null) {
            if (installManager.canRequestPackageInstalls()) {
                _uiState.value = UpdateUiState.ReadyToInstall(
                    currentVersionName = installedVersionName,
                    config = current.config,
                    isMandatory = current.isMandatory,
                    apkFile = pendingFile
                )
            }
            return
        }
        checkForUpdates(force = false, showUpToDateFeedback = false)
    }

    fun startDownload() {
        val config = lastConfig ?: return
        val mandatory = lastMandatory
        activeJob?.cancel()
        activeJob = scope.launch {
            _uiState.value = UpdateUiState.Downloading(
                currentVersionName = installedVersionName,
                config = config,
                isMandatory = mandatory,
                bytesDownloaded = 0L,
                totalBytes = -1L,
                progressPercent = 0
            )
            val outcome = installManager.downloadApk(config) { snap ->
                _uiState.value = UpdateUiState.Downloading(
                    currentVersionName = installedVersionName,
                    config = config,
                    isMandatory = mandatory,
                    bytesDownloaded = snap.bytesDownloaded,
                    totalBytes = snap.totalBytes,
                    progressPercent = snap.progressPercent
                )
            }

            when (outcome) {
                is DownloadOutcome.Failed -> {
                    _uiState.value = UpdateUiState.Error(
                        currentVersionName = installedVersionName,
                        config = config,
                        isMandatory = mandatory,
                        errorKind = outcome.errorKind,
                        detail = outcome.reason
                    )
                }
                is DownloadOutcome.Completed -> {
                    _uiState.value = UpdateUiState.Verifying(
                        currentVersionName = installedVersionName,
                        config = config,
                        isMandatory = mandatory
                    )
                    when (val verified = installManager.verifyDownloadedApk(outcome.file, config)) {
                        is ApkVerificationResult.Invalid -> {
                            pendingApkFile = null
                            _uiState.value = UpdateUiState.Error(
                                currentVersionName = installedVersionName,
                                config = config,
                                isMandatory = mandatory,
                                errorKind = verified.errorKind,
                                detail = verified.reason
                            )
                        }
                        is ApkVerificationResult.Valid -> {
                            pendingApkFile = outcome.file
                            if (installManager.canRequestPackageInstalls()) {
                                _uiState.value = UpdateUiState.ReadyToInstall(
                                    currentVersionName = installedVersionName,
                                    config = config,
                                    isMandatory = mandatory,
                                    apkFile = outcome.file
                                )
                                launchPendingInstaller()
                            } else {
                                _uiState.value = UpdateUiState.PermissionRequired(
                                    currentVersionName = installedVersionName,
                                    config = config,
                                    isMandatory = mandatory,
                                    apkFile = outcome.file
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun openUnknownSourcesSettings() {
        installManager.openUnknownSourcesSettings()
    }

    fun launchPendingInstaller() {
        val file = pendingApkFile ?: return
        val config = lastConfig ?: return
        if (!installManager.canRequestPackageInstalls()) {
            _uiState.value = UpdateUiState.PermissionRequired(
                currentVersionName = installedVersionName,
                config = config,
                isMandatory = lastMandatory,
                apkFile = file
            )
            return
        }
        val launched = installManager.launchSystemInstaller(file)
        if (!launched) {
            _uiState.value = UpdateUiState.Error(
                currentVersionName = installedVersionName,
                config = config,
                isMandatory = lastMandatory,
                errorKind = UpdateErrorKind.INSTALLER_FAILED,
                detail = "Could not open Android package installer."
            )
        }
    }

    fun onLater() {
        val state = _uiState.value
        val isMandatory = when (state) {
            is UpdateUiState.UpdateAvailable -> state.isMandatory
            is UpdateUiState.Downloading -> state.isMandatory
            is UpdateUiState.Verifying -> state.isMandatory
            is UpdateUiState.PermissionRequired -> state.isMandatory
            is UpdateUiState.ReadyToInstall -> state.isMandatory
            is UpdateUiState.Error -> state.isMandatory
            UpdateUiState.Hidden -> false
        }
        if (isMandatory) return

        if (state is UpdateUiState.UpdateAvailable) {
            repository.markVersionDismissed(state.config.versionCode)
        }
        if (state is UpdateUiState.Downloading) {
            installManager.cancelActiveDownload()
        }
        _uiState.value = UpdateUiState.Hidden
    }

    fun retry() {
        if (lastConfig != null) {
            startDownload()
        } else {
            checkForUpdates(force = true, showUpToDateFeedback = true)
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        private fun resolveInstalledVersionCode(context: Context): Int {
            return try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode.toInt()
                } else {
                    info.versionCode
                }
            } catch (_: Exception) {
                BuildConfig.VERSION_CODE
            }
        }

        private fun resolveInstalledVersionName(context: Context): String {
            return try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                info.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
            } catch (_: Exception) {
                BuildConfig.VERSION_NAME
            }
        }
    }
}
