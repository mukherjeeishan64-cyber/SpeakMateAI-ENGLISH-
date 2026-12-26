package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URI
import java.security.MessageDigest

/**
 * Security boundary for SpeakMate AI self-hosted APK updates:
 * - Enforces HTTPS-only URLs on strictly allowlisted hosts
 * - Validates remote update JSON schema and prevents downgrades
 * - Verifies downloaded APK integrity, package name, signing certificates,
 *   and optional SHA-256 digest before invoking the official Android installer
 */
object AppUpdateSecurity {
    private val IPV4_LITERAL_RE = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")
    private val SHA256_HEX_RE = Regex("^[a-fA-F0-9]{64}$")
    private val PACKAGE_ID_RE = Regex("^[a-zA-Z0-9._-]{3,120}$")

    private val TRUSTED_DOWNLOAD_HOSTS_EXACT = setOf(
        "firebasestorage.googleapis.com",
        "gen-lang-client-0077075850.firebasestorage.app",
        "gen-lang-client-0077075850.web.app",
        "gen-lang-client-0077075850.firebaseapp.com",
        "speakmateai-english.ishanmukherjee60.workers.dev"
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        coerceInputValues = true
    }

    fun isTrustedHost(hostname: String?): Boolean {
        val host = hostname.orEmpty().trim().lowercase()
        if (host.isEmpty() || host == "localhost" || host.endsWith(".local")) return false
        if (IPV4_LITERAL_RE.matches(host) || host.contains(":")) return false
        if (host in TRUSTED_DOWNLOAD_HOSTS_EXACT) return true
        return host.endsWith(".firebasestorage.app")
    }

    fun isTrustedApkDownloadUrl(rawUrl: String?): Boolean {
        val candidate = rawUrl.orEmpty().trim()
        if (candidate.isEmpty() || candidate.length > 2048) return false
        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrEmpty()) return false
        return isTrustedHost(uri.host)
    }

    fun isTrustedConfigUrl(rawUrl: String?): Boolean = isTrustedApkDownloadUrl(rawUrl)

    fun parseAndValidateConfig(rawJson: String): AppUpdateConfig? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
        val parsed = try {
            json.decodeFromString<AppUpdateConfig>(trimmed)
        } catch (_: Exception) {
            return null
        }
        val cleanAppId = parsed.appId.trim()
        if (cleanAppId.isNotEmpty() && !PACKAGE_ID_RE.matches(cleanAppId)) {
            return null
        }
        val cleanNotes = parsed.releaseNotes
            .map { it.trim().take(300) }
            .filter { it.isNotEmpty() }
            .take(10)
        val cleanSha = parsed.sha256Checksum.trim().lowercase().takeIf { SHA256_HEX_RE.matches(it) }.orEmpty()
        val safeMinSupported = parsed.minimumSupportedVersionCode.coerceAtLeast(1)
        return parsed.copy(
            appId = cleanAppId,
            versionCode = parsed.versionCode.coerceIn(0, 1_000_000),
            versionName = parsed.versionName.trim().take(32),
            downloadUrl = parsed.downloadUrl.trim(),
            releaseNotes = cleanNotes,
            minimumSupportedVersionCode = if (parsed.versionCode > 0) safeMinSupported.coerceAtMost(parsed.versionCode) else 1,
            sha256Checksum = cleanSha,
            releaseDate = parsed.releaseDate.trim().take(64),
            fileSize = parsed.fileSize.trim().take(32)
        )
    }

    fun evaluateUpdate(
        installedVersionCode: Int,
        installedVersionName: String,
        installedPackageName: String,
        config: AppUpdateConfig
    ): UpdateCheckResult {
        if (!config.published) {
            return UpdateCheckResult.NoUpdate("update_unpublished")
        }
        if (config.appId.isBlank() || config.appId != installedPackageName) {
            return UpdateCheckResult.NoUpdate("app_id_mismatch")
        }
        if (config.versionCode <= 0 || config.versionName.isBlank()) {
            return UpdateCheckResult.NoUpdate("invalid_remote_version")
        }
        // Strictly prevent downgrading users to the same or older versionCode.
        if (config.versionCode <= installedVersionCode) {
            return UpdateCheckResult.NoUpdate("already_up_to_date")
        }
        if (!isTrustedApkDownloadUrl(config.downloadUrl)) {
            return UpdateCheckResult.Error("Untrusted or non-HTTPS APK download URL.")
        }
        val isMandatory = config.forceUpdate || installedVersionCode < config.minimumSupportedVersionCode
        return UpdateCheckResult.UpdateAvailable(
            currentVersionCode = installedVersionCode,
            currentVersionName = installedVersionName,
            config = config,
            isMandatory = isMandatory
        )
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val chars = CharArray(digest.size * 2)
        val hex = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        val digest = md.digest()
        val chars = CharArray(digest.size * 2)
        val hex = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }
}

data class ApkArchiveDetails(
    val packageName: String,
    val versionCode: Int,
    val signerSha256Digests: Set<String>
)

interface ApkPackageInspector {
    fun inspectArchive(apkFile: File): ApkArchiveDetails?
    fun getInstalledSignerDigests(packageName: String): Set<String>
}

sealed interface ApkVerificationResult {
    data class Valid(val details: ApkArchiveDetails) : ApkVerificationResult
    data class Invalid(val errorKind: UpdateErrorKind, val reason: String) : ApkVerificationResult
}

/**
 * Verifies that a downloaded file is a real Android APK whose package name,
 * signing certificate, and optional SHA-256 digest match the installed app.
 */
class ApkVerifier(
    private val inspector: ApkPackageInspector
) {
    fun verify(
        apkFile: File,
        expectedPackageName: String,
        expectedMinimumVersionCode: Int = 1,
        expectedSha256: String = ""
    ): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult.Invalid(UpdateErrorKind.INVALID_APK, "Downloaded APK file is missing or empty.")
        }

        if (expectedSha256.isNotBlank()) {
            val actualSha = try {
                AppUpdateSecurity.sha256Hex(apkFile)
            } catch (_: Exception) {
                return ApkVerificationResult.Invalid(UpdateErrorKind.CHECKSUM_MISMATCH, "Failed to compute APK checksum.")
            }
            if (!actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                return ApkVerificationResult.Invalid(UpdateErrorKind.CHECKSUM_MISMATCH, "APK SHA-256 checksum mismatch.")
            }
        }

        val archive = inspector.inspectArchive(apkFile)
            ?: return ApkVerificationResult.Invalid(UpdateErrorKind.INVALID_APK, "File is not a valid Android APK package.")

        if (archive.packageName != expectedPackageName) {
            return ApkVerificationResult.Invalid(
                UpdateErrorKind.PACKAGE_MISMATCH,
                "APK package name does not match this app."
            )
        }

        if (archive.versionCode < expectedMinimumVersionCode) {
            return ApkVerificationResult.Invalid(
                UpdateErrorKind.INVALID_APK,
                "Downloaded APK version is older than required."
            )
        }

        val installedSigners = inspector.getInstalledSignerDigests(expectedPackageName)
        if (installedSigners.isEmpty() || archive.signerSha256Digests.isEmpty()) {
            return ApkVerificationResult.Invalid(
                UpdateErrorKind.SIGNATURE_MISMATCH,
                "Could not verify APK signing certificate."
            )
        }

        val matchesCertificate = installedSigners.any { it in archive.signerSha256Digests }
        if (!matchesCertificate) {
            return ApkVerificationResult.Invalid(
                UpdateErrorKind.SIGNATURE_MISMATCH,
                "APK signing certificate does not match the installed app."
            )
        }

        return ApkVerificationResult.Valid(archive)
    }
}

class AndroidApkPackageInspector(
    private val context: Context
) : ApkPackageInspector {

    @Suppress("DEPRECATION")
    override fun inspectArchive(apkFile: File): ApkArchiveDetails? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = try {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } catch (_: Exception) {
            null
        } ?: return null

        val pkgName = info.packageName.orEmpty()
        if (pkgName.isBlank()) return null

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            info.versionCode
        }
        val digests = extractSignerDigests(info)
        return ApkArchiveDetails(
            packageName = pkgName,
            versionCode = versionCode,
            signerSha256Digests = digests
        )
    }

    @Suppress("DEPRECATION")
    override fun getInstalledSignerDigests(packageName: String): Set<String> {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = try {
            pm.getPackageInfo(packageName, flags)
        } catch (_: Exception) {
            return emptySet()
        }
        return extractSignerDigests(info)
    }

    @Suppress("DEPRECATION")
    private fun extractSignerDigests(info: PackageInfo): Set<String> {
        val digests = linkedSetOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            val signatures = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            signatures?.forEach { sig ->
                digests.add(AppUpdateSecurity.sha256Hex(sig.toByteArray()))
            }
        } else {
            info.signatures?.forEach { sig ->
                digests.add(AppUpdateSecurity.sha256Hex(sig.toByteArray()))
            }
        }
        return digests
    }
}
