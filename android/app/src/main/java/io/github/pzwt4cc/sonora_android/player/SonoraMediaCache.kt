package io.github.pzwt4cc.sonora_android.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uniffi.sonora_ffi.RemoteTrack
import java.io.File
import java.util.TreeSet
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@OptIn(UnstableApi::class)
private class DynamicLruCacheEvictor(initialMaxBytes: Long) : CacheEvictor {
    private val maxBytes = AtomicLong(initialMaxBytes.coerceAtLeast(1L))
    private val evictorLock = Any()
    private val leastRecentlyUsed = TreeSet<CacheSpan> { a, b ->
        val delta = a.lastTouchTimestamp - b.lastTouchTimestamp
        if (delta == 0L) {
            a.compareTo(b)
        } else if (delta < 0L) {
            -1
        } else {
            1
        }
    }
    private var currentSize = 0L

    fun setMaxBytes(limitBytes: Long, cache: Cache?) {
        maxBytes.set(limitBytes.coerceAtLeast(1L))
        if (cache != null) {
            runCatching { evictCache(cache, 0L) }
        }
    }

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != -1L) {
            runCatching { evictCache(cache, length) }
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        runCatching {
            synchronized(evictorLock) {
                if (leastRecentlyUsed.add(span)) {
                    currentSize += span.length
                }
            }
            evictCache(cache, 0L)
        }
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        runCatching {
            synchronized(evictorLock) {
                if (leastRecentlyUsed.remove(span)) {
                    currentSize = (currentSize - span.length).coerceAtLeast(0L)
                }
            }
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        runCatching {
            synchronized(evictorLock) {
                if (leastRecentlyUsed.remove(oldSpan)) {
                    currentSize = (currentSize - oldSpan.length).coerceAtLeast(0L)
                }
                if (leastRecentlyUsed.add(newSpan)) {
                    currentSize += newSpan.length
                }
            }
            evictCache(cache, 0L)
        }
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val skipped = HashSet<CacheSpan>()
        while (true) {
            val oldest = synchronized(evictorLock) {
                val limit = maxBytes.get()
                if (currentSize + requiredSpace <= limit) {
                    null
                } else {
                    leastRecentlyUsed.firstOrNull { it !in skipped }
                }
            } ?: break
            // Release evictorLock before SimpleCache calls to keep SimpleCache -> evictorLock ordering.
            runCatching { cache.removeSpan(oldest) }
            synchronized(evictorLock) {
                if (oldest in leastRecentlyUsed) {
                    skipped.add(oldest)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal object SonoraMediaCache {
    private const val CACHE_DIR_NAME = "media_cache"
    private const val GIGABYTE = 1024L * 1024L * 1024L

    private val lock = Any()
    private val keepTracks = AtomicBoolean(true)
    private val _cacheVersion = MutableStateFlow(0)
    val cacheVersion: StateFlow<Int> = _cacheVersion.asStateFlow()
    @Volatile
    private var cacheInstance: SimpleCache? = null
    @Volatile
    private var evictorInstance: DynamicLruCacheEvictor? = null

    fun configure(keep: Boolean, cacheGb: Int) {
        keepTracks.set(keep)
        val limitBytes = cacheGb.coerceIn(1, 64).toLong() * GIGABYTE
        evictorInstance?.setMaxBytes(limitBytes, cacheInstance)
    }

    fun getOrCreateCache(context: Context, initialCacheGb: Int = 2): SimpleCache {
        cacheInstance?.let { return it }
        synchronized(lock) {
            cacheInstance?.let { return it }
            val appCtx = context.applicationContext
            val dir = File(appCtx.cacheDir, CACHE_DIR_NAME)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val limitBytes = initialCacheGb.coerceIn(1, 64).toLong() * GIGABYTE
            val evictor = DynamicLruCacheEvictor(limitBytes)
            val cache = SimpleCache(dir, evictor, StandaloneDatabaseProvider(appCtx))
            evictorInstance = evictor
            cacheInstance = cache
            return cache
        }
    }

    fun wrapHttpFactory(
        context: Context,
        upstreamHttpFactory: DataSource.Factory,
        initialKeepTracks: Boolean,
        initialCacheGb: Int,
    ): DataSource.Factory {
        keepTracks.set(initialKeepTracks)
        val cache = runCatching { getOrCreateCache(context, initialCacheGb) }.getOrNull()
            ?: return upstreamHttpFactory
        val cacheFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamHttpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DataSource.Factory {
            if (keepTracks.get()) {
                cacheFactory.createDataSource()
            } else {
                upstreamHttpFactory.createDataSource()
            }
        }
    }

    fun usedBytes(context: Context, initialCacheGb: Int = 2): Long {
        val cache = cacheInstance
        if (cache != null) {
            return cache.cacheSpace.coerceAtLeast(0L)
        }
        val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) return 0L
        return runCatching { getOrCreateCache(context, initialCacheGb).cacheSpace.coerceAtLeast(0L) }
            .getOrElse { dirSize(dir) }
    }

    data class CachedTrackEntry(
        val key: String,
        val trackKey: String,
        val provider: String,
        val trackId: String,
        val sizeBytes: Long,
    )

    fun listCachedTracks(context: Context, initialCacheGb: Int = 2): List<CachedTrackEntry> {
        val cache = runCatching { getOrCreateCache(context, initialCacheGb) }.getOrNull() ?: return emptyList()
        val out = ArrayList<CachedTrackEntry>()
        for (key in cache.keys) {
            val bytes = runCatching { cache.getCachedSpans(key).sumOf { it.length } }.getOrDefault(0L)
            if (bytes <= 0L) continue
            val first = key.indexOf(':')
            val second = if (first > 0) key.indexOf(':', first + 1) else -1
            if (first > 0 && second > first + 1) {
                val provider = key.substring(0, first)
                val trackId = key.substring(first + 1, second)
                out += CachedTrackEntry(
                    key = key,
                    trackKey = "$provider:$trackId",
                    provider = provider,
                    trackId = trackId,
                    sizeBytes = bytes,
                )
            }
        }
        return out.sortedByDescending { it.sizeBytes }
    }

    fun removeCachedTrack(context: Context, key: String, initialCacheGb: Int = 2) {
        val cache = runCatching { getOrCreateCache(context, initialCacheGb) }.getOrNull() ?: return
        runCatching { cache.removeResource(key) }
        _cacheVersion.update { it + 1 }
    }

    fun clear(context: Context, initialCacheGb: Int = 2) {
        val cache = runCatching { getOrCreateCache(context, initialCacheGb) }.getOrNull() ?: return
        val keys = cache.keys.toList()
        for (key in keys) {
            runCatching { cache.removeResource(key) }
        }
        _cacheVersion.update { it + 1 }
    }

    fun findCachedPlaybackKey(
        context: Context,
        track: RemoteTrack,
        streamQuality: String,
        transcodeFormat: String,
        transcodeBitrate: Int,
        initialCacheGb: Int = 2,
    ): String? {
        val cache = runCatching { getOrCreateCache(context, initialCacheGb) }.getOrNull() ?: return null
        val preferred = cacheKeyFor(track, streamQuality, transcodeFormat, transcodeBitrate)
        if (isKeyFullyCached(cache, preferred)) {
            return preferred
        }
        val prefix = "${track.provider}:${track.id}:"
        return cache.keys.firstOrNull { key ->
            key.startsWith(prefix) && isKeyFullyCached(cache, key)
        }
    }

    fun cachedTrackKeys(context: Context, initialCacheGb: Int = 2): Set<String> {
        val cache = runCatching { getOrCreateCache(context, initialCacheGb) }.getOrNull() ?: return emptySet()
        val result = HashSet<String>()
        for (key in cache.keys) {
            if (!isKeyFullyCached(cache, key)) continue
            val first = key.indexOf(':')
            if (first <= 0) continue
            val second = key.indexOf(':', first + 1)
            if (second > first + 1) {
                result += key.substring(0, second)
            }
        }
        return result
    }

    private fun isKeyFullyCached(cache: SimpleCache, key: String): Boolean {
        val len = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        return len > 0L && runCatching { cache.isCached(key, 0L, len) }.getOrDefault(false)
    }

    fun cacheKeyFor(
        track: RemoteTrack,
        streamQuality: String,
        transcodeFormat: String,
        transcodeBitrate: Int,
    ): String {
        val variant = when (track.provider) {
            "youtube", "tidal" -> streamQuality.ifBlank { "hi-res" }
            "subsonic", "jellyfin" -> "${transcodeFormat.ifBlank { "original" }}:$transcodeBitrate"
            else -> "default"
        }
        return "${track.provider}:${track.id}:$variant"
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
