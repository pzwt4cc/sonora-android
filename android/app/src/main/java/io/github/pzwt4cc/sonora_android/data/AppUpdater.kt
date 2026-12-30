package io.github.pzwt4cc.sonora_android.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.pzwt4cc.sonora_android.MainActivity
import io.github.pzwt4cc.sonora_android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

private const val LATEST_RELEASE_API = "https://api.github.com/repos/pzwt4cc/sonora-android/releases/latest"
private const val ALL_RELEASES_API = "https://api.github.com/repos/pzwt4cc/sonora-android/releases?per_page=10"
private const val USER_AGENT = "Sonora-Android"
private const val UPDATER_PREFS = "sonora_updater"
private const val KEY_LAST_CHECK_DAY = "last_check_day"
private const val KEY_CACHED_TAG = "cached_tag"
private const val KEY_CACHED_URL = "cached_url"
private const val KEY_CACHED_SIZE = "cached_size"
private const val KEY_LAST_NOTIFIED_TAG = "last_notified_tag"
private const val UPDATE_NOTIFICATION_CHANNEL_ID = "sonora_updates"
private const val UPDATE_NOTIFICATION_ID = 4201

internal const val UPDATE_CHANNEL_STABLE = "stable"
internal const val UPDATE_CHANNEL_NIGHTLY = "nightly"

internal data class AppReleaseInfo(
    val tagName: String,
    val version: String,
    val apkUrl: String,
    val sizeBytes: Long,
)

internal sealed interface AppUpdateStatus {
    data object Idle : AppUpdateStatus
    data object Checking : AppUpdateStatus
    data class UpToDate(val currentVersion: String) : AppUpdateStatus
    data class Available(val release: AppReleaseInfo) : AppUpdateStatus
    data class Downloading(val release: AppReleaseInfo, val progress: Float?) : AppUpdateStatus
    data class ReadyToInstall(val release: AppReleaseInfo, val apkFile: File) : AppUpdateStatus
    data object Failed : AppUpdateStatus
}

private data class ParsedVersion(
    val parts: List<Int>,
    val isPreRelease: Boolean,
    val preTag: String,
)

private fun parseVersion(raw: String): ParsedVersion {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V")
    val dashIndex = cleaned.indexOf('-')
    val core = if (dashIndex >= 0) cleaned.substring(0, dashIndex) else cleaned
    val pre = if (dashIndex >= 0) cleaned.substring(dashIndex + 1).trim() else ""
    val parts = core.split('.').map { segment ->
        segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }
    return ParsedVersion(parts = parts, isPreRelease = pre.isNotEmpty(), preTag = pre)
}

internal fun isNewerVersion(remote: String, current: String, allowPreRelease: Boolean = false): Boolean {
    val r = parseVersion(remote)
    if (!allowPreRelease && r.isPreRelease) return false
    val c = parseVersion(current)
    val len = maxOf(r.parts.size, c.parts.size)
    for (i in 0 until len) {
        val rv = r.parts.getOrElse(i) { 0 }
        val cv = c.parts.getOrElse(i) { 0 }
        if (rv != cv) return rv > cv
    }
    if (c.isPreRelease && !r.isPreRelease) return true
    if (allowPreRelease && r.isPreRelease && c.isPreRelease) {
        return comparePreReleaseTags(r.preTag, c.preTag) > 0
    }
    return false
}

private fun comparePreReleaseTags(a: String, b: String): Int {
    val pa = a.split('.', '-', '_')
    val pb = b.split('.', '-', '_')
    val n = maxOf(pa.size, pb.size)
    for (i in 0 until n) {
        val sa = pa.getOrNull(i) ?: return -1
        val sb = pb.getOrNull(i) ?: return 1
        val na = sa.toLongOrNull()
        val nb = sb.toLongOrNull()
        val cmp = if (na != null && nb != null) na.compareTo(nb) else sa.compareTo(sb)
        if (cmp != 0) return cmp
    }
    return 0
}

private fun safeReleaseFileName(version: String): String {
    val clean = version.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.')
    return "sonora-${clean.ifEmpty { "update" }}.apk"
}

internal fun notifyUpdateAvailable(
    context: Context,
    release: AppReleaseInfo,
    title: String,
    message: String,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    val prefs = context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
    if (prefs.getString(KEY_LAST_NOTIFIED_TAG, null) == release.tagName) return
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    runCatching {
        if (nm.getNotificationChannel(UPDATE_NOTIFICATION_CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    UPDATE_NOTIFICATION_CHANNEL_ID,
                    title,
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, UPDATE_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sonora_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
        nm.notify(UPDATE_NOTIFICATION_ID, notification)
        prefs.edit().putString(KEY_LAST_NOTIFIED_TAG, release.tagName).apply()
    }
}

internal fun shouldAutoCheckUpdates(
    context: Context,
    todayEpochDay: Long = LocalDate.now().toEpochDay(),
): Boolean {
    val lastCheckDay = context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
        .getLong(KEY_LAST_CHECK_DAY, Long.MIN_VALUE)
    return lastCheckDay != todayEpochDay
}

internal fun cachedAvailableUpdate(
    context: Context,
    currentVersion: String,
    channel: String = UPDATE_CHANNEL_STABLE,
): AppUpdateStatus? {
    val prefs = context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
    val tag = prefs.getString(KEY_CACHED_TAG, null)?.takeIf { it.isNotBlank() } ?: return null
    val url = prefs.getString(KEY_CACHED_URL, null)?.takeIf { it.isNotBlank() } ?: return null
    if (!isNewerVersion(tag, currentVersion, allowPreRelease = channel == UPDATE_CHANNEL_NIGHTLY)) return null
    val size = prefs.getLong(KEY_CACHED_SIZE, -1L)
    val release = AppReleaseInfo(
        tagName = tag,
        version = tag.removePrefix("v").removePrefix("V"),
        apkUrl = url,
        sizeBytes = size,
    )
    val apk = cachedReleaseApk(context, release)
    return if (apk != null) AppUpdateStatus.ReadyToInstall(release, apk) else AppUpdateStatus.Available(release)
}

internal fun saveUpdateCheckResult(
    context: Context,
    status: AppUpdateStatus,
    todayEpochDay: Long = LocalDate.now().toEpochDay(),
) {
    if (status !is AppUpdateStatus.UpToDate &&
        status !is AppUpdateStatus.Available &&
        status !is AppUpdateStatus.ReadyToInstall
    ) {
        return
    }
    val editor = context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putLong(KEY_LAST_CHECK_DAY, todayEpochDay)
    val release = when (status) {
        is AppUpdateStatus.Available -> status.release
        is AppUpdateStatus.ReadyToInstall -> status.release
        else -> null
    }
    if (release != null) {
        editor
            .putString(KEY_CACHED_TAG, release.tagName)
            .putString(KEY_CACHED_URL, release.apkUrl)
            .putLong(KEY_CACHED_SIZE, release.sizeBytes)
    } else {
        editor
            .remove(KEY_CACHED_TAG)
            .remove(KEY_CACHED_URL)
            .remove(KEY_CACHED_SIZE)
    }
    editor.apply()
}

internal fun cachedReleaseApk(context: Context, release: AppReleaseInfo): File? {
    val dir = File(context.cacheDir, "updates")
    val file = File(dir, safeReleaseFileName(release.version))
    if (!file.isFile) return null
    if (release.sizeBytes > 0L && file.length() != release.sizeBytes) return null
    return file.takeIf { it.length() > 0L }
}

private fun parseReleaseObject(
    json: JSONObject,
    currentVersion: String,
    allowPreRelease: Boolean,
): AppReleaseInfo? {
    if (json.optBoolean("draft", false)) return null
    if (!allowPreRelease && json.optBoolean("prerelease", false)) return null
    val tagName = json.optString("tag_name").trim()
    if (tagName.isEmpty()) return null
    if (!isNewerVersion(tagName, currentVersion, allowPreRelease = allowPreRelease)) return null
    val assets = json.optJSONArray("assets") ?: JSONArray()
    var fallbackAsset: JSONObject? = null
    var preferredAsset: JSONObject? = null
    for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name")
        if (!name.endsWith(".apk", ignoreCase = true)) continue
        if (fallbackAsset == null) fallbackAsset = asset
        if (name.contains("arm64", ignoreCase = true)) {
            preferredAsset = asset
            break
        }
    }
    val chosen = preferredAsset ?: fallbackAsset
    val apkUrl = chosen?.optString("browser_download_url").orEmpty().trim()
    if (apkUrl.isEmpty()) return null
    val sizeBytes = chosen?.optLong("size", -1L) ?: -1L
    return AppReleaseInfo(
        tagName = tagName,
        version = tagName.removePrefix("v").removePrefix("V"),
        apkUrl = apkUrl,
        sizeBytes = sizeBytes,
    )
}

internal suspend fun checkLatestRelease(
    currentVersion: String,
    channel: String = UPDATE_CHANNEL_STABLE,
): AppUpdateStatus =
    withContext(Dispatchers.IO) {
        val isNightly = channel == UPDATE_CHANNEL_NIGHTLY
        val endpoint = if (isNightly) ALL_RELEASES_API else LATEST_RELEASE_API
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext AppUpdateStatus.UpToDate(currentVersion)
            }
            if (code !in 200..299) {
                return@withContext AppUpdateStatus.Failed
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val release = if (isNightly) {
                val arr = JSONArray(body)
                var chosen: AppReleaseInfo? = null
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val parsed = parseReleaseObject(obj, currentVersion, allowPreRelease = true)
                    if (parsed != null && (chosen == null || isNewerVersion(parsed.tagName, chosen.tagName, allowPreRelease = true))) {
                        chosen = parsed
                    }
                }
                chosen
            } else {
                parseReleaseObject(JSONObject(body), currentVersion, allowPreRelease = false)
            }
            if (release != null) {
                AppUpdateStatus.Available(release)
            } else {
                AppUpdateStatus.UpToDate(currentVersion)
            }
        } catch (_: Throwable) {
            AppUpdateStatus.Failed
        } finally {
            conn?.disconnect()
        }
    }

internal suspend fun downloadReleaseApk(
    context: Context,
    release: AppReleaseInfo,
    onProgress: (Float?) -> Unit,
): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val finalFile = File(dir, safeReleaseFileName(release.version))
        if (release.sizeBytes > 0L && finalFile.isFile && finalFile.length() == release.sizeBytes) {
            return@runCatching finalFile
        }
        dir.listFiles()?.forEach { existing ->
            if (existing.name != finalFile.name) {
                existing.delete()
            }
        }
        val partFile = File(dir, "${safeReleaseFileName(release.version)}.part")
        partFile.delete()

        var currentUrl = release.apkUrl
        var conn: HttpURLConnection? = null
        try {
            var redirects = 0
            while (true) {
                val targetUrl = URL(currentUrl)
                if (!targetUrl.protocol.equals("https", ignoreCase = true)) {
                    error("Refusing non-HTTPS update URL")
                }
                conn?.disconnect()
                conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                val status = conn.responseCode
                if (status in 300..399) {
                    val location = conn.getHeaderField("Location").orEmpty()
                    if (location.isBlank()) {
                        error("Missing redirect location ($status)")
                    }
                    if (redirects >= 5) {
                        error("Too many redirects ($status)")
                    }
                    currentUrl = URL(targetUrl, location).toString()
                    redirects++
                    continue
                }
                if (status !in 200..299) {
                    error("HTTP $status")
                }
                break
            }

            val activeConn = checkNotNull(conn) { "Missing download connection" }
            val totalBytes = activeConn.contentLengthLong.takeIf { it > 0L } ?: release.sizeBytes
            var downloaded = 0L
            withContext(Dispatchers.Main) { onProgress(if (totalBytes > 0L) 0f else null) }

            activeConn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var lastReportedPct = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                withContext(Dispatchers.Main) { onProgress(downloaded.toFloat() / totalBytes.toFloat()) }
                            }
                        }
                    }
                    output.fd.sync()
                }
            }
            if (downloaded <= 0L || (totalBytes > 0L && downloaded != totalBytes)) {
                partFile.delete()
                error("Incomplete download ($downloaded / $totalBytes)")
            }
            finalFile.delete()
            check(partFile.renameTo(finalFile)) { "Failed to finalize update file" }
            finalFile
        } finally {
            conn?.disconnect()
        }
    }
}

internal fun launchApkInstall(context: Context, apkFile: File): Boolean {
    if (!context.packageManager.canRequestPackageInstalls()) {
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(settingsIntent) }
        return false
    }
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile,
    )
    val installIntent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return runCatching { context.startActivity(installIntent) }.isSuccess
}
