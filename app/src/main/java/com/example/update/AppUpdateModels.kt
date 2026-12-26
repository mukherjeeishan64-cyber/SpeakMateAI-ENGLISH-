package com.example.update

import kotlinx.serialization.Serializable
import java.io.File

/**
 * Remote update manifest served by the central HTTPS update endpoint.
 * Never hardcode the latest version in the Android app; this model is
 * strictly populated from the remote configuration JSON.
 */
@Serializable
data class AppUpdateConfig(
    val appId: String = "",
    val versionCode: Int = 0,
    val versionName: String = "",
    val downloadUrl: String = "",
    val releaseNotes: List<String> = emptyList(),
    val minimumSupportedVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val published: Boolean = false,
    val sha256Checksum: String = "",
    val releaseDate: String = "",
    val fileSize: String = ""
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val currentVersionCode: Int,
        val currentVersionName: String,
        val config: AppUpdateConfig,
        val isMandatory: Boolean
    ) : UpdateCheckResult

    data class NoUpdate(
        val reason: String
    ) : UpdateCheckResult

    data class Error(
        val message: String,
        val isOffline: Boolean = false
    ) : UpdateCheckResult
}

sealed interface UpdateUiState {
    data object Hidden : UpdateUiState

    data class UpdateAvailable(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val config: AppUpdateConfig,
        val isMandatory: Boolean
    ) : UpdateUiState

    data class Downloading(
        val currentVersionName: String,
        val config: AppUpdateConfig,
        val isMandatory: Boolean,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : UpdateUiState

    data class Verifying(
        val currentVersionName: String,
        val config: AppUpdateConfig,
        val isMandatory: Boolean
    ) : UpdateUiState

    data class PermissionRequired(
        val currentVersionName: String,
        val config: AppUpdateConfig,
        val isMandatory: Boolean,
        val apkFile: File
    ) : UpdateUiState

    data class ReadyToInstall(
        val currentVersionName: String,
        val config: AppUpdateConfig,
        val isMandatory: Boolean,
        val apkFile: File
    ) : UpdateUiState

    data class Error(
        val currentVersionName: String,
        val config: AppUpdateConfig?,
        val isMandatory: Boolean,
        val errorKind: UpdateErrorKind,
        val detail: String = ""
    ) : UpdateUiState
}

enum class UpdateErrorKind {
    DOWNLOAD_FAILED,
    INVALID_APK,
    PACKAGE_MISMATCH,
    SIGNATURE_MISMATCH,
    CHECKSUM_MISMATCH,
    UNTRUSTED_URL,
    INSTALLER_FAILED,
    NO_UPDATE_AVAILABLE,
    NETWORK_ERROR
}
