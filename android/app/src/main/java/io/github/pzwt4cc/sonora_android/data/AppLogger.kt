package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object AppLogger {
    private const val MAX_ENTRIES = 300
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val lock = Any()

    fun log(tag: String, message: String) {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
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
            proc.waitFor()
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
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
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
