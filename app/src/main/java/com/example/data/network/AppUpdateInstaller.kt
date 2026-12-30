package com.example.data.network

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.data.model.AppReleaseInfo
import java.lang.ref.WeakReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class AppUpdateInstaller(
    private val context: Context,
    httpClient: OkHttpClient,
) {
    sealed interface InstallEvent {
        data object Launched : InstallEvent
        data object Success : InstallEvent
        data class Failed(val message: String) : InstallEvent
    }

    private val downloadClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    suspend fun downloadAndVerifyApk(
        release: AppReleaseInfo,
        onProgress: (progress: Float, downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val downloadUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("This GitHub release does not contain an APK asset.")

            // Store in persistent app-private filesDir so the OS cannot evict the APK mid-install
            val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old ->
                runCatching { old.delete() }
            }
            // Also clean legacy cacheDir/updates if present
            runCatching { File(context.cacheDir, "updates").deleteRecursively() }

            val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val tempFile = File(updatesDir, "LunaMusic-v$safeVersion.tmp")
            val targetFile = File(updatesDir, "LunaMusic-v$safeVersion.apk")

            val request = Request.Builder()
                .url(downloadUrl)
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                .header("User-Agent", "LunaMusic-Android")
                .header("Cache-Control", "no-cache")
                .get()
                .build()

            var expectedBytes = -1L
            var downloadedBytes = 0L

            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Failed to download update (HTTP ${response.code}).")
                }
                val body = response.body
                    ?: throw IllegalStateException("Empty response body while downloading update.")
                expectedBytes = body.contentLength()

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var lastReportedPercent = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (expectedBytes > 0L) {
                                val pct = ((downloadedBytes * 100L) / expectedBytes).toInt()
                                if (pct != lastReportedPercent) {
                                    lastReportedPercent = pct
                                    onProgress(
                                        (downloadedBytes.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 1f),
                                        downloadedBytes,
                                        expectedBytes,
                                    )
                                }
                            } else {
                                onProgress(-1f, downloadedBytes, -1L)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (expectedBytes > 0L && downloadedBytes != expectedBytes) {
                runCatching { tempFile.delete() }
                throw IllegalStateException(
                    "Download stopped early ($downloadedBytes / $expectedBytes bytes). Please retry.",
                )
            }

            if (!tempFile.exists() || tempFile.length() < 100_000L) {
                runCatching { tempFile.delete() }
                throw IllegalStateException("Downloaded APK file appears incomplete.")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            verifyApkForInPlaceUpdate(targetFile, release)
            targetFile
        }
    }

    /**
     * Launches Android's system package installer directly via FileProvider ACTION_VIEW from a
     * foreground Activity context (preventing Android 12-15 / OEM Background Activity Launch
     * blocks that commonly break BroadcastReceiver PackageInstaller trampolines), with a clean
     * PackageInstaller.Session fallback.
     */
    suspend fun launchPackageInstaller(apkFile: File, launcherContext: Context = currentActivity() ?: context) {
        abandonStaleSessions()
        val effectiveContext = currentActivity() ?: launcherContext
        val viewResult = withContext(Dispatchers.Main) {
            runCatching {
                installViaFileProviderIntent(apkFile, effectiveContext)
            }
        }
        if (viewResult.isSuccess) {
            emitEvent(InstallEvent.Launched)
            return
        }

        val sessionResult = withContext(Dispatchers.IO) {
            runCatching {
                installViaPackageInstallerSession(apkFile)
            }
        }
        if (sessionResult.isFailure) {
            throw (viewResult.exceptionOrNull() ?: sessionResult.exceptionOrNull()
                ?: IllegalStateException("Unable to launch Android package installer."))
        }
    }

    private fun abandonStaleSessions() {
        runCatching {
            val pi = context.packageManager.packageInstaller
            pi.mySessions.forEach { info ->
                runCatching { pi.abandonSession(info.sessionId) }
            }
        }
    }

    private fun installViaPackageInstallerSession(apkFile: File) {
        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setPackageSource(PackageInstaller.PACKAGE_SOURCE_OTHER)
            }
        }

        val sessionId = packageInstaller.createSession(params)
        packageInstaller.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0L, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        out.write(buffer, 0, read)
                    }
                }
                session.fsync(out)
            }

            val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                action = "com.example.ACTION_UPDATE_INSTALL_STATUS"
                `package` = context.packageName
            }
            val mutabilityFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or mutabilityFlag,
            )
            session.commit(pendingIntent.intentSender)
        }
    }

    private fun installViaFileProviderIntent(apkFile: File, launcherContext: Context) {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val isActivityContext = launcherContext is Activity
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addCategory(Intent.CATEGORY_DEFAULT)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!isActivityContext) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(
                installIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(installIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        if (resolveInfos.isEmpty()) {
            throw IllegalStateException("No system package installer activity resolved ACTION_VIEW.")
        }
        for (info in resolveInfos) {
            runCatching {
                context.grantUriPermission(
                    info.activityInfo.packageName,
                    contentUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        val systemInstaller = resolveInfos.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName.orEmpty()
            pkg.contains("packageinstaller", ignoreCase = true)
        }
        if (systemInstaller != null) {
            installIntent.setClassName(
                systemInstaller.activityInfo.packageName,
                systemInstaller.activityInfo.name,
            )
        }
        launcherContext.startActivity(installIntent)
    }

    private fun verifyApkForInPlaceUpdate(apkFile: File, release: AppReleaseInfo) {
        val pm = context.packageManager
        val archiveInfo = getArchivePackageInfo(pm, apkFile.absolutePath)
            ?: throw IllegalStateException("Downloaded file is not a valid Android APK.")

        if (archiveInfo.packageName != context.packageName) {
            runCatching { apkFile.delete() }
            throw IllegalStateException("APK package ID (${archiveInfo.packageName}) does not match Luna Music.")
        }

        val installedInfo = getInstalledPackageInfo(pm, context.packageName)
        if (installedInfo != null) {
            val archiveCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
            val installedCode = PackageInfoCompat.getLongVersionCode(installedInfo)
            val archiveName = archiveInfo.versionName.orEmpty()
            val installedName = installedInfo.versionName ?: BuildConfig.VERSION_NAME

            if (archiveCode < installedCode) {
                runCatching { apkFile.delete() }
                throw IllegalStateException(
                    "GitHub APK has an older version code ($archiveCode < $installedCode). Android does not allow downgrading in-place.",
                )
            }

            val isVersionUp = archiveCode > installedCode ||
                GitHubUpdateClient.isNewerVersion(archiveName, installedName) ||
                GitHubUpdateClient.isNewerVersion(release.versionName, installedName)
            if (!isVersionUp) {
                runCatching { apkFile.delete() }
                throw IllegalStateException(
                    "GitHub release v${release.versionName} matches your installed build (v$installedName). No update needed.",
                )
            }

            val installedSigs = extractSigningDigests(installedInfo)
            val archiveSigs = extractSigningDigests(archiveInfo)
            if (installedSigs.isNotEmpty() && archiveSigs.isNotEmpty() &&
                installedSigs.intersect(archiveSigs).isEmpty()
            ) {
                runCatching { apkFile.delete() }
                val installedShort = installedSigs.first().take(8).uppercase()
                val archiveShort = archiveSigs.first().take(8).uppercase()
                throw IllegalStateException(
                    "Signing key mismatch (Installed: $installedShort vs GitHub APK: $archiveShort). " +
                        "Android only allows updating builds signed with the same key. Ensure your GitHub release uses the same keystore.",
                )
            }
        }
    }

    private fun getArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong() or PackageManager.GET_SIGNATURES.toLong()
            pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(
                apkPath,
                PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
        }
    }

    private fun getInstalledPackageInfo(pm: PackageManager, pkg: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong() or PackageManager.GET_SIGNATURES.toLong()
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(
                    pkg,
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    private fun extractSigningDigests(info: PackageInfo): Set<String> {
        val digest = MessageDigest.getInstance("SHA-256")
        val collected = mutableListOf<ByteArray>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                val certs = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                certs?.forEach { collected.add(it.toByteArray()) }
            }
        }
        if (collected.isEmpty()) {
            @Suppress("DEPRECATION")
            info.signatures?.forEach { collected.add(it.toByteArray()) }
        }
        if (collected.isEmpty()) return emptySet()

        return collected.map { bytes ->
            digest.reset()
            digest.digest(bytes).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    companion object {
        private val _installEvents = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 4)
        val installEvents: SharedFlow<InstallEvent> = _installEvents.asSharedFlow()

        @Volatile
        private var currentActivityRef: WeakReference<Activity>? = null

        fun attachActivity(activity: Activity) {
            currentActivityRef = WeakReference(activity)
        }

        fun detachActivity(activity: Activity) {
            if (currentActivityRef?.get() === activity) {
                currentActivityRef = null
            }
        }

        fun currentActivity(): Activity? =
            currentActivityRef?.get()?.takeUnless { it.isFinishing || it.isDestroyed }

        fun emitEvent(event: InstallEvent) {
            _installEvents.tryEmit(event)
        }
    }
}
