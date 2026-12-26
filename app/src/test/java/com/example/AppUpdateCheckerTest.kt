package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.update.ApkArchiveDetails
import com.example.update.ApkPackageInspector
import com.example.update.ApkVerificationResult
import com.example.update.ApkVerifier
import com.example.update.AppUpdateConfig
import com.example.update.AppUpdateRepository
import com.example.update.AppUpdateSecurity
import com.example.update.UpdateCheckResult
import com.example.update.UpdateErrorKind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateCheckerTest {

    private lateinit var context: Context
    private val appId = "com.aistudio.speakmate.kqzmxp"
    private val trustedUrl =
        "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0077075850.firebasestorage.app/o/apk%2FSpeakMateAI-v2.apk?alt=media"
    private val validSigner = "a".repeat(64)
    private val wrongSigner = "b".repeat(64)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AppUpdateRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun makeRepo(
        clockMs: () -> Long = { 1_000_000L },
        throttleWindowMs: Long = AppUpdateRepository.DEFAULT_THROTTLE_WINDOW_MS,
        fetchJson: suspend (String) -> String
    ): AppUpdateRepository {
        val prefs = context.getSharedPreferences(AppUpdateRepository.PREFS_NAME, Context.MODE_PRIVATE)
        return AppUpdateRepository(
            prefs = prefs,
            configUrlProvider = { "https://speakmateai-english.ishanmukherjee60.workers.dev/app-update.json" },
            clockMs = clockMs,
            throttleWindowMs = throttleWindowMs,
            fetchJson = fetchJson
        )
    }

    private fun makeConfigJson(
        versionCode: Int,
        versionName: String,
        downloadUrl: String = trustedUrl,
        published: Boolean = true,
        forceUpdate: Boolean = false,
        minimumSupportedVersionCode: Int = 1,
        targetAppId: String = appId,
        sha256: String = ""
    ): String = """
        {
          "appId": "$targetAppId",
          "versionCode": $versionCode,
          "versionName": "$versionName",
          "downloadUrl": "$downloadUrl",
          "releaseNotes": ["New features added", "Performance improvements"],
          "minimumSupportedVersionCode": $minimumSupportedVersionCode,
          "forceUpdate": $forceUpdate,
          "published": $published,
          "sha256Checksum": "$sha256"
        }
    """.trimIndent()

    private fun createTempApk(content: String = "fake-apk-bytes"): File {
        val file = File.createTempFile("speakmate-test-", ".apk", context.cacheDir)
        file.writeText(content)
        return file
    }

    // Scenario 1: Installed v1.0, remote v1.0 -> no dialog
    @Test
    fun scenario01_sameVersion_noUpdateDialog() = runTest {
        val repo = makeRepo { makeConfigJson(versionCode = 1, versionName = "1.0.0") }
        val result = repo.checkForUpdate(1, "1.0.0", appId, force = true)
        assertTrue(result is UpdateCheckResult.NoUpdate)
    }

    // Scenario 2: Installed v1.0, remote v2.0 -> update dialog appears
    @Test
    fun scenario02_newerVersion_showsUpdateDialog() = runTest {
        val repo = makeRepo { makeConfigJson(versionCode = 2, versionName = "2.0.0") }
        val result = repo.checkForUpdate(1, "1.0.0", appId, force = true)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val avail = result as UpdateCheckResult.UpdateAvailable
        assertEquals(2, avail.config.versionCode)
        assertEquals("2.0.0", avail.config.versionName)
        assertFalse(avail.isMandatory)
        assertEquals(listOf("New features added", "Performance improvements"), avail.config.releaseNotes)
    }

    // Scenario 3: Installed v2.0, remote v1.0 -> no downgrade
    @Test
    fun scenario03_olderRemoteVersion_neverDowngrades() = runTest {
        val repo = makeRepo { makeConfigJson(versionCode = 1, versionName = "1.0.0") }
        val result = repo.checkForUpdate(2, "2.0.0", appId, force = true)
        assertTrue(result is UpdateCheckResult.NoUpdate)
        assertEquals("already_up_to_date", (result as UpdateCheckResult.NoUpdate).reason)
    }

    // Scenario 4: No internet -> graceful error, app continues normally
    @Test
    fun scenario04_noInternet_failsGracefully() = runTest {
        val repo = makeRepo { throw UnknownHostException("offline") }
        val result = repo.checkForUpdate(1, "1.0.0", appId, force = true)
        assertTrue(result is UpdateCheckResult.Error)
        assertTrue((result as UpdateCheckResult.Error).isOffline)
    }

    // Scenario 5: Force update enabled (and below minimumSupportedVersionCode) -> mandatory dialog
    @Test
    fun scenario05_forceUpdateAndMinSupported_requireMandatoryUpdate() = runTest {
        val forcedRepo = makeRepo {
            makeConfigJson(versionCode = 2, versionName = "2.0.0", forceUpdate = true)
        }
        val forced = forcedRepo.checkForUpdate(1, "1.0.0", appId, force = true) as UpdateCheckResult.UpdateAvailable
        assertTrue(forced.isMandatory)

        // Even with forceUpdate=false, being below minimumSupportedVersionCode makes it mandatory
        val minRepo = makeRepo {
            makeConfigJson(versionCode = 3, versionName = "3.0.0", forceUpdate = false, minimumSupportedVersionCode = 2)
        }
        val minResult = minRepo.checkForUpdate(1, "1.0.0", appId, force = true) as UpdateCheckResult.UpdateAvailable
        assertTrue(minResult.isMandatory)
    }

    // Scenario 6: Invalid APK -> reject installation
    @Test
    fun scenario06_invalidApk_rejected() {
        val tempFile = createTempApk("corrupted-not-a-zip")
        try {
            val verifier = ApkVerifier(object : ApkPackageInspector {
                override fun inspectArchive(apkFile: File): ApkArchiveDetails? = null
                override fun getInstalledSignerDigests(packageName: String): Set<String> = setOf(validSigner)
            })
            val result = verifier.verify(tempFile, expectedPackageName = appId)
            assertTrue(result is ApkVerificationResult.Invalid)
            assertEquals(UpdateErrorKind.INVALID_APK, (result as ApkVerificationResult.Invalid).errorKind)
        } finally {
            tempFile.delete()
        }
    }

    // Scenario 7: Different package name -> reject installation
    @Test
    fun scenario07_differentPackageName_rejected() {
        val tempFile = createTempApk()
        try {
            val verifier = ApkVerifier(object : ApkPackageInspector {
                override fun inspectArchive(apkFile: File) = ApkArchiveDetails(
                    packageName = "com.evil.impostor",
                    versionCode = 2,
                    signerSha256Digests = setOf(validSigner)
                )
                override fun getInstalledSignerDigests(packageName: String) = setOf(validSigner)
            })
            val result = verifier.verify(tempFile, expectedPackageName = appId)
            assertTrue(result is ApkVerificationResult.Invalid)
            assertEquals(UpdateErrorKind.PACKAGE_MISMATCH, (result as ApkVerificationResult.Invalid).errorKind)
        } finally {
            tempFile.delete()
        }
    }

    // Scenario 8: Different signing certificate -> reject installation
    @Test
    fun scenario08_differentSigningCertificate_rejected() {
        val tempFile = createTempApk()
        try {
            val verifier = ApkVerifier(object : ApkPackageInspector {
                override fun inspectArchive(apkFile: File) = ApkArchiveDetails(
                    packageName = appId,
                    versionCode = 2,
                    signerSha256Digests = setOf(wrongSigner)
                )
                override fun getInstalledSignerDigests(packageName: String) = setOf(validSigner)
            })
            val result = verifier.verify(tempFile, expectedPackageName = appId)
            assertTrue(result is ApkVerificationResult.Invalid)
            assertEquals(UpdateErrorKind.SIGNATURE_MISMATCH, (result as ApkVerificationResult.Invalid).errorKind)
        } finally {
            tempFile.delete()
        }
    }

    // Scenario 9: User selects Later -> optional dialog dismissed, mandatory still shown, newer v3 still shown
    @Test
    fun scenario09_userSelectsLater_suppressesOptionalOnly() = runTest {
        var now = 1_000_000L
        var remote = makeConfigJson(versionCode = 2, versionName = "2.0.0", forceUpdate = false)
        val repo = makeRepo(clockMs = { now }, throttleWindowMs = 1_000L) { remote }

        val first = repo.checkForUpdate(1, "1.0.0", appId, force = false)
        assertTrue(first is UpdateCheckResult.UpdateAvailable)

        repo.markVersionDismissed(2)
        now += 5_000L

        val afterLater = repo.checkForUpdate(1, "1.0.0", appId, force = false)
        assertTrue(afterLater is UpdateCheckResult.NoUpdate)
        assertEquals("dismissed_by_user", (afterLater as UpdateCheckResult.NoUpdate).reason)

        // Mandatory update MUST ignore previous "Later"
        remote = makeConfigJson(versionCode = 2, versionName = "2.0.0", forceUpdate = true)
        now += 5_000L
        val forced = repo.checkForUpdate(1, "1.0.0", appId, force = false)
        assertTrue(forced is UpdateCheckResult.UpdateAvailable)

        // A newer release v3.0 MUST appear even though v2.0 was dismissed
        remote = makeConfigJson(versionCode = 3, versionName = "3.0.0", forceUpdate = false)
        now += 5_000L
        val newer = repo.checkForUpdate(1, "1.0.0", appId, force = false)
        assertTrue(newer is UpdateCheckResult.UpdateAvailable)
    }

    // Scenario 10: User installs v2.0 -> future checks report no update
    @Test
    fun scenario10_afterInstallingV2_futureChecksReportNoUpdate() = runTest {
        val repo = makeRepo { makeConfigJson(versionCode = 2, versionName = "2.0.0") }
        repo.markVersionDismissed(2)
        val result = repo.checkForUpdate(2, "2.0.0", appId, force = true)
        assertTrue(result is UpdateCheckResult.NoUpdate)
        assertFalse(repo.isVersionDismissed(2))
    }

    // Additional security & reliability checks
    @Test
    fun securityChecks_httpsAndTrustedDomainAndChecksumAndValidApk() {
        assertTrue(AppUpdateSecurity.isTrustedApkDownloadUrl(trustedUrl))
        assertTrue(AppUpdateSecurity.isTrustedApkDownloadUrl("https://speakmateai-english.ishanmukherjee60.workers.dev/app-update.json"))
        assertFalse(AppUpdateSecurity.isTrustedApkDownloadUrl("http://firebasestorage.googleapis.com/app.apk"))
        assertFalse(AppUpdateSecurity.isTrustedApkDownloadUrl("https://evil.example.com/SpeakMateAI.apk"))
        assertFalse(AppUpdateSecurity.isTrustedApkDownloadUrl("https://127.0.0.1/SpeakMateAI.apk"))
        assertFalse(AppUpdateSecurity.isTrustedApkDownloadUrl("https://user:pass@firebasestorage.googleapis.com/app.apk"))
        assertFalse(AppUpdateSecurity.isTrustedApkDownloadUrl("javascript:alert(1)"))

        assertNull(AppUpdateSecurity.parseAndValidateConfig("not json"))
        assertNotNull(AppUpdateSecurity.parseAndValidateConfig(makeConfigJson(2, "2.0.0")))

        val tempFile = createTempApk("verified-apk-content")
        try {
            val expectedSha = AppUpdateSecurity.sha256Hex(tempFile)
            val verifier = ApkVerifier(object : ApkPackageInspector {
                override fun inspectArchive(apkFile: File) = ApkArchiveDetails(
                    packageName = appId,
                    versionCode = 2,
                    signerSha256Digests = setOf(validSigner)
                )
                override fun getInstalledSignerDigests(packageName: String) = setOf(validSigner)
            })
            val ok = verifier.verify(tempFile, appId, expectedMinimumVersionCode = 2, expectedSha256 = expectedSha)
            assertTrue(ok is ApkVerificationResult.Valid)

            val badSha = verifier.verify(tempFile, appId, expectedMinimumVersionCode = 2, expectedSha256 = "0".repeat(64))
            assertTrue(badSha is ApkVerificationResult.Invalid)
            assertEquals(UpdateErrorKind.CHECKSUM_MISMATCH, (badSha as ApkVerificationResult.Invalid).errorKind)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun throttleWindow_preventsRepeatedBackgroundChecks() = runTest {
        var calls = 0
        var now = 10_000L
        val repo = makeRepo(clockMs = { now }, throttleWindowMs = 30 * 60 * 1000L) {
            calls++
            makeConfigJson(versionCode = 2, versionName = "2.0.0")
        }

        repo.checkForUpdate(1, "1.0.0", appId, force = false)
        assertEquals(1, calls)

        // Rapid foreground resume within 1 minute should be throttled
        now += 60_000L
        val throttled = repo.checkForUpdate(1, "1.0.0", appId, force = false)
        assertTrue(throttled is UpdateCheckResult.NoUpdate)
        assertEquals("throttled", (throttled as UpdateCheckResult.NoUpdate).reason)
        assertEquals(1, calls)

        // Manual forced check bypasses throttle
        repo.checkForUpdate(1, "1.0.0", appId, force = true)
        assertEquals(2, calls)
    }

    @Test
    fun unpublishedConfig_neverShowsUpdate() {
        val cfg = AppUpdateConfig(
            appId = appId,
            versionCode = 99,
            versionName = "99.0.0",
            downloadUrl = trustedUrl,
            published = false
        )
        val result = AppUpdateSecurity.evaluateUpdate(1, "1.0.0", appId, cfg)
        assertTrue(result is UpdateCheckResult.NoUpdate)
    }
}
