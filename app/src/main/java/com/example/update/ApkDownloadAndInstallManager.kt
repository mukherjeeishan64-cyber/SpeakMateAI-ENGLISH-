package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

data class DownloadProgressSnapshot(
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val progressPercent: Int
)

sealed interface DownloadOutcome {
    data class Completed(val file: File) : DownloadOutcome
    data class Failed(val errorKind: UpdateErrorKind, val reason: String) : DownloadOutcome
}

/**
 * Handles secure APK downloads using Android DownloadManager, live progress polling,
 * cryptographic verification via ApkVerifier, unknown-app-sources permission checks,
 * and launching the official Android Package Installer via FileProvider.
 * Never performs silent installation.
 */
class ApkDownloadAndInstallManager(
    private val context: Context,
    private val verifier: ApkVerifier = ApkVerifier(AndroidApkPackageInspector(context.applicationContext))
) {
    private val appContext = context.applicationContext
    private val downloadManager: DownloadManager?
        get() = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    @Volatile
    private var activeDownloadId: Long = -1L

    fun getUpdatesDirectory(): File {
        val externalDownloads = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val base = externalDownloads ?: File(appContext.cacheDir, "downloads")
        return File(base, "updates").apply { mkdirs() }
    }

    fun cleanupOldApks(keepFileName: String? = null) {
        val dir = getUpdatesDirectory()
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk") && file.name != keepFileName) {
                runCatching { file.delete() }
            }
        }
    }

    fun cancelActiveDownload() {
        val id = activeDownloadId
        activeDownloadId = -1L
        if (id > 0L) {
            runCatching { downloadManager?.remove(id) }
        }
    }

    suspend fun downloadApk(
        config: AppUpdateConfig,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        if (!AppUpdateSecurity.isTrustedApkDownloadUrl(config.downloadUrl)) {
            return@withContext DownloadOutcome.Failed(
                UpdateErrorKind.UNTRUSTED_URL,
                "Download URL is not a trusted HTTPS source."
            )
        }

        val dm = downloadManager
            ?: return@withContext DownloadOutcome.Failed(
                UpdateErrorKind.DOWNLOAD_FAILED,
                "Android DownloadManager is unavailable."
            )

        cancelActiveDownload()
        val safeName = "SpeakMateAI-v${config.versionCode}.apk"
        cleanupOldApks(keepFileName = null)
        val targetFile = File(getUpdatesDirectory(), safeName)
        if (targetFile.exists()) {
            runCatching { targetFile.delete() }
        }

        val request = try {
            DownloadManager.Request(Uri.parse(config.downloadUrl)).apply {
                setTitle("SpeakMate AI v${config.versionName}")
                setDescription("Downloading verified update")
                setMimeType(APK_MIME_TYPE)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                setDestinationUri(Uri.fromFile(targetFile))
            }
        } catch (err: Exception) {
            return@withContext DownloadOutcome.Failed(
                UpdateErrorKind.DOWNLOAD_FAILED,
                err.message ?: "Unable to start download."
            )
        }

        val downloadId = try {
            dm.enqueue(request)
        } catch (err: Exception) {
            return@withContext DownloadOutcome.Failed(
                UpdateErrorKind.DOWNLOAD_FAILED,
                err.message ?: "Unable to enqueue download."
            )
        }
        activeDownloadId = downloadId

        val query = DownloadManager.Query().setFilterById(downloadId)
        var attempts = 0
        val maxAttempts = 600 // ~5 minutes at 500ms polling
        while (attempts < maxAttempts) {
            attempts++
            if (activeDownloadId != downloadId) {
                return@withContext DownloadOutcome.Failed(
                    UpdateErrorKind.DOWNLOAD_FAILED,
                    "Download cancelled."
                )
            }
            var status = DownloadManager.STATUS_PENDING
            var bytesSoFar = 0L
            var totalBytes = -1L
            var reasonCode = 0
            try {
                dm.query(query)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        bytesSoFar = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        totalBytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        reasonCode = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    } else {
                        return@withContext DownloadOutcome.Failed(
                            UpdateErrorKind.DOWNLOAD_FAILED,
                            "Download was removed before completion."
                        )
                    }
                }
            } catch (err: Exception) {
                return@withContext DownloadOutcome.Failed(
                    UpdateErrorKind.DOWNLOAD_FAILED,
                    err.message ?: "Failed while reading download progress."
                )
            }

            val percent = if (totalBytes > 0L) {
                ((bytesSoFar * 100L) / totalBytes).toInt().coerceIn(0, 100)
            } else {
                0
            }
            onProgress(DownloadProgressSnapshot(bytesSoFar, totalBytes, percent))

            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    activeDownloadId = -1L
                    return@withContext DownloadOutcome.Completed(targetFile)
                }
                DownloadManager.STATUS_FAILED -> {
                    activeDownloadId = -1L
                    runCatching { targetFile.delete() }
                    return@withContext DownloadOutcome.Failed(
                        UpdateErrorKind.DOWNLOAD_FAILED,
                        "Download failed (code $reasonCode)."
                    )
                }
            }
            delay(500L)
        }

        cancelActiveDownload()
        runCatching { targetFile.delete() }
        DownloadOutcome.Failed(UpdateErrorKind.DOWNLOAD_FAILED, "Download timed out.")
    }

    suspend fun verifyDownloadedApk(
        apkFile: File,
        config: AppUpdateConfig
    ): ApkVerificationResult = withContext(Dispatchers.IO) {
        val result = verifier.verify(
            apkFile = apkFile,
            expectedPackageName = appContext.packageName,
            expectedMinimumVersionCode = config.versionCode,
            expectedSha256 = config.sha256Checksum
        )
        if (result is ApkVerificationResult.Invalid) {
            runCatching { apkFile.delete() }
        }
        result
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchSystemInstaller(apkFile: File): Boolean {
        if (!apkFile.exists() || !apkFile.isFile) return false
        return try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(installIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}
