package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uniffi.sonora_ffi.LyricsData
import uniffi.sonora_ffi.LyricsQueryRequest
import uniffi.sonora_ffi.fetchLyrics
import java.util.concurrent.ConcurrentHashMap

internal data class LyricsLookupKey(
    val title: String,
    val artist: String,
    val album: String,
    val durationSecs: ULong,
    val trackId: String,
    val trackProvider: String,
    val localContentUri: String,
    val lookupLocal: Boolean,
    val wordSyncedFirst: Boolean,
    val providerPriority: List<String>,
    val enabledProviders: List<String>,
)

internal data class LyricsCacheEntry(
    val data: LyricsData?,
    val cachedAtMs: Long = System.currentTimeMillis(),
)

internal object LyricsLookupCache {
    private const val MAX_ENTRIES = 64
    private const val NEGATIVE_TTL_MS = 10 * 60 * 1000L
    private val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val lock = Any()
    private val cache = object : LinkedHashMap<LyricsLookupKey, LyricsCacheEntry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LyricsLookupKey, LyricsCacheEntry>?): Boolean =
            size > MAX_ENTRIES
    }
    private val inFlight = ConcurrentHashMap<LyricsLookupKey, CompletableDeferred<LyricsData?>>()

    fun buildKey(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        trackId: String?,
        trackProvider: String?,
        localContentUri: Uri?,
        lookupLocal: Boolean,
        wordSyncedFirst: Boolean,
        providerPriority: List<String>,
        enabledProviders: Set<String>,
    ): LyricsLookupKey {
        val resolvedProvider = trackProvider?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (localContentUri != null) "offline" else ""
        return LyricsLookupKey(
            title = title.trim(),
            artist = artist.trim(),
            album = album?.trim().orEmpty(),
            durationSecs = (durationMs / 1_000L).coerceAtLeast(0L).toULong(),
            trackId = trackId?.trim().orEmpty(),
            trackProvider = resolvedProvider,
            localContentUri = localContentUri?.toString().orEmpty(),
            lookupLocal = lookupLocal,
            wordSyncedFirst = wordSyncedFirst,
            providerPriority = providerPriority.toList(),
            enabledProviders = enabledProviders.sorted(),
        )
    }

    fun peek(key: LyricsLookupKey): LyricsCacheEntry? = synchronized(lock) {
        val entry = cache[key] ?: return null
        if (entry.data == null && System.currentTimeMillis() - entry.cachedAtMs > NEGATIVE_TTL_MS) {
            cache.remove(key)
            return null
        }
        entry
    }

    fun clear() {
        synchronized(lock) { cache.clear() }
    }

    suspend fun fetch(
        context: Context,
        dataDir: String,
        key: LyricsLookupKey,
    ): LyricsData? {
        if (key.title.isEmpty() || key.enabledProviders.isEmpty()) return null
        val isLocal = key.trackProvider == "offline" || key.localContentUri.isNotEmpty()
        if (isLocal && !key.lookupLocal && "Local" !in key.enabledProviders) return null

        peek(key)?.let { return it.data }

        val created = CompletableDeferred<LyricsData?>()
        val deferred = inFlight.putIfAbsent(key, created) ?: created.also { target ->
            val appCtx = context.applicationContext
            fetchScope.launch {
                try {
                    var localFd: Int? = null
                    if (key.localContentUri.isNotEmpty() && "Local" in key.enabledProviders) {
                        runCatching {
                            val pfd = appCtx.contentResolver.openFileDescriptor(Uri.parse(key.localContentUri), "r")
                            if (pfd != null) {
                                localFd = try {
                                    pfd.detachFd()
                                } catch (_: Throwable) {
                                    runCatching { pfd.close() }
                                    null
                                }
                            }
                        }
                    }
                    val usable = if (isLocal && !key.lookupLocal && localFd == null) {
                        null
                    } else {
                        val request = LyricsQueryRequest(
                            title = key.title,
                            artist = key.artist,
                            album = key.album.ifBlank { null },
                            durationSecs = key.durationSecs,
                            trackId = key.trackId.ifBlank { null },
                            trackProvider = key.trackProvider.ifBlank { null },
                            localFd = localFd,
                            lookupLocal = key.lookupLocal,
                            wordSyncedFirst = key.wordSyncedFirst,
                            providerPriority = key.providerPriority,
                            enabledProviders = key.enabledProviders,
                        )
                        runCatching {
                            fetchLyrics(dataDir = dataDir, request = request)
                        }.getOrNull()?.takeIf { it.lines.isNotEmpty() || it.isInstrumental }
                    }
                    synchronized(lock) {
                        cache[key] = LyricsCacheEntry(usable)
                    }
                    target.complete(usable)
                } catch (_: Throwable) {
                    target.complete(null)
                } finally {
                    inFlight.remove(key, target)
                }
            }
        }
        return deferred.await()
    }
}
