package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.StreamInfo
import uniffi.sonora_ffi.deezerDecryptStripes
import uniffi.sonora_ffi.resolveTrackStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

internal data class DownloadedTrackEntry(
    val provider: String,
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val localPath: String,
    val mimeType: String?,
    val loudnessLufs: Float?,
    val loudnessPeak: Float?,
    val fileSize: Long,
    val explicit: Boolean = false,
) {
    fun toRemoteTrack(): RemoteTrack = RemoteTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs.coerceAtLeast(0L).toULong(),
        artworkUrl = artworkUrl,
        provider = provider,
        explicit = explicit,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("provider", provider)
        put("id", id)
        put("title", title)
        put("artist", artist)
        put("album", album)
        put("durationMs", durationMs)
        if (!artworkUrl.isNullOrBlank()) put("artworkUrl", artworkUrl)
        put("localPath", localPath)
        if (!mimeType.isNullOrBlank()) put("mimeType", mimeType)
        if (loudnessLufs != null && loudnessLufs.isFinite()) put("loudnessLufs", loudnessLufs.toDouble())
        if (loudnessPeak != null && loudnessPeak.isFinite()) put("loudnessPeak", loudnessPeak.toDouble())
        put("fileSize", fileSize)
        if (explicit) put("explicit", true)
    }

    companion object {
        fun fromJson(obj: JSONObject): DownloadedTrackEntry? {
            val provider = obj.optString("provider")
            val id = obj.optString("id")
            val localPath = obj.optString("localPath")
            if (provider.isBlank() || id.isBlank() || localPath.isBlank()) return null
            val file = File(localPath)
            if (!file.isFile) return null
            return DownloadedTrackEntry(
                provider = provider,
                id = id,
                title = obj.optString("title"),
                artist = obj.optString("artist"),
                album = obj.optString("album"),
                durationMs = obj.optLong("durationMs", 0L),
                artworkUrl = obj.optString("artworkUrl").takeIf { it.isNotBlank() },
                localPath = localPath,
                mimeType = obj.optString("mimeType").takeIf { it.isNotBlank() },
                loudnessLufs = if (obj.has("loudnessLufs")) obj.optDouble("loudnessLufs").toFloat() else null,
                loudnessPeak = if (obj.has("loudnessPeak")) obj.optDouble("loudnessPeak").toFloat() else null,
                fileSize = file.length(),
                explicit = obj.optBoolean("explicit", false),
            )
        }
    }
}

internal data class ActiveDownloadItem(
    val key: String,
    val track: RemoteTrack,
    val downloadedBytes: Long,
    val totalBytes: Long,
)

internal object OfflineDownloadsStore {
    private const val DIR_NAME = "downloads"
    private const val MANIFEST_NAME = "manifest.json"
    private const val DEEZER_BLOCK = 2048
    private const val DEEZER_KEY_HEADER = "X-Sonora-Deezer-Key"

    private val lock = Any()
    private val _entries = MutableStateFlow<Map<String, DownloadedTrackEntry>>(emptyMap())
    val entries: StateFlow<Map<String, DownloadedTrackEntry>> = _entries.asStateFlow()

    private val _downloadingKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadingKeys: StateFlow<Set<String>> = _downloadingKeys.asStateFlow()

    private val _activeDownloads = MutableStateFlow<Map<String, ActiveDownloadItem>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, ActiveDownloadItem>> = _activeDownloads.asStateFlow()

    private val activeConnections = ConcurrentHashMap<String, HttpURLConnection>()
    private val canceledKeys = ConcurrentHashMap.newKeySet<String>()
    private val batchEpoch = AtomicLong(0L)

    fun currentBatchEpoch(): Long = batchEpoch.get()

    fun cancelDownload(key: String) {
        canceledKeys.add(key)
        activeConnections.remove(key)?.let { conn ->
            runCatching { conn.disconnect() }
        }
        synchronized(lock) {
            _downloadingKeys.value = _downloadingKeys.value - key
            _activeDownloads.value = _activeDownloads.value - key
        }
    }

    fun cancelAllDownloads() {
        batchEpoch.incrementAndGet()
        val keys = synchronized(lock) {
            val all = (_activeDownloads.value.keys + _downloadingKeys.value).toList()
            _downloadingKeys.value = emptySet()
            _activeDownloads.value = emptyMap()
            all
        }
        for (key in keys) {
            canceledKeys.add(key)
            activeConnections.remove(key)?.let { conn ->
                runCatching { conn.disconnect() }
            }
        }
    }

    @Volatile
    private var loaded = false

    fun trackKey(provider: String, id: String): String = "$provider:$id"

    fun ensureLoaded(context: Context): Map<String, DownloadedTrackEntry> {
        if (loaded) return _entries.value
        synchronized(lock) {
            if (loaded) return _entries.value
            val dir = downloadsDir(context)
            val manifest = File(dir, MANIFEST_NAME)
            val map = LinkedHashMap<String, DownloadedTrackEntry>()
            if (manifest.isFile) {
                runCatching {
                    val arr = JSONArray(manifest.readText())
                    for (i in 0 until arr.length()) {
                        val entry = DownloadedTrackEntry.fromJson(arr.getJSONObject(i)) ?: continue
                        map[trackKey(entry.provider, entry.id)] = entry
                    }
                }.onFailure { err ->
                    AppLogger.log("Downloads", "Corrupt manifest backed up: ${err.message}")
                    runCatching { manifest.copyTo(File(dir, "$MANIFEST_NAME.corrupt"), overwrite = true) }
                }
            }
            _entries.value = map
            loaded = true
            return map
        }
    }

    fun findLocal(context: Context, provider: String, id: String): DownloadedTrackEntry? {
        val map = ensureLoaded(context)
        val entry = map[trackKey(provider, id)] ?: return null
        return if (File(entry.localPath).isFile) entry else null
    }

    fun totalBytes(context: Context): Long {
        val map = ensureLoaded(context)
        return map.values.sumOf { entry ->
            val file = File(entry.localPath)
            if (file.isFile) file.length() else 0L
        }
    }

    fun downloadTrack(
        context: Context,
        track: RemoteTrack,
        streamQuality: String,
        transcodeFormat: String,
        transcodeBitrate: Int,
    ): Result<DownloadedTrackEntry> {
        val key = trackKey(track.provider, track.id)
        findLocal(context, track.provider, track.id)?.let { return Result.success(it) }
        val epochAtStart = batchEpoch.get()
        val acquired = synchronized(lock) {
            if (key in _downloadingKeys.value) {
                false
            } else {
                canceledKeys.remove(key)
                _downloadingKeys.value = _downloadingKeys.value + key
                _activeDownloads.value = _activeDownloads.value + (
                    key to ActiveDownloadItem(key = key, track = track, downloadedBytes = 0L, totalBytes = -1L)
                )
                true
            }
        }
        if (!acquired) {
            return Result.failure(CancellationException("Already downloading"))
        }
        fun isCanceled(): Boolean = key in canceledKeys || batchEpoch.get() != epochAtStart
        return try {
            val stream: StreamInfo = resolveTrackStream(
                track.id,
                track.provider,
                streamQuality,
                transcodeFormat,
                transcodeBitrate.coerceAtLeast(0).toUInt(),
            )
            val dir = downloadsDir(context)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val ext = inferExtension(stream.mimeType, stream.url)
            val safeId = sanitizeName("${track.provider}_${track.id}")
            val tempFile = File(dir, "$safeId.part")
            val targetFile = File(dir, "$safeId.$ext")
            var resolvedMime = stream.mimeType

            val deezerKey = stream.headers.entries
                .firstOrNull { it.key.equals(DEEZER_KEY_HEADER, ignoreCase = true) }
                ?.value
                ?.trim()
                ?.takeIf { it.length == 32 }

            val conn = (URL(stream.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                for ((k, v) in stream.headers) {
                    if (!k.equals(DEEZER_KEY_HEADER, ignoreCase = true)) {
                        setRequestProperty(k, v)
                    }
                }
            }
            activeConnections[key] = conn
            try {
                if (isCanceled()) throw CancellationException("Canceled")
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("HTTP $code")
                }
                if (resolvedMime.isNullOrBlank()) {
                    resolvedMime = conn.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
                var writtenBytes = 0L
                var lastReportedBytes = 0L
                fun updateProgress(force: Boolean = false) {
                    if (!force && writtenBytes - lastReportedBytes < 96 * 1024L) return
                    lastReportedBytes = writtenBytes
                    synchronized(lock) {
                        if (key in _activeDownloads.value) {
                            _activeDownloads.value = _activeDownloads.value + (
                                key to ActiveDownloadItem(
                                    key = key,
                                    track = track,
                                    downloadedBytes = writtenBytes,
                                    totalBytes = totalBytes,
                                )
                            )
                        }
                    }
                }
                updateProgress(force = true)
                conn.inputStream.use { input ->
                    tempFile.outputStream().use { output ->
                        if (deezerKey == null) {
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                if (isCanceled()) throw CancellationException("Canceled")
                                val read = input.read(buf)
                                if (read < 0) break
                                if (read > 0) {
                                    output.write(buf, 0, read)
                                    writtenBytes += read
                                    updateProgress()
                                }
                            }
                        } else {
                            val buf = ByteArray(DEEZER_BLOCK * 32)
                            var bufLen = 0
                            var blockIndex = 0L
                            while (true) {
                                if (isCanceled()) throw CancellationException("Canceled")
                                val read = input.read(buf, bufLen, buf.size - bufLen)
                                if (read < 0) {
                                    if (bufLen > 0) {
                                        val tail = deezerDecryptStripes(
                                            deezerKey,
                                            blockIndex.toULong(),
                                            buf.copyOf(bufLen),
                                        )
                                        output.write(tail)
                                        writtenBytes += tail.size
                                    }
                                    break
                                }
                                bufLen += read
                                val complete = (bufLen / DEEZER_BLOCK) * DEEZER_BLOCK
                                if (complete > 0) {
                                    val decrypted = deezerDecryptStripes(
                                        deezerKey,
                                        blockIndex.toULong(),
                                        buf.copyOfRange(0, complete),
                                    )
                                    output.write(decrypted)
                                    writtenBytes += decrypted.size
                                    updateProgress()
                                    blockIndex += (complete / DEEZER_BLOCK).toLong()
                                    val leftover = bufLen - complete
                                    if (leftover > 0) {
                                        System.arraycopy(buf, complete, buf, 0, leftover)
                                    }
                                    bufLen = leftover
                                }
                            }
                        }
                    }
                }
                if (isCanceled()) throw CancellationException("Canceled")
            } catch (err: Throwable) {
                runCatching { tempFile.delete() }
                if (isCanceled()) throw CancellationException("Canceled")
                throw err
            } finally {
                activeConnections.remove(key)
                conn.disconnect()
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val entry = DownloadedTrackEntry(
                provider = track.provider,
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs.toLong(),
                artworkUrl = track.artworkUrl,
                localPath = targetFile.absolutePath,
                mimeType = resolvedMime,
                loudnessLufs = stream.loudnessLufs,
                loudnessPeak = stream.loudnessPeak,
                fileSize = targetFile.length(),
                explicit = track.explicit,
            )
            synchronized(lock) {
                val next = LinkedHashMap(ensureLoaded(context))
                next[key] = entry
                persistLocked(context, next)
            }
            Result.success(entry)
        } catch (err: Throwable) {
            Result.failure(err)
        } finally {
            canceledKeys.remove(key)
            synchronized(lock) {
                _downloadingKeys.value = _downloadingKeys.value - key
                _activeDownloads.value = _activeDownloads.value - key
            }
        }
    }

    fun removeDownload(context: Context, provider: String, id: String) {
        val key = trackKey(provider, id)
        synchronized(lock) {
            val current = ensureLoaded(context)
            val existing = current[key]
            if (existing != null) {
                runCatching { File(existing.localPath).delete() }
            }
            val next = LinkedHashMap(current)
            next.remove(key)
            persistLocked(context, next)
        }
    }

    fun removeAll(context: Context) {
        synchronized(lock) {
            val dir = downloadsDir(context)
            dir.listFiles()?.forEach { file ->
                runCatching { file.delete() }
            }
            persistLocked(context, LinkedHashMap())
        }
    }

    private fun persistLocked(context: Context, map: Map<String, DownloadedTrackEntry>) {
        val dir = downloadsDir(context)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val arr = JSONArray()
        map.values.forEach { arr.put(it.toJson()) }
        val target = File(dir, MANIFEST_NAME)
        val tmp = File(dir, "$MANIFEST_NAME.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        _entries.value = map
        loaded = true
    }

    private fun downloadsDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME)

    private val safeNameRegex = Regex("[^A-Za-z0-9._-]")
    private val supportedExts = setOf("flac", "mp3", "ogg", "opus", "webm", "aac", "m4a", "wav")

    private fun sanitizeName(raw: String): String =
        raw.replace(safeNameRegex, "_")

    private fun inferExtension(mimeType: String?, url: String): String {
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase()
        return when (cleanMime) {
            "audio/flac" -> "flac"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/ogg", "audio/opus" -> "ogg"
            "audio/webm" -> "webm"
            "audio/aac" -> "aac"
            "audio/mp4", "audio/m4a" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            else -> {
                val path = url.substringBefore('?').substringAfterLast('/')
                val ext = path.substringAfterLast('.', "").lowercase()
                if (ext in supportedExts) ext else "m4a"
            }
        }
    }
}
