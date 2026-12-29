package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

internal object AppLogger {
    private const val MAX_ENTRIES = 300
    private const val MAX_LOG_FILES = 5
    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US)
    private val STAMP_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val lock = Any()

    fun log(tag: String, message: String) {
        val ts = LocalTime.now().format(TIME_FMT)
        synchronized(lock) {
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast("$ts [$tag] $message")
        }
    }

    fun collectBugReport(context: Context, appVersion: String): String {
        val sb = StringBuilder()
        sb.appendLine("Sonora Android $appVersion")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
        sb.appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        sb.appendLine("---")
        val recent = synchronized(lock) { entries.toList() }
        if (recent.isNotEmpty()) {
            sb.appendLine("[App Events]")
            recent.forEach { sb.appendLine(it) }
            sb.appendLine("---")
        }
        sb.appendLine("[Logcat]")
        val logcat = runCatching {
            val pid = Process.myPid().toString()
            val proc = ProcessBuilder("logcat", "-d", "-t", "350", "--pid=$pid", "-v", "time")
                .redirectErrorStream(true)
                .start()
            val text = proc.inputStream.bufferedReader().use { it.readText() }
            if (!proc.waitFor(5, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
            }
            text.trim()
        }.getOrDefault("")
        if (logcat.isNotBlank()) {
            sb.appendLine(logcat)
        } else {
            sb.appendLine("(no logcat lines available)")
        }
        return sb.toString()
    }

    fun shareBugReport(context: Context, appVersion: String): Boolean {
        return runCatching {
            val report = collectBugReport(context, appVersion)
            val dir = File(context.cacheDir, "logs").apply { mkdirs() }
            dir.listFiles { f -> f.isFile && f.name.startsWith("sonora-log-") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(MAX_LOG_FILES - 1)
                ?.forEach { runCatching { it.delete() } }
            val stamp = LocalDateTime.now().format(STAMP_FMT)
            val file = File(dir, "sonora-log-$stamp.txt")
            file.writeText(report)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Sonora Android log ($appVersion)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }
}
