package io.github.pzwt4cc.sonora_android

import io.github.pzwt4cc.sonora_android.ui.NowPlayingTab
import io.github.pzwt4cc.sonora_android.ui.RADIO_PROVIDERS
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import io.github.pzwt4cc.sonora_android.data.AppLogger
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.data.PlayHistoryStore
import io.github.pzwt4cc.sonora_android.data.RadioStationItem
import io.github.pzwt4cc.sonora_android.data.isAllowedHttpUrl
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import io.github.pzwt4cc.sonora_android.player.SonoraMediaCache
import io.github.pzwt4cc.sonora_android.ui.formatSonoraError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.eqReadFdLoudness
import uniffi.sonora_ffi.eqSetTrackLoudness
import uniffi.sonora_ffi.fetchUpNextTracks
import uniffi.sonora_ffi.resolveTrackStream
import java.io.File

internal fun SonoraAppState.recordPlayHistory(
    id: String,
    uri: String,
    title: String,
    artist: String,
    album: String,
    artworkUri: String,
    durationMs: Long,
    provider: String,
) {
    if (id.isBlank() && uri.isBlank()) return
    if (!playHistoryLoaded) {
        historyPersistJob?.cancel()
        historyPersistJob = scope.launch(Dispatchers.IO) {
            val recorded = PlayHistoryStore.record(
                context = context,
                id = id,
                uri = uri,
                title = title,
                artist = artist,
                album = album,
                artworkUri = artworkUri,
                durationMs = durationMs,
                provider = provider,
            )
            withContext(Dispatchers.Main) {
                playHistory = recorded
                playHistoryLoaded = true
            }
        }
        return
    }
    val updated = PlayHistoryStore.recordInMemory(
        current = playHistory,
        id = id,
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        artworkUri = artworkUri,
        durationMs = durationMs,
        provider = provider,
    )
    playHistory = updated
    historyPersistJob?.cancel()
    historyPersistJob = scope.launch(Dispatchers.IO) {
        PlayHistoryStore.persist(context, updated)
    }
}

@OptIn(UnstableApi::class)
internal suspend fun SonoraAppState.buildRemoteMediaItem(
    track: RemoteTrack,
): Triple<MediaItem, Float?, Float?> {
    val localEntry = withContext(Dispatchers.IO) {
        OfflineDownloadsStore.findLocal(context, track.provider, track.id)
    }
    val resolvedUri: Uri
    val resolvedMime: String?
    val customCacheKey: String?
    val lufs: Float?
    val peak: Float?
    if (localEntry != null) {
        resolvedUri = Uri.fromFile(File(localEntry.localPath))
        resolvedMime = localEntry.mimeType
        customCacheKey = null
        lufs = localEntry.loudnessLufs
        peak = localEntry.loudnessPeak
    } else {
        val cachedKey = if (settings.keepTracks) {
            withContext(Dispatchers.IO) {
                SonoraMediaCache.findCachedPlaybackKey(
                    context,
                    track,
                    settings.streamQuality,
                    settings.subsonicFormat,
                    settings.subsonicBitrate,
                    settings.cacheGb,
                )
            }
        } else {
            null
        }
        if (!canUseNetwork) {
            if (cachedKey == null) {
                throw IllegalStateException(s2.offlineModeDetail)
            }
            resolvedUri = Uri.parse("https://sonora.cache/${track.provider}/${track.id}")
            resolvedMime = null
            customCacheKey = cachedKey
            lufs = null
            peak = null
        } else {
            val streamResult = runCatching {
                withContext(Dispatchers.IO) {
                    resolveTrackStream(
                        track.id,
                        track.provider,
                        settings.streamQuality,
                        settings.subsonicFormat,
                        settings.subsonicBitrate.coerceAtLeast(0).toUInt(),
                    )
                }
            }
            val streamInfo = streamResult.getOrNull()
            if (streamInfo != null) {
                PlaybackService.registerStreamHeaders(streamInfo.url, streamInfo.headers)
                resolvedUri = Uri.parse(streamInfo.url)
                resolvedMime = streamInfo.mimeType
                val isHls = streamInfo.mimeType?.equals("application/vnd.apple.mpegurl", ignoreCase = true) == true ||
                    streamInfo.url.contains(".m3u8", ignoreCase = true)
                customCacheKey = if (isHls) {
                    null
                } else {
                    SonoraMediaCache.cacheKeyFor(
                        track,
                        settings.streamQuality,
                        settings.subsonicFormat,
                        settings.subsonicBitrate,
                    )
                }
                lufs = streamInfo.loudnessLufs
                peak = streamInfo.loudnessPeak
            } else if (cachedKey != null) {
                resolvedUri = Uri.parse("https://sonora.cache/${track.provider}/${track.id}")
                resolvedMime = null
                customCacheKey = cachedKey
                lufs = null
                peak = null
            } else {
                throw streamResult.exceptionOrNull() ?: IllegalStateException("Stream resolution failed")
            }
        }
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(track.title)
        .setArtist(track.artist.ifBlank { null })
        .setAlbumTitle(track.album.ifBlank { null })
        .setDurationMs(track.durationMs.toLong().takeIf { it > 0L })
        .apply {
            track.artworkUrl
                ?.takeIf { it.isNotBlank() }
                ?.let { setArtworkUri(Uri.parse(it)) }
            if (track.explicit) {
                setExtras(Bundle().apply { putBoolean(EXTRA_TRACK_EXPLICIT, true) })
            }
        }
        .build()
    val item = MediaItem.Builder()
        .setMediaId(track.id)
        .setUri(resolvedUri)
        .apply {
            resolvedMime
                ?.takeIf { it.isNotBlank() }
                ?.let { setMimeType(it) }
            if (!customCacheKey.isNullOrBlank()) {
                setCustomCacheKey(customCacheKey)
            }
        }
        .setMediaMetadata(metadata)
        .build()
    return Triple(item, lufs, peak)
}

internal fun SonoraAppState.syncLocalTrackLoudness(uri: Uri?) {
    val targetUri = uri ?: return
    val raw = targetUri.toString()
    if (!raw.startsWith("content://") && !raw.startsWith("file://")) return
    loudnessJob?.cancel()
    loudnessJob = scope.launch {
        val info = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = context.contentResolver.openFileDescriptor(targetUri, "r")
                    ?: return@runCatching null
                val fd = try {
                    pfd.detachFd()
                } catch (err: Throwable) {
                    runCatching { pfd.close() }
                    throw err
                }
                eqReadFdLoudness(fd)
            }.getOrNull()
        }
        withContext(Dispatchers.IO) {
            runCatching { eqSetTrackLoudness(dataDir, info?.lufs, info?.peak) }
        }
    }
}

internal fun SonoraAppState.playQueue(
    queue: List<LocalTrack>,
    startIndex: Int,
    toggleIfCurrent: Boolean = false,
) {
    val mediaController = controller ?: return
    if (queue.isEmpty() || startIndex !in queue.indices) return
    if (toggleIfCurrent &&
        activeRemoteQueue.isEmpty() &&
        mediaController.mediaItemCount > 0 &&
        nowPlaying?.mediaId == queue[startIndex].id.toString()
    ) {
        if (mediaController.isPlaying) {
            mediaController.pause()
        } else {
            if (mediaController.playbackState == Player.STATE_ENDED) {
                mediaController.seekTo(0L)
            }
            mediaController.play()
        }
        return
    }
    remotePlayJob?.cancel()
    localQueueFillJob?.cancel()
    resolvingRemoteTrackId = null
    activeRemoteQueue = emptyList()
    remoteBaseQueue = emptyList()
    activeRemoteIndex = -1
    upNextSeedId = null
    upNextTracks = emptyList()
    if (queue.size <= 16) {
        val items = queue.map { it.toMediaItem() }
        mediaController.setMediaItems(items, startIndex, 0L)
        mediaController.prepare()
        mediaController.play()
        localQueueVersionState.intValue++
    } else {
        mediaController.setMediaItem(queue[startIndex].toMediaItem())
        mediaController.prepare()
        mediaController.play()
        localQueueVersionState.intValue++
        localQueueFillJob = scope.launch {
            val before = if (startIndex > 0) {
                withContext(Dispatchers.Default) {
                    queue.subList(0, startIndex).map { it.toMediaItem() }
                }
            } else {
                emptyList()
            }
            val after = if (startIndex + 1 < queue.size) {
                withContext(Dispatchers.Default) {
                    queue.subList(startIndex + 1, queue.size).map { it.toMediaItem() }
                }
            } else {
                emptyList()
            }
            after.chunked(120).forEach { chunk ->
                mediaController.addMediaItems(chunk)
                yield()
            }
            var insertOffset = 0
            before.chunked(120).forEach { chunk ->
                mediaController.addMediaItems(insertOffset, chunk)
                insertOffset += chunk.size
                yield()
            }
            localQueueVersionState.intValue++
        }
    }
}

internal fun SonoraAppState.playQueueShuffled(queue: List<LocalTrack>) {
    val mediaController = controller ?: return
    if (queue.isEmpty()) return
    mediaController.shuffleModeEnabled = true
    playQueue(queue, queue.indices.random())
}

internal fun SonoraAppState.playRemoteTrack(
    queue: List<RemoteTrack>,
    startIndex: Int,
    preserveBase: Boolean = false,
    toggleIfCurrent: Boolean = false,
    baseQueueOverride: List<RemoteTrack>? = null,
    enableShuffle: Boolean? = null,
) {
    val mediaController = controller ?: return
    if (queue.isEmpty() || startIndex !in queue.indices) return
    val track = queue[startIndex]
    if (toggleIfCurrent) {
        if (resolvingRemoteTrackId == track.id && remotePlayJob?.isActive == true) {
            return
        }
        val currentRemote = activeRemoteQueue.getOrNull(activeRemoteIndex)
        if (currentRemote != null &&
            currentRemote.id == track.id &&
            currentRemote.provider == track.provider &&
            nowPlaying?.mediaId == track.id &&
            mediaController.mediaItemCount > 0
        ) {
            if (mediaController.isPlaying) {
                mediaController.pause()
            } else {
                if (mediaController.playbackState == Player.STATE_ENDED) {
                    mediaController.seekTo(0L)
                }
                mediaController.play()
            }
            return
        }
    }
    remotePlayJob?.cancel()
    localQueueFillJob?.cancel()
    val nextActiveQueue = if (!preserveBase && baseQueueOverride == null && remoteShuffleEnabled && queue.size > 2) {
        val head = queue.take(startIndex + 1)
        val tail = queue.drop(startIndex + 1).shuffled()
        head + tail
    } else {
        queue
    }
    resolvingRemoteTrackId = track.id
    lateinit var launched: Job
    launched = scope.launch {
        try {
            val (item, lufs, peak) = buildRemoteMediaItem(track)
            loudnessJob?.cancel()
            loudnessJob = scope.launch(Dispatchers.IO) {
                runCatching {
                    eqSetTrackLoudness(dataDir, lufs, peak)
                }
            }
            preloadedRemoteLoudness.clear()
            if (enableShuffle != null) {
                remoteShuffleEnabled = enableShuffle
                if (!enableShuffle) {
                    remoteSmartShuffleEnabled = false
                    remoteSmartPickIds = emptySet()
                }
            }
            if (baseQueueOverride != null) {
                remoteBaseQueue = baseQueueOverride
            } else if (!preserveBase) {
                remoteBaseQueue = queue
                remoteSmartPickIds = emptySet()
                smartShuffleLastSeedId = null
            }
            val resolvedIds = nextActiveQueue.mapTo(HashSet(nextActiveQueue.size)) { it.id }
            val addedWhileResolving = if (activeRemoteQueue.isNotEmpty()) {
                activeRemoteQueue.filter { it.id !in resolvedIds && it.id !in remoteSmartPickIds }
            } else {
                emptyList()
            }
            activeRemoteQueue = if (addedWhileResolving.isEmpty()) nextActiveQueue else nextActiveQueue + addedWhileResolving
            activeRemoteIndex = startIndex
            positionMsState.longValue = 0L
            durationMs = track.durationMs.toLong().coerceAtLeast(0L)
            mediaController.setMediaItem(item)
            mediaController.prepare()
            mediaController.play()
            val loader = coil.Coil.imageLoader(context)
            listOfNotNull(
                track.artworkUrl,
                nextActiveQueue.getOrNull(startIndex + 1)?.artworkUrl,
                nextActiveQueue.getOrNull(startIndex - 1)?.artworkUrl,
            ).distinct().filter { it.isNotBlank() }.forEach { url ->
                loader.enqueue(
                    coil.request.ImageRequest.Builder(context)
                        .data(url)
                        .size(1024)
                        .allowHardware(false)
                        .build(),
                )
            }
            val cacheKey = "remote:${track.provider}:${track.id}"
            playedRemoteCache = playedRemoteCache + (cacheKey to track)
            recordPlayHistory(
                id = track.id,
                uri = cacheKey,
                title = track.title,
                artist = track.artist,
                album = track.album,
                artworkUri = track.artworkUrl.orEmpty(),
                durationMs = track.durationMs.toLong(),
                provider = track.provider,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            Toast.makeText(
                context,
                formatSonoraError(err, strings),
                Toast.LENGTH_SHORT,
            ).show()
        } finally {
            if (remotePlayJob === launched) {
                resolvingRemoteTrackId = null
            }
        }
    }
    remotePlayJob = launched
}

internal fun SonoraAppState.playRemoteQueueShuffled(queue: List<RemoteTrack>) {
    if (queue.isEmpty()) return
    val startIndex = queue.indices.random()
    val picked = queue[startIndex]
    val remaining = queue.filterIndexed { idx, _ -> idx != startIndex }.shuffled()
    playRemoteTrack(
        queue = listOf(picked) + remaining,
        startIndex = 0,
        preserveBase = true,
        baseQueueOverride = queue,
        enableShuffle = true,
    )
}

internal fun SonoraAppState.canSkipNextTrack(): Boolean {
    localQueueVersionState.intValue
    if (activeRemoteQueue.isEmpty()) {
        val mc = controller ?: return false
        return mc.hasNextMediaItem() ||
            (repeatMode == Player.REPEAT_MODE_ALL && mc.mediaItemCount > 0) ||
            (shuffleEnabled && mc.mediaItemCount > 1)
    }
    val nextIdx = activeRemoteIndex + 1
    if (nextIdx in activeRemoteQueue.indices) return true
    if (repeatMode == Player.REPEAT_MODE_ALL && activeRemoteQueue.isNotEmpty()) return true
    val ids = activeRemoteQueueIds
    return upNextTracks.any { sim -> sim.id !in ids }
}

internal fun SonoraAppState.skipNextTrack() {
    val mc = controller ?: return
    if (activeRemoteQueue.isEmpty()) {
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.repeatMode == Player.REPEAT_MODE_ALL && mc.mediaItemCount > 0) {
            mc.seekToDefaultPosition(0)
        } else if (mc.shuffleModeEnabled && mc.mediaItemCount > 1) {
            val cur = mc.currentMediaItemIndex
            val candidates = (0 until mc.mediaItemCount).filter { it != cur }
            mc.seekToDefaultPosition(candidates.random())
            if (mc.playbackState == Player.STATE_ENDED) {
                mc.play()
            }
        }
        return
    }
    val nextIdx = activeRemoteIndex + 1
    if (nextIdx in activeRemoteQueue.indices) {
        playRemoteTrack(activeRemoteQueue, nextIdx, preserveBase = true)
    } else if (repeatMode == Player.REPEAT_MODE_ALL && activeRemoteQueue.isNotEmpty()) {
        playRemoteTrack(activeRemoteQueue, 0, preserveBase = true)
    } else {
        val similar = upNextTracks.firstOrNull { sim ->
            activeRemoteQueue.none { it.id == sim.id }
        }
        if (similar != null) {
            val extended = activeRemoteQueue + similar
            playRemoteTrack(
                queue = extended,
                startIndex = extended.lastIndex,
                preserveBase = true,
                baseQueueOverride = remoteBaseQueue + similar,
            )
        }
    }
}

internal fun SonoraAppState.skipPreviousTrack() {
    val mc = controller ?: return
    if (mc.currentPosition > 3_000L) {
        mc.seekTo(0L)
    } else if (activeRemoteQueue.isEmpty() && mc.hasPreviousMediaItem()) {
        mc.seekToPreviousMediaItem()
    } else if (activeRemoteQueue.isNotEmpty() && activeRemoteIndex - 1 in activeRemoteQueue.indices) {
        playRemoteTrack(activeRemoteQueue, activeRemoteIndex - 1, preserveBase = true)
    } else {
        mc.seekTo(0L)
    }
}

internal fun SonoraAppState.toggleShuffle() {
    val mc = controller ?: return
    if (activeRemoteQueue.isNotEmpty() && activeRemoteIndex in activeRemoteQueue.indices) {
        val current = activeRemoteQueue[activeRemoteIndex]
        val supportsSmart = current.provider in RADIO_PROVIDERS
        when {
            !remoteShuffleEnabled -> {
                remoteShuffleEnabled = true
                remoteSmartShuffleEnabled = false
                remoteSmartPickIds = emptySet()
                if (remoteBaseQueue.isEmpty()) {
                    remoteBaseQueue = activeRemoteQueue
                }
                val head = activeRemoteQueue.take(activeRemoteIndex + 1)
                val tail = activeRemoteQueue.drop(activeRemoteIndex + 1).shuffled()
                activeRemoteQueue = head + tail
            }
            supportsSmart && !remoteSmartShuffleEnabled -> {
                remoteSmartShuffleEnabled = true
                smartShuffleLastSeedId = null
                smartShuffleFetchNonce++
                showInfoToast(s5.smartShuffleLabel)
            }
            else -> {
                val smartPicks = remoteSmartPickIds
                remoteShuffleEnabled = false
                remoteSmartShuffleEnabled = false
                remoteSmartPickIds = emptySet()
                smartShuffleLastSeedId = null
                if (remoteBaseQueue.isNotEmpty()) {
                    val baseIds = remoteBaseQueue.mapTo(HashSet(remoteBaseQueue.size)) { it.id }
                    val manualExtras = activeRemoteQueue.filter { it.id !in baseIds && it.id !in smartPicks }
                    val restored = (remoteBaseQueue + manualExtras).filterNot { it.id in smartPicks && it.id != current.id }
                    val currentPosInBase = restored.indexOfFirst { it.id == current.id }
                    if (currentPosInBase >= 0) {
                        activeRemoteQueue = restored
                        activeRemoteIndex = currentPosInBase
                    } else {
                        val remaining = restored.filter { it.id != current.id }
                        activeRemoteQueue = listOf(current) + remaining
                        activeRemoteIndex = 0
                    }
                } else if (smartPicks.isNotEmpty()) {
                    val filtered = activeRemoteQueue.filterNot { it.id in smartPicks && it.id != current.id }
                    activeRemoteQueue = filtered
                    activeRemoteIndex = filtered.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
                }
            }
        }
    } else {
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }
}

internal fun SonoraAppState.cycleRepeat() {
    val mc = controller ?: return
    mc.repeatMode = when (mc.repeatMode) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }
}

internal fun SonoraAppState.dismissActiveTrack() {
    remotePlayJob?.cancel()
    remotePlayJob = null
    localQueueFillJob?.cancel()
    localQueueFillJob = null
    resolvingRemoteTrackId = null
    activeRemoteQueue = emptyList()
    remoteBaseQueue = emptyList()
    activeRemoteIndex = -1
    upNextSeedId = null
    upNextTracks = emptyList()
    upNextLoading = false
    showNowPlaying = false
    nowPlayingTab = NowPlayingTab.Artwork
    isPlaying = false
    nowPlaying = null
    positionMsState.longValue = 0L
    durationMs = 0L
    controller?.let { mc ->
        mc.stop()
        mc.clearMediaItems()
        localQueueVersionState.intValue++
    }
}

internal fun SonoraAppState.playNextLocal(track: LocalTrack) {
    val mc = controller ?: return
    if (activeRemoteQueue.isNotEmpty() || mc.mediaItemCount == 0) {
        playQueue(listOf(track), 0)
        return
    }
    val insertIdx = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
    mc.addMediaItem(insertIdx, track.toMediaItem())
    localQueueVersionState.intValue++
    showInfoToast(strings.addedPlayNextToast(track.title))
}

internal fun SonoraAppState.addToQueueLocal(track: LocalTrack) {
    val mc = controller ?: return
    if (activeRemoteQueue.isNotEmpty() || mc.mediaItemCount == 0) {
        playQueue(listOf(track), 0)
        return
    }
    mc.addMediaItem(track.toMediaItem())
    localQueueVersionState.intValue++
    showInfoToast(strings.addedToQueueToast(track.title))
}

internal fun SonoraAppState.playNextLocalBatch(tracks: List<LocalTrack>) {
    if (tracks.isEmpty()) return
    val mc = controller ?: return
    if (activeRemoteQueue.isNotEmpty() || mc.mediaItemCount == 0) {
        playQueue(tracks, 0)
        showInfoToast(s5.addedCountToQueue(tracks.size))
        return
    }
    val insertIdx = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
    mc.addMediaItems(insertIdx, tracks.map { it.toMediaItem() })
    localQueueVersionState.intValue++
    showInfoToast(s5.addedCountToQueue(tracks.size))
}

internal fun SonoraAppState.addToQueueLocalBatch(tracks: List<LocalTrack>) {
    if (tracks.isEmpty()) return
    val mc = controller ?: return
    if (activeRemoteQueue.isNotEmpty() || mc.mediaItemCount == 0) {
        playQueue(tracks, 0)
        showInfoToast(s5.addedCountToQueue(tracks.size))
        return
    }
    mc.addMediaItems(tracks.map { it.toMediaItem() })
    localQueueVersionState.intValue++
    showInfoToast(s5.addedCountToQueue(tracks.size))
}

internal fun SonoraAppState.playNextRemote(track: RemoteTrack) {
    if (activeRemoteQueue.isEmpty() || activeRemoteIndex !in activeRemoteQueue.indices) {
        playRemoteTrack(listOf(track), 0)
        return
    }
    val insertIdx = (activeRemoteIndex + 1).coerceIn(0, activeRemoteQueue.size)
    val updated = activeRemoteQueue.toMutableList().apply { add(insertIdx, track) }
    activeRemoteQueue = updated
    remoteBaseQueue = remoteBaseQueue + track
    showInfoToast(strings.addedPlayNextToast(track.title))
}

internal fun SonoraAppState.addToQueueRemote(track: RemoteTrack) {
    if (activeRemoteQueue.isEmpty() || activeRemoteIndex !in activeRemoteQueue.indices) {
        playRemoteTrack(listOf(track), 0)
        return
    }
    activeRemoteQueue = activeRemoteQueue + track
    remoteBaseQueue = remoteBaseQueue + track
    showInfoToast(strings.addedToQueueToast(track.title))
}

internal fun SonoraAppState.playNextRemoteBatch(tracks: List<RemoteTrack>) {
    if (tracks.isEmpty()) return
    if (activeRemoteQueue.isEmpty() || activeRemoteIndex !in activeRemoteQueue.indices) {
        playRemoteTrack(tracks, 0)
        showInfoToast(s5.addedCountToQueue(tracks.size))
        return
    }
    val insertIdx = (activeRemoteIndex + 1).coerceIn(0, activeRemoteQueue.size)
    val updated = activeRemoteQueue.toMutableList().apply { addAll(insertIdx, tracks) }
    activeRemoteQueue = updated
    remoteBaseQueue = remoteBaseQueue + tracks
    showInfoToast(s5.addedCountToQueue(tracks.size))
}

internal fun SonoraAppState.addToQueueRemoteBatch(tracks: List<RemoteTrack>) {
    if (tracks.isEmpty()) return
    if (activeRemoteQueue.isEmpty() || activeRemoteIndex !in activeRemoteQueue.indices) {
        playRemoteTrack(tracks, 0)
        showInfoToast(s5.addedCountToQueue(tracks.size))
        return
    }
    activeRemoteQueue = activeRemoteQueue + tracks
    remoteBaseQueue = remoteBaseQueue + tracks
    showInfoToast(s5.addedCountToQueue(tracks.size))
}

internal fun SonoraAppState.startRadioFromRemote(track: RemoteTrack) {
    remoteSmartShuffleEnabled = false
    remoteSmartPickIds = emptySet()
    playRemoteTrack(listOf(track), 0)
    val playJob = remotePlayJob
    scope.launch {
        val station = withContext(Dispatchers.IO) {
            runCatching { fetchUpNextTracks(dataDir, track.provider, track.id) }
                .getOrDefault(emptyList())
        }
        playJob?.join()
        val currentJob = remotePlayJob
        if (station.isNotEmpty() &&
            (currentJob == null || currentJob === playJob) &&
            activeRemoteQueue.getOrNull(activeRemoteIndex)?.id == track.id
        ) {
            val manualAdded = activeRemoteQueue.drop(activeRemoteIndex + 1)
            val manualIds = manualAdded.mapTo(HashSet(manualAdded.size + 1)) { it.id }.apply { add(track.id) }
            val radioTail = station.filter { it.id !in manualIds }
            val combined = listOf(track) + manualAdded + radioTail
            remoteBaseQueue = combined
            activeRemoteQueue = if (remoteShuffleEnabled && radioTail.size > 1) {
                listOf(track) + manualAdded + radioTail.shuffled()
            } else {
                combined
            }
            activeRemoteIndex = 0
            upNextSeedId = track.id
            upNextTracks = station
        }
    }
}

internal fun SonoraAppState.playRadioStation(station: RadioStationItem) {
    val mediaController = controller ?: return
    if (!isAllowedHttpUrl(station.streamUrl)) {
        showInfoToast(s5.errorBadRequest)
        return
    }
    val mediaId = "radio:${station.id}"
    if (nowPlaying?.mediaId == mediaId && mediaController.mediaItemCount > 0) {
        if (mediaController.isPlaying) {
            mediaController.pause()
        } else {
            mediaController.play()
        }
        return
    }
    remotePlayJob?.cancel()
    localQueueFillJob?.cancel()
    resolvingRemoteTrackId = null
    activeRemoteQueue = emptyList()
    remoteBaseQueue = emptyList()
    activeRemoteIndex = -1
    upNextSeedId = null
    upNextTracks = emptyList()
    val metadata = MediaMetadata.Builder()
        .setTitle(station.name)
        .setArtist(s5.radioLiveBadge)
        .build()
    val item = MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(Uri.parse(station.streamUrl))
        .setMediaMetadata(metadata)
        .build()
    AppLogger.log("Radio", "Playing ${station.name}")
    mediaController.setMediaItem(item)
    mediaController.prepare()
    mediaController.play()
    localQueueVersionState.intValue++
}
