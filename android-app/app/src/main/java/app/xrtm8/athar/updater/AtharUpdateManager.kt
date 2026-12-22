package app.xrtm8.athar.updater

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import app.xrtm8.athar.BuildConfig
import app.xrtm8.athar.MainActivity
import app.xrtm8.athar.model.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class AtharUpdateManager(rawContext: Context) {
    private val context: Context = rawContext.applicationContext
    private val downloadMutex = kotlinx.coroutines.sync.Mutex()
    companion object {
        private const val TAG = "AtharUpdateManager"
        private const val CHANNEL_ID = "athar_updates"
        private const val NOTIFICATION_ID = 1001
        const val GITHUB_REPO = "XRTM8/Athar-Studio"
        const val REPO_URL = "https://github.com/$GITHUB_REPO"
        private const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

        data class ReleaseAsset(val name: String, val downloadUrl: String)

        fun selectBestApkAsset(
            assets: List<ReleaseAsset>,
            deviceAbis: Array<String>? = null
        ): String? {
            if (assets.isEmpty()) return null
            if (assets.size == 1) return assets.first().downloadUrl

            val supportedAbis = deviceAbis ?: Build.SUPPORTED_ABIS ?: emptyArray()
            val isArm64 = supportedAbis.any {
                it.contains("arm64", ignoreCase = true) || it.contains("aarch64", ignoreCase = true)
            }

            if (isArm64) {
                val arm64Asset = assets.find {
                    it.name.contains("arm64", ignoreCase = true) ||
                        it.name.contains("aarch64", ignoreCase = true) ||
                        it.name.contains("arm64-v8a", ignoreCase = true)
                }
                if (arm64Asset != null) {
                    runCatching { Log.i(TAG, "Selected native ARM64-v8a asset: ${arm64Asset.name}") }
                    return arm64Asset.downloadUrl
                }
            }

            val universalAsset = assets.find { it.name.contains("universal", ignoreCase = true) }
            if (universalAsset != null) {
                return universalAsset.downloadUrl
            }

            return assets.first().downloadUrl
        }

        internal fun buildFallbackApkUrl(tagName: String): String =
            "$REPO_URL/releases/latest/download/athar-$tagName-universal.apk"

        internal fun isUpgradeVersionCode(archiveVersionCode: Long, installedVersionCode: Long): Boolean =
            archiveVersionCode > installedVersionCode
    }

    private val _updateState = MutableStateFlow<UpdateInfo?>(null)
    val updateState: StateFlow<UpdateInfo?> = _updateState.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    private val _updateError = MutableStateFlow<String?>(null)
    val updateError: StateFlow<String?> = _updateError.asStateFlow()

    fun clearUpdateError() {
        _updateError.value = null
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        val name = "تحديثات تطبيق أَثَــر"
        val descriptionText = "إشعارات اختيارية عند توفر إصدارات وتحديثات جديدة للتطبيق"
        val importance = NotificationManager.IMPORTANCE_LOW
        val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
            description = descriptionText
            enableLights(false)
            enableVibration(false)
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    fun isNewerVersion(remoteTag: String, localVersionName: String): Boolean {
        val cleanRemote = remoteTag.removePrefix("v").trim().substringBefore('-')
        val cleanLocal = localVersionName.removePrefix("v").trim().substringBefore('-')
        if (cleanRemote == cleanLocal) return false

        val remoteParts = cleanRemote.split(".").mapNotNull { it.toIntOrNull() }
        val localParts = cleanLocal.split(".").mapNotNull { it.toIntOrNull() }

        val length = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until length) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    suspend fun checkForUpdates(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        showNotificationOnFound: Boolean = true
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(RELEASES_API_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "Athar-App-Android")
            }

            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)

                val tagName = json.optString("tag_name", "").trim()
                val body = json.optString("body", "تحسينات وإصلاحات")

                val apkAssets = ArrayList<ReleaseAsset>()
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        val dUrl = asset.optString("browser_download_url", "")
                        if (name.endsWith(".apk", ignoreCase = true) && dUrl.startsWith("https://")) {
                            apkAssets.add(ReleaseAsset(name, dUrl))
                        }
                    }
                }

                val downloadUrl = selectBestApkAsset(apkAssets) ?: ""
                val cleanTag = tagName.removePrefix("v")

                if (isNewerVersion(tagName, currentVersionName) && downloadUrl.isNotEmpty()) {
                    val updateInfo = UpdateInfo(
                        hasUpdate = true,
                        latestVersionName = cleanTag,
                        latestVersionCode = 0,
                        releaseNotes = body,
                        downloadUrl = downloadUrl,
                        isMandatory = false
                    )
                    _updateState.value = updateInfo

                    if (showNotificationOnFound) {
                        showGentleNotification(updateInfo)
                    }
                    return@withContext updateInfo
                } else {
                    _updateState.value = null
                    return@withContext UpdateInfo(
                        hasUpdate = false,
                        latestVersionName = cleanTag.ifBlank { currentVersionName },
                        latestVersionCode = 0,
                        releaseNotes = "",
                        downloadUrl = "",
                        isMandatory = false
                    )
                }
            } else {
                // Zero-rate-limit fallback via GitHub web redirect
                val redirectConn = (URL("$REPO_URL/releases/latest").openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = 7000
                    readTimeout = 7000
                    setRequestProperty("User-Agent", "Athar-App-Android")
                }
                try {
                    val code = redirectConn.responseCode
                    val location = if (code in 300..399) redirectConn.getHeaderField("Location").orEmpty() else ""
                    val tagName = location.substringAfterLast("/tag/", "").trim()
                    val isValidTag = Regex("^[vV]?[0-9]+(\\.[0-9]+)*(-[a-zA-Z0-9._-]+)?$").matches(tagName)
                    if (isValidTag && isNewerVersion(tagName, currentVersionName)) {
                        val cleanTag = tagName.removePrefix("v")
                        val updateInfo = UpdateInfo(
                            hasUpdate = true,
                            latestVersionName = cleanTag,
                            latestVersionCode = 0,
                            releaseNotes = "إصدار جديد متوفر على GitHub",
                            downloadUrl = buildFallbackApkUrl(tagName),
                            isMandatory = false
                        )
                        _updateState.value = updateInfo
                        if (showNotificationOnFound) showGentleNotification(updateInfo)
                        return@withContext updateInfo
                    } else {
                        _updateState.value = null
                        return@withContext UpdateInfo(
                            hasUpdate = false,
                            latestVersionName = tagName.removePrefix("v").ifBlank { currentVersionName },
                            latestVersionCode = 0,
                            releaseNotes = "",
                            downloadUrl = "",
                            isMandatory = false
                        )
                    }
                } finally {
                    runCatching { redirectConn.disconnect() }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Update check completed without update or offline: ${e.message}")
        } finally {
            conn?.disconnect()
        }
        null
    }

    private fun showGentleNotification(updateInfo: UpdateInfo) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("SHOW_UPDATE_DIALOG", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("يتوفر إصدار جديد من أَثَــر (${updateInfo.latestVersionName})")
            .setContentText("انقر للاطلاع على التحديثات والميزات الجديدة (اختياري)")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    suspend fun downloadAndInstallApk(downloadUrl: String) {
        if (!downloadMutex.tryLock()) return
        try {
            withContext(Dispatchers.IO) {
            var activeConn: HttpURLConnection? = null
            val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
            val uniqueName = "athar-update-${System.currentTimeMillis()}"
            val tempPartFile = File(updatesDir, "$uniqueName.apk.part")
            val apkFile = File(updatesDir, "$uniqueName.apk")

            fun isAllowedGitHubHttps(rawUrl: String): Boolean {
                val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return false
                if (!parsed.protocol.equals("https", ignoreCase = true)) return false
                val host = parsed.host.lowercase()
                return host == "github.com" ||
                    host == "api.github.com" ||
                    host == "objects.githubusercontent.com" ||
                    host == "release-assets.githubusercontent.com" ||
                    host.endsWith(".githubusercontent.com")
            }

            try {
                _updateError.value = null
                require(isAllowedGitHubHttps(downloadUrl)) { "يُرفض تنزيل التحديث من مصدر غير موثوق" }
                _downloadProgress.value = 0.05f

                var currentUrl = downloadUrl
                var redirects = 0
                while (true) {
                    require(isAllowedGitHubHttps(currentUrl)) { "تم رفض إعادة توجيه إلى مصدر غير موثوق" }
                    val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty("User-Agent", "Athar-App-Android")
                        connect()
                    }
                    activeConn = conn

                    val code = conn.responseCode
                    if ((code == HttpURLConnection.HTTP_MOVED_PERM ||
                            code == HttpURLConnection.HTTP_MOVED_TEMP ||
                            code == HttpURLConnection.HTTP_SEE_OTHER ||
                            code == 307 || code == 308) && redirects < 5
                    ) {
                        val location = conn.getHeaderField("Location")
                        conn.disconnect()
                        activeConn = null
                        if (!location.isNullOrBlank()) {
                            currentUrl = URL(URL(currentUrl), location).toString()
                            redirects++
                            continue
                        }
                    }
                    check(code == HttpURLConnection.HTTP_OK) { "فشل تنزيل التحديث: HTTP $code" }
                    break
                }

                val conn = checkNotNull(activeConn)
                val maxApkBytes = 200L * 1024L * 1024L
                val fileLength = conn.contentLengthLong
                if (fileLength > maxApkBytes) {
                    _updateError.value = "حجم ملف التحديث يتجاوز الحد المسموح"
                    _downloadProgress.value = null
                    return@withContext
                }
                if (tempPartFile.exists()) tempPartFile.delete()
                if (apkFile.exists()) apkFile.delete()

                var total = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(tempPartFile).use { output ->
                        val data = ByteArray(8192)
                        var count: Int
                        while (input.read(data).also { count = it } != -1) {
                            total += count
                            if (total > maxApkBytes) {
                                tempPartFile.delete()
                                _updateError.value = "حجم ملف التحديث يتجاوز الحد المسموح"
                                _downloadProgress.value = null
                                return@withContext
                            }
                            if (fileLength > 0L) {
                                _downloadProgress.value = (total.toFloat() / fileLength.toFloat()).coerceIn(0f, 1f)
                            }
                            output.write(data, 0, count)
                        }
                        output.flush()
                    }
                }

                if (fileLength > 0L && total != fileLength) {
                    tempPartFile.delete()
                    Log.e(TAG, "Incomplete APK download: $total of $fileLength bytes")
                    _updateError.value = "انقطع تنزيل التحديث قبل اكتماله، حاول مجدداً"
                    _downloadProgress.value = null
                    return@withContext
                }
                check(tempPartFile.renameTo(apkFile)) { "تعذر تجهيز ملف الحزمة للتثبيت" }
                _downloadProgress.value = null

                if (!verifyDownloadedApkMatchesInstalledSignature(apkFile)) {
                    apkFile.delete()
                    Log.e(TAG, "Downloaded APK failed package or signing certificate verification")
                    _updateError.value = "تعذر التحقق من توقيع حزمة التحديث"
                    return@withContext
                }

                installApk(apkFile)
            } catch (e: kotlinx.coroutines.CancellationException) {
                tempPartFile.delete()
                _downloadProgress.value = null
                throw e
            } catch (e: Exception) {
                tempPartFile.delete()
                Log.e(TAG, "Download and install failed: ${e.message}")
                _updateError.value = e.message?.takeIf { it.isNotBlank() } ?: "تعذر تنزيل التحديث"
                _downloadProgress.value = null
            } finally {
                activeConn?.disconnect()
            }
        }
        } finally {
            downloadMutex.unlock()
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyDownloadedApkMatchesInstalledSignature(apkFile: File): Boolean {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false
        if (archiveInfo.packageName != context.packageName) return false

        val installedInfo = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull() ?: return false
        val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archiveInfo.longVersionCode else archiveInfo.versionCode.toLong()
        val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) installedInfo.longVersionCode else installedInfo.versionCode.toLong()
        if (!isUpgradeVersionCode(archiveCode, installedCode)) return false

        val installedDigests = extractSigningSha256Digests(installedInfo)
        val archiveDigests = extractSigningSha256Digests(archiveInfo)
        if (installedDigests.isEmpty() || archiveDigests.isEmpty()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            (installedInfo.signingInfo?.hasMultipleSigners() == true || archiveInfo.signingInfo?.hasMultipleSigners() == true)
        ) {
            archiveDigests == installedDigests
        } else {
            archiveDigests.any { it in installedDigests }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSigningSha256Digests(pkgInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
        } else {
            pkgInfo.signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun installApk(file: File) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(
                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(settingsIntent)
                _updateError.value = "يرجى تفعيل إذن تثبيت التطبيقات ثم إعادة المحاولة"
                return
            }

            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(installIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Launch installer failed: ${e.message}")
            _updateError.value = "تعذر فتح مثبّت التحديث"
        }
    }

    fun dismissUpdate() {
        _updateState.value = null
    }
}
