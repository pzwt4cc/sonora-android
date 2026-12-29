package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
)

internal object LyricsLookupCache {
    private const val MAX_ENTRIES = 64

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

    fun peek(key: LyricsLookupKey): LyricsCacheEntry? = synchronized(lock) { cache[key] }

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
        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null) {
            return try {
                existing.await()
            } catch (_: CancellationException) {
                peek(key)?.data
            }
        }

        return try {
            val result = withContext(Dispatchers.IO) {
                var localFd: Int? = null
                if (key.localContentUri.isNotEmpty() && "Local" in key.enabledProviders) {
                    runCatching {
                        val pfd = context.contentResolver.openFileDescriptor(Uri.parse(key.localContentUri), "r")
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
                if (isLocal && !key.lookupLocal && localFd == null) {
                    return@withContext null
                }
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
                }.getOrNull()
            }
            val usable = result?.takeIf { it.lines.isNotEmpty() || it.isInstrumental }
            if (usable != null) {
                synchronized(lock) {
                    cache[key] = LyricsCacheEntry(usable)
                }
            }
            created.complete(usable)
            usable
        } catch (e: CancellationException) {
            created.cancel(e)
            throw e
        } catch (t: Throwable) {
            created.complete(null)
            throw t
        } finally {
            inFlight.remove(key, created)
        }
    }
}
