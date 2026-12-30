package io.github.pzwt4cc.sonora_android

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.media3.common.C
import androidx.media3.common.Player
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.data.PlayHistoryStore
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import io.github.pzwt4cc.sonora_android.player.SleepTimerMode
import io.github.pzwt4cc.sonora_android.player.SonoraMediaCache
import io.github.pzwt4cc.sonora_android.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.eqSetNormalisation

@Composable
internal fun SonoraOverlays(state: SonoraAppState) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir

    AnimatedVisibility(
        visible = state.showSettings,
        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
    ) {
        SettingsScreen(
            settings = state.settings,
            onSettingsChange = { updated ->
                val normChanged = updated.normalizeLoudness != state.settings.normalizeLoudness
                val cacheChanged = updated.keepTracks != state.settings.keepTracks || updated.cacheGb != state.settings.cacheGb
                val noisyChanged = updated.pauseOnNoisy != state.settings.pauseOnNoisy
                val gaplessChanged = updated.gaplessPlayback != state.settings.gaplessPlayback
                val turnedKeepTracksOff = state.settings.keepTracks && !updated.keepTracks
                state.settings = updated
                scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                if (noisyChanged) {
                    PlaybackService.setHandleAudioBecomingNoisy(updated.pauseOnNoisy)
                }
                if (gaplessChanged) {
                    PlaybackService.setGaplessPlayback(updated.gaplessPlayback)
                }
                if (cacheChanged) {
                    scope.launch(Dispatchers.IO) {
                        SonoraMediaCache.configure(updated.keepTracks, updated.cacheGb)
                    }
                }
                if (turnedKeepTracksOff) {
                    scope.launch(Dispatchers.IO) {
                        SonoraMediaCache.clear(context, updated.cacheGb)
                    }
                }
                if (normChanged) {
                    scope.launch(Dispatchers.IO) {
                        runCatching { eqSetNormalisation(dataDir, updated.normalizeLoudness) }
                    }
                }
            },
            trackCount = state.visibleTracks.size,
            appVersion = state.appVersion,
            updateStatus = state.updateStatus,
            onCheckUpdates = { state.checkForUpdates(force = true) },
            onInstallUpdate = state::installOrDownloadUpdate,
            onRescanLibrary = {
                if (state.hasAudioPermission) {
                    state.localRefreshNonce++
                } else {
                    state.onLaunchPermissions(arrayOf(state.permission))
                }
            },
            onBack = {
                state.showSettings = false
                state.openSettingsOnAbout = false
            },
            openAboutInitially = state.openSettingsOnAbout,
            openAboutNonce = state.openSettingsAboutNonce,
            providerSessions = state.providerSessions,
            onOpenServices = { state.showAccountScreen = true },
            eqEnabled = state.eqEnabled,
            onOpenEqualizer = { state.showEqualizer = true },
            onClearCache = {
                scope.launch(Dispatchers.IO) {
                    SonoraMediaCache.clear(context, state.settings.cacheGb)
                }
            },
            onRemoveAllDownloads = {
                scope.launch(Dispatchers.IO) {
                    OfflineDownloadsStore.removeAll(context)
                }
            },
            onOpenDownloadsManager = { state.showDownloadsManager = true },
            discoveredFolders = state.discoveredFolders,
            onOpenRadio = { state.showRadioOverlay = true },
            onOpenLogs = { state.showLogsDialog = true },
        )
    }

    AnimatedVisibility(
        visible = state.showAccountScreen,
        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
    ) {
        AccountScreen(
            dataDir = dataDir,
            activeProvider = state.activeProvider,
            sessions = state.providerSessions,
            accountsRefreshNonce = state.accountsRefreshNonce,
            onBack = { state.showAccountScreen = false },
            onSelectProvider = { option -> state.selectMusicProvider(option) },
            onSignInProvider = { option ->
                if (option == MusicProviderOption.YouTubeMusic && state.providerSessions["youtube"] == null) {
                    state.showYoutubeSignInChoice = true
                } else {
                    state.authTargetProvider = option
                }
            },
            onSignOutProvider = { option -> state.signOutMusicProvider(option) },
            onSwitchAccount = state::switchProviderAccountAction,
            onRemoveAccount = state::removeProviderAccountAction,
            onOpenSubsonicFolders = { state.showSubsonicFoldersDialog = true },
        )
    }

    AnimatedVisibility(
        visible = state.authTargetProvider != null,
        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
    ) {
        state.authTargetProvider?.let { target ->
            ProviderAuthScreen(
                provider = target,
                dataDir = dataDir,
                onSuccess = {
                    state.authTargetProvider = null
                    state.selectMusicProvider(target)
                    state.refreshSignedInProviders()
                    state.accountsRefreshNonce++
                    state.remoteRefreshNonce++
                },
                onCancel = {
                    state.authTargetProvider = null
                },
            )
        }
    }

    AnimatedVisibility(
        visible = state.showPlayHistory,
        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
    ) {
        PlayHistoryScreen(
            entries = state.playHistory,
            trackByUri = state.trackByUri,
            trackById = state.trackById,
            nowPlayingId = state.nowPlaying?.mediaId,
            isPlaying = state.isPlaying,
            onPlayLocal = { list, idx ->
                state.showPlayHistory = false
                state.playQueue(list, idx, toggleIfCurrent = true)
            },
            onPlayRemote = { list, idx ->
                state.showPlayHistory = false
                state.playRemoteTrack(list, idx, toggleIfCurrent = true)
            },
            onClearHistory = {
                scope.launch {
                    state.playHistory = withContext(Dispatchers.IO) {
                        PlayHistoryStore.clear(context)
                    }
                }
            },
            onBack = { state.showPlayHistory = false },
        )
    }

    val effectiveShuffle = if (state.activeRemoteQueue.isNotEmpty()) state.remoteShuffleEnabled else state.shuffleEnabled

    if (state.isNowPlayingMounted) {
        state.nowPlaying?.let { current ->
            val isRadio = current.mediaId.startsWith("radio:")
            val activeRemote = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)
            val localTrack = if (activeRemote == null && !isRadio) {
                state.trackById[current.mediaId] ?: state.trackByUri[current.mediaId]
            } else {
                null
            }
            val activeFavoriteRemote = activeRemote?.takeIf { !isRadio && it.provider in FAVORITE_PROVIDERS }
            NowPlayingScreen(
                state = current,
                isPlaying = state.isPlaying,
                isCoverExpanded = state.playWhenReady,
                positionMsProvider = { state.positionMsState.longValue },
                durationMs = state.durationMs,
                lyricsDurationMs = localTrack?.durationMs?.takeIf { it > 0L }
                    ?: activeRemote?.durationMs?.toLong()?.takeIf { it > 0L }
                    ?: state.durationMs,
                shuffleEnabled = effectiveShuffle,
                smartShuffleEnabled = state.activeRemoteQueue.isNotEmpty() && state.remoteSmartShuffleEnabled,
                isCurrentTrackSmartPick = activeRemote != null && activeRemote.id in state.remoteSmartPickIds,
                isLiveRadio = isRadio,
                repeatMode = state.repeatMode,
                ambientBackdrop = state.settings.ambientBackdrop,
                dynamicAccent = state.settings.dynamicAccent,
                showTimeLeft = state.settings.showTimeLeft,
                keepScreenOn = state.settings.keepScreenOn,
                coverTint = state.activeCoverTint,
                trackId = activeRemote?.id ?: current.mediaId,
                trackProvider = if (isRadio) "radio" else (activeRemote?.provider ?: "offline"),
                localContentUri = localTrack?.contentUri,
                lyricsEnabled = state.settings.lyricsEnabled && !isRadio,
                karaokeLyrics = state.settings.karaokeLyrics,
                blurLyrics = state.settings.blurLyrics,
                scrollPlainLyrics = state.settings.scrollPlainLyrics,
                romanizedLyrics = state.settings.romanizedLyrics,
                romanizedFirst = state.settings.romanizedFirst,
                romanizationScripts = state.settings.romanizationScripts,
                reduceAnimations = state.settings.reduceAnimations,
                fullscreenLyricsScale = state.settings.fullscreenLyricsScale,
                lyricsForLocalFiles = state.settings.lyricsForLocalFiles,
                lyricsWordSyncedFirst = state.settings.lyricsWordSyncedFirst,
                lyricsProviderOrder = state.settings.lyricsProviderOrder,
                enabledLyricsProviders = state.settings.enabledLyricsProviders,
                isOpen = state.showNowPlaying,
                isObscured = state.showEqualizer || state.showDownloadsManager || state.showRadioOverlay || state.showSettings || state.showPlayHistory || state.showAccountScreen || state.authTargetProvider != null || state.coverViewerModel != null,
                expandProgressProvider = { state.playerExpandAnim.value },
                miniArtBounds = state.miniPlayerArtBounds,
                miniPlayerBounds = state.miniPlayerBounds,
                miniPlayerIsIsland = state.settings.playerBarIsland,
                activeTab = state.nowPlayingTab,
                onActiveTabChange = { state.nowPlayingTab = it },
                onDismiss = { state.showNowPlaying = false },
                onTogglePlayPause = {
                    val mc = state.controller ?: return@NowPlayingScreen
                    if (mc.playWhenReady) mc.pause() else mc.play()
                },
                onPrevious = state::skipPreviousTrack,
                onNext = state::skipNextTrack,
                canSkipNext = state.canSkipNextTrack(),
                onSeekTo = { targetMs ->
                    state.controller?.seekTo(targetMs)
                    state.positionMsState.longValue = targetMs
                },
                onToggleShuffle = state::toggleShuffle,
                onCycleRepeat = state::cycleRepeat,
                queueContent = {
                    val queueTabOpen = state.nowPlayingTab == NowPlayingTab.Queue
                    val queueVersion = if (queueTabOpen) state.localQueueVersionState.intValue else 0
                    val upcomingQueueItems = remember(
                        queueTabOpen,
                        state.activeRemoteQueue,
                        state.activeRemoteIndex,
                        state.controller,
                        queueVersion,
                        state.shuffleEnabled,
                    ) {
                        if (!queueTabOpen) {
                            emptyList()
                        } else if (state.activeRemoteQueue.isNotEmpty() && state.activeRemoteIndex in state.activeRemoteQueue.indices) {
                            ((state.activeRemoteIndex + 1) until state.activeRemoteQueue.size).map { idx ->
                                val tr = state.activeRemoteQueue[idx]
                                QueueTrackItem(
                                    queueIndex = idx,
                                    id = tr.id,
                                    title = tr.title,
                                    artist = tr.artist,
                                    artworkUri = tr.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                                )
                            }
                        } else {
                            val mc = state.controller
                            if (mc == null || mc.mediaItemCount == 0 || mc.currentMediaItemIndex == C.INDEX_UNSET) {
                                emptyList()
                            } else {
                                val timeline = mc.currentTimeline
                                val out = ArrayList<QueueTrackItem>()
                                var w = timeline.getNextWindowIndex(
                                    mc.currentMediaItemIndex,
                                    Player.REPEAT_MODE_OFF,
                                    mc.shuffleModeEnabled,
                                )
                                val guard = HashSet<Int>()
                                while (w != C.INDEX_UNSET && guard.add(w) && out.size < 200) {
                                    val item = mc.getMediaItemAt(w)
                                    out.add(
                                        QueueTrackItem(
                                            queueIndex = w,
                                            id = item.mediaId,
                                            title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "Unknown Title" },
                                            artist = item.mediaMetadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
                                            artworkUri = item.mediaMetadata.artworkUri,
                                        ),
                                    )
                                    w = timeline.getNextWindowIndex(w, Player.REPEAT_MODE_OFF, mc.shuffleModeEnabled)
                                }
                                out
                            }
                        }
                    }
                    val filteredSimilar = remember(state.upNextTracks, state.activeRemoteQueue) {
                        val existingIds = state.activeRemoteQueue.mapTo(HashSet()) { it.id }
                        state.upNextTracks.filter { it.id !in existingIds }
                    }
                    QueueDeck(
                        upcomingItems = upcomingQueueItems,
                        showSimilarSection = state.activeRemoteQueue.isNotEmpty() &&
                            state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)?.provider in RADIO_PROVIDERS,
                        upNextTracks = filteredSimilar,
                        upNextLoading = state.upNextLoading,
                        onClearUpcoming = {
                            if (state.activeRemoteQueue.isNotEmpty() && state.activeRemoteIndex in state.activeRemoteQueue.indices) {
                                state.activeRemoteQueue = state.activeRemoteQueue.take(state.activeRemoteIndex + 1)
                                state.remoteBaseQueue = state.activeRemoteQueue
                            } else {
                                val mc = state.controller
                                if (mc != null && mc.currentMediaItemIndex != C.INDEX_UNSET) {
                                    val cur = mc.currentMediaItemIndex
                                    if (cur + 1 < mc.mediaItemCount) {
                                        mc.removeMediaItems(cur + 1, mc.mediaItemCount)
                                    }
                                    if (cur > 0) {
                                        mc.removeMediaItems(0, cur)
                                    }
                                    state.localQueueVersionState.intValue++
                                }
                            }
                        },
                        onSelectQueueIndex = { idx ->
                            if (state.activeRemoteQueue.isNotEmpty()) {
                                state.playRemoteTrack(state.activeRemoteQueue, idx, preserveBase = true)
                            } else {
                                state.controller?.seekToDefaultPosition(idx)
                                state.controller?.play()
                            }
                        },
                        onMoveQueueItem = { fromIdx, toIdx ->
                            if (state.activeRemoteQueue.isNotEmpty()) {
                                if (fromIdx in state.activeRemoteQueue.indices &&
                                    toIdx in state.activeRemoteQueue.indices &&
                                    fromIdx > state.activeRemoteIndex &&
                                    toIdx > state.activeRemoteIndex
                                ) {
                                    val mutable = state.activeRemoteQueue.toMutableList()
                                    val moved = mutable.removeAt(fromIdx)
                                    mutable.add(toIdx, moved)
                                    state.activeRemoteQueue = mutable
                                    if (!state.remoteShuffleEnabled && !state.remoteSmartShuffleEnabled) {
                                        state.remoteBaseQueue = mutable
                                    }
                                }
                            } else {
                                val mc = state.controller
                                if (mc != null && fromIdx in 0 until mc.mediaItemCount && toIdx in 0 until mc.mediaItemCount && fromIdx != toIdx) {
                                    mc.moveMediaItem(fromIdx, toIdx)
                                    state.localQueueVersionState.intValue++
                                }
                            }
                        },
                        onRemoveQueueItem = { idx ->
                            if (state.activeRemoteQueue.isNotEmpty()) {
                                if (idx in state.activeRemoteQueue.indices && idx != state.activeRemoteIndex) {
                                    val mutable = state.activeRemoteQueue.toMutableList()
                                    mutable.removeAt(idx)
                                    if (idx < state.activeRemoteIndex) {
                                        state.activeRemoteIndex--
                                    }
                                    state.activeRemoteQueue = mutable
                                }
                            } else {
                                val mc = state.controller
                                if (mc != null && idx != mc.currentMediaItemIndex && idx in 0 until mc.mediaItemCount) {
                                    mc.removeMediaItem(idx)
                                    state.localQueueVersionState.intValue++
                                }
                            }
                        },
                        onPlaySimilarTrack = { list, idx ->
                            val merged = state.activeRemoteQueue.take(state.activeRemoteIndex + 1) + list
                            val startAt = state.activeRemoteIndex + 1 + idx
                            state.playRemoteTrack(merged, startAt)
                        },
                        onAppendSimilarTrack = state::addToQueueRemote,
                    )
                },
                eqEnabled = state.eqEnabled,
                onOpenEqualizer = { state.showEqualizer = true },
                sleepTimerActive = state.sleepTimerMode != SleepTimerMode.Off,
                onOpenSleepTimer = { state.showSleepTimerDialog = true },
                outputDevice = state.audioCurrentDevice,
                outputOverrideActive = state.audioPreferredDeviceId != null,
                onOpenOutputPicker = { state.showOutputPicker = true },
                dataDir = dataDir,
                visualizerStyle = state.settings.visualizerStyle,
                visualizerScreens = state.settings.visualizerScreens,
                skipRanges = state.sponsorSkipRanges,
                isFavorite = activeFavoriteRemote != null &&
                    favoriteTrackKey(activeFavoriteRemote.provider, activeFavoriteRemote.id) in state.favoriteTrackKeys,
                onToggleFavorite = if (activeFavoriteRemote != null && state.canUseNetwork && !state.isYoutubeGuest) {
                    { state.toggleRemoteFavorite(activeFavoriteRemote) }
                } else {
                    null
                },
                onCoverLongClick = when {
                    activeRemote != null -> ({ state.remoteTrackForMenu = activeRemote })
                    localTrack != null -> ({ state.trackForPlaylistDialog = localTrack })
                    else -> null
                },
                onArtistClick = if (!isRadio && current.artist.isNotBlank() && current.artist != "Unknown Artist") {
                    {
                        state.showNowPlaying = false
                        val remoteTrack = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)
                        if (remoteTrack != null) {
                            state.openRemoteArtist(remoteTrack.artist, remoteTrack.provider)
                        } else {
                            val local = state.trackById[current.mediaId] ?: state.trackByUri[current.mediaId]
                            state.openLocalArtist(local?.artist ?: current.artist)
                        }
                    }
                } else {
                    null
                },
                onAlbumClick = if (!isRadio && current.album.isNotBlank()) {
                    {
                        state.showNowPlaying = false
                        val remoteTrack = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)
                        if (remoteTrack != null) {
                            state.openRemoteAlbum(
                                remoteTrack.album.ifBlank { current.album },
                                remoteTrack.artist,
                                remoteTrack.provider,
                            )
                        } else {
                            val local = state.trackById[current.mediaId] ?: state.trackByUri[current.mediaId]
                            state.openLocalAlbum(
                                local?.album?.ifBlank { current.album } ?: current.album,
                                local?.artist ?: current.artist,
                                local?.albumKey,
                            )
                        }
                    }
                } else {
                    null
                },
                onOpenTrackMenu = when {
                    !isRadio && activeRemote != null -> ({ state.remoteTrackForMenu = activeRemote })
                    !isRadio && localTrack != null -> ({ state.trackForPlaylistDialog = localTrack })
                    else -> null
                },
            )
        }
    }

    AnimatedVisibility(
        visible = state.showDownloadsManager,
        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
    ) {
        val cachedTracksList by produceState(
            initialValue = emptyList<SonoraMediaCache.CachedTrackEntry>(),
            state.showDownloadsManager,
            state.cacheRevision,
            state.settings.keepTracks,
            state.settings.cacheGb,
        ) {
            value = if (state.showDownloadsManager) {
                withContext(Dispatchers.IO) {
                    SonoraMediaCache.listCachedTracks(context, state.settings.cacheGb)
                }
            } else {
                emptyList()
            }
        }
        val cacheUsedBytes by produceState(
            initialValue = 0L,
            state.showDownloadsManager,
            state.cacheRevision,
            state.settings.keepTracks,
            state.settings.cacheGb,
        ) {
            value = if (state.showDownloadsManager) {
                withContext(Dispatchers.IO) {
                    SonoraMediaCache.usedBytes(context, state.settings.cacheGb)
                }
            } else {
                0L
            }
        }
        val sortedDownloadedEntries = remember(state.downloadedEntries) {
            state.downloadedEntries.values.toList().reversed()
        }
        DownloadsOverlay(
            activeDownloads = state.activeDownloads.values.toList(),
            downloadedEntries = sortedDownloadedEntries,
            cachedTracks = cachedTracksList,
            cacheUsedBytes = cacheUsedBytes,
            cacheLimitGb = state.settings.cacheGb,
            remoteTrackByKey = state.remoteTrackByKey,
            onCancelDownload = { key -> OfflineDownloadsStore.cancelDownload(key) },
            onCancelAllDownloads = { OfflineDownloadsStore.cancelAllDownloads() },
            onPlayDownloaded = { queue, idx -> state.playRemoteTrack(queue, idx, toggleIfCurrent = true) },
            onRemoveDownloaded = { entry ->
                scope.launch(Dispatchers.IO) {
                    OfflineDownloadsStore.removeDownload(context, entry.provider, entry.id)
                }
            },
            onRemoveAllDownloads = {
                scope.launch(Dispatchers.IO) {
                    OfflineDownloadsStore.removeAll(context)
                }
            },
            onRemoveCached = { key ->
                scope.launch(Dispatchers.IO) {
                    SonoraMediaCache.removeCachedTrack(context, key, state.settings.cacheGb)
                }
            },
            onClearCache = {
                scope.launch(Dispatchers.IO) {
                    SonoraMediaCache.clear(context, state.settings.cacheGb)
                }
            },
            onDismiss = { state.showDownloadsManager = false },
        )
    }

    AnimatedVisibility(
        visible = state.showRadioOverlay,
        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
    ) {
        RadioStationsOverlay(
            stations = state.radioStations,
            currentMediaId = state.nowPlaying?.mediaId,
            isPlaying = state.isPlaying,
            subsonicSignedIn = "subsonic" in state.signedInProviders && state.canUseNetwork,
            onPlayStation = state::playRadioStation,
            onSaveStation = state::saveRadioStation,
            onDeleteStation = state::deleteRadioStation,
            onDismiss = { state.showRadioOverlay = false },
        )
    }

    AnimatedVisibility(
        visible = state.showEqualizer,
        enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
    ) {
        EqualizerScreen(
            dataDir = dataDir,
            onBack = { state.showEqualizer = false },
            onStateUpdated = { state.eqEnabled = it },
            isPlaying = state.isPlaying,
        )
    }

    val coverModel = state.coverViewerModel
    if (coverModel != null) {
        CoverViewerOverlay(
            imageModel = coverModel,
            originBounds = state.coverViewerOriginBounds,
            originCornerDp = state.coverViewerOriginCornerDp,
            onDismiss = {
                state.coverViewerModel = null
                state.coverViewerOriginBounds = null
            },
        )
    }
}
