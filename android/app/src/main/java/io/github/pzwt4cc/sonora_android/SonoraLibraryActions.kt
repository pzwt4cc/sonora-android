package io.github.pzwt4cc.sonora_android

import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.core.content.ContextCompat
import io.github.pzwt4cc.sonora_android.data.AppLogger
import io.github.pzwt4cc.sonora_android.data.AppUpdateStatus
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.data.PinnedPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.remotePlaylistPinKey
import io.github.pzwt4cc.sonora_android.data.RadioStationItem
import io.github.pzwt4cc.sonora_android.data.RadioStationsStore
import io.github.pzwt4cc.sonora_android.data.SearchHistoryStore
import io.github.pzwt4cc.sonora_android.data.SmartPlaylist
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.cachedAvailableUpdate
import io.github.pzwt4cc.sonora_android.data.cachedReleaseApk
import io.github.pzwt4cc.sonora_android.data.checkLatestRelease
import io.github.pzwt4cc.sonora_android.data.downloadReleaseApk
import io.github.pzwt4cc.sonora_android.data.launchApkInstall
import io.github.pzwt4cc.sonora_android.data.notifyUpdateAvailable
import io.github.pzwt4cc.sonora_android.data.saveUpdateCheckResult
import io.github.pzwt4cc.sonora_android.data.shouldAutoCheckUpdates
import io.github.pzwt4cc.sonora_android.ui.FAVORITE_PROVIDERS
import io.github.pzwt4cc.sonora_android.ui.LIBRARY_IS_FAVORITES_PROVIDERS
import io.github.pzwt4cc.sonora_android.ui.LibraryAlbum
import io.github.pzwt4cc.sonora_android.ui.LibraryDetail
import io.github.pzwt4cc.sonora_android.ui.MusicProviderOption
import io.github.pzwt4cc.sonora_android.ui.clearSonoraWebViewData
import io.github.pzwt4cc.sonora_android.ui.SonoraPrefs
import io.github.pzwt4cc.sonora_android.ui.favoriteTrackKey
import io.github.pzwt4cc.sonora_android.ui.formatSonoraError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.AudioTags
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemoteArtist
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.ServerSmartPlaylist
import uniffi.sonora_ffi.addTrackToRemotePlaylist
import uniffi.sonora_ffi.addTracksToRemotePlaylist
import uniffi.sonora_ffi.createRemotePlaylist
import uniffi.sonora_ffi.deleteRemotePlaylist
import uniffi.sonora_ffi.fetchRemotePlaylistIsPublic
import uniffi.sonora_ffi.followShortLink
import uniffi.sonora_ffi.parseMediaLink
import uniffi.sonora_ffi.renameRemotePlaylist
import uniffi.sonora_ffi.resolveSonoRsLink
import uniffi.sonora_ffi.setProviderAlbumFavorite
import uniffi.sonora_ffi.setRemotePlaylistPublic
import uniffi.sonora_ffi.createRadioStation
import uniffi.sonora_ffi.deleteProviderSession
import uniffi.sonora_ffi.deleteRadioStation as ffiDeleteRadioStation
import uniffi.sonora_ffi.deleteServerSmartPlaylist
import uniffi.sonora_ffi.fetchProviderFavoriteIds
import uniffi.sonora_ffi.fetchProviderPlaylistTracks
import uniffi.sonora_ffi.getPlaylists
import uniffi.sonora_ffi.getSignedInProviders
import uniffi.sonora_ffi.removeProviderAccount
import uniffi.sonora_ffi.removeTrackFromRemotePlaylist
import uniffi.sonora_ffi.saveServerSmartPlaylist
import uniffi.sonora_ffi.searchProvider
import uniffi.sonora_ffi.setProviderTrackFavorite
import uniffi.sonora_ffi.switchProviderAccount
import uniffi.sonora_ffi.updateRadioStation
import uniffi.sonora_ffi.writeAudioTagsFd

internal fun SonoraAppState.requestAllPlayerPermissionsNow() {
    SonoraPrefs.markPermissionsPrompted(context)
    val missing = requiredPlayerPermissions().filter { perm ->
        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
    }.toTypedArray()
    if (missing.isNotEmpty()) {
        onLaunchPermissions(missing)
    }
}

internal fun SonoraAppState.persistEditedTags(
    track: LocalTrack,
    tags: AudioTags,
    allowPermissionPrompt: Boolean,
) {
    scope.launch {
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = context.contentResolver.openFileDescriptor(track.contentUri, "rw")
                    ?: error("Cannot open audio file")
                val fd = try {
                    pfd.detachFd()
                } catch (err: Throwable) {
                    runCatching { pfd.close() }
                    throw err
                }
                writeAudioTagsFd(fd, tags)
            }
        }
        outcome.onSuccess {
            if (track.filePath.isNotBlank()) {
                MediaScannerConnection.scanFile(context, arrayOf(track.filePath), null) { _, _ -> }
            }
            trackForTagEditor = null
            pendingTagWrite = null
            localRefreshNonce++
            Toast.makeText(
                context,
                s4.formatTagsSaved(tags.title.ifBlank { track.title }),
                Toast.LENGTH_SHORT,
            ).show()
        }.onFailure { err ->
            val isSecurity = err is SecurityException || err.cause is SecurityException
            val intentSender = if (allowPermissionPrompt && isSecurity) {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                        pendingTagWrite = track to tags
                        runCatching {
                            MediaStore.createWriteRequest(context.contentResolver, listOf(track.contentUri)).intentSender
                        }.getOrNull()
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && err is RecoverableSecurityException -> {
                        pendingTagWrite = track to tags
                        err.userAction.actionIntent.intentSender
                    }
                    else -> null
                }
            } else {
                null
            }
            if (intentSender != null) {
                runCatching {
                    onLaunchWriteRequest(IntentSenderRequest.Builder(intentSender).build())
                }.onFailure {
                    pendingTagWrite = null
                    Toast.makeText(context, err.localizedMessage ?: s4.tagsFailed, Toast.LENGTH_SHORT).show()
                }
            } else {
                pendingTagWrite = null
                Toast.makeText(context, err.localizedMessage ?: s4.tagsFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

internal fun SonoraAppState.checkForUpdates(force: Boolean = true) {
    if (updateStatus is AppUpdateStatus.Checking || updateStatus is AppUpdateStatus.Downloading) return
    val channel = settings.updateChannel
    if (!force && !shouldAutoCheckUpdates(context)) {
        cachedAvailableUpdate(context, appVersion, channel = channel)?.let { cached ->
            updateStatus = cached
            if (cached is AppUpdateStatus.Available) {
                notifyUpdateAvailable(
                    context = context,
                    release = cached.release,
                    title = strings.updatesCoreGroup,
                    message = strings.updateStatusFound(cached.release.version),
                )
            } else if (cached is AppUpdateStatus.ReadyToInstall) {
                notifyUpdateAvailable(
                    context = context,
                    release = cached.release,
                    title = strings.updatesCoreGroup,
                    message = strings.updateReady(cached.release.version),
                )
            }
        }
        return
    }
    updateStatus = AppUpdateStatus.Checking
    scope.launch {
        val res = checkLatestRelease(appVersion, channel = channel)
        val resolved = if (res is AppUpdateStatus.Available) {
            val cached = cachedReleaseApk(context, res.release)
            if (cached != null) AppUpdateStatus.ReadyToInstall(res.release, cached) else res
        } else {
            res
        }
        saveUpdateCheckResult(context, resolved)
        updateStatus = resolved
        if (!force) {
            when (resolved) {
                is AppUpdateStatus.Available -> notifyUpdateAvailable(
                    context = context,
                    release = resolved.release,
                    title = strings.updatesCoreGroup,
                    message = strings.updateStatusFound(resolved.release.version),
                )
                is AppUpdateStatus.ReadyToInstall -> notifyUpdateAvailable(
                    context = context,
                    release = resolved.release,
                    title = strings.updatesCoreGroup,
                    message = strings.updateReady(resolved.release.version),
                )
                else -> Unit
            }
        }
    }
}

internal fun SonoraAppState.installOrDownloadUpdate() {
    val current = updateStatus
    if (current is AppUpdateStatus.ReadyToInstall && current.apkFile.isFile) {
        launchApkInstall(context, current.apkFile)
        return
    }
    val release = (current as? AppUpdateStatus.Available)?.release
        ?: (current as? AppUpdateStatus.ReadyToInstall)?.release
        ?: return
    val cached = cachedReleaseApk(context, release)
    if (cached != null) {
        updateStatus = AppUpdateStatus.ReadyToInstall(release, cached)
        launchApkInstall(context, cached)
        return
    }
    updateStatus = AppUpdateStatus.Downloading(release, 0f)
    scope.launch {
        val result = downloadReleaseApk(context, release) { progress ->
            updateStatus = AppUpdateStatus.Downloading(release, progress)
        }
        result.onSuccess { file ->
            updateStatus = AppUpdateStatus.ReadyToInstall(release, file)
            launchApkInstall(context, file)
        }.onFailure { err ->
            updateStatus = AppUpdateStatus.Available(release)
            Toast.makeText(
                context,
                err.localizedMessage ?: strings.updateStatusFailed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}

internal suspend fun SonoraAppState.commitFavoriteRemoval(
    pending: PendingFavoriteRemoval,
    restoreOnFailure: Boolean,
) {
    val res = withContext(Dispatchers.IO) {
        runCatching {
            setProviderTrackFavorite(dataDir, pending.track.provider, pending.track.id, false)
        }
    }
    res.onFailure { err ->
        if (restoreOnFailure) {
            favoriteTrackKeys = favoriteTrackKeys + favoriteTrackKey(pending.track.provider, pending.track.id)
            if (pending.libraryIndex >= 0 &&
                (pending.track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || pending.track.provider == "youtube") &&
                activeProvider.slug == pending.track.provider &&
                remoteLibraryTracks.none { it.id == pending.track.id && it.provider == pending.track.provider }
            ) {
                val mutable = remoteLibraryTracks.toMutableList()
                mutable.add(pending.libraryIndex.coerceIn(0, mutable.size), pending.track)
                remoteLibraryTracks = mutable
            }
        }
        Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
    }
}

internal fun SonoraAppState.undoPendingFavoriteRemoval() {
    val current = pendingFavoriteRemoval ?: return
    pendingFavoriteRemoval = null
    val key = favoriteTrackKey(current.track.provider, current.track.id)
    favoriteTrackKeys = favoriteTrackKeys + key
    if (current.libraryIndex >= 0 &&
        (current.track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || current.track.provider == "youtube") &&
        activeProvider.slug == current.track.provider &&
        remoteLibraryTracks.none { it.id == current.track.id && it.provider == current.track.provider }
    ) {
        val mutable = remoteLibraryTracks.toMutableList()
        mutable.add(current.libraryIndex.coerceIn(0, mutable.size), current.track)
        remoteLibraryTracks = mutable
    }
}

internal fun SonoraAppState.toggleRemoteFavorite(track: RemoteTrack) {
    if (track.provider !in FAVORITE_PROVIDERS) return
    if (track.provider == "youtube" && providerSessions["youtube"]?.isGuest == true) return
    val key = favoriteTrackKey(track.provider, track.id)
    val wasLiked = key in favoriteTrackKeys
    if (!wasLiked) {
        if (pendingFavoriteRemoval?.let {
                it.track.provider == track.provider && it.track.id == track.id
            } == true
        ) {
            undoPendingFavoriteRemoval()
            showInfoToast(strings.addedToToast(s2.likedSongsDefault))
            return
        }
        favoriteTrackKeys = favoriteTrackKeys + key
        val addedToLibrary = (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
            activeProvider.slug == track.provider &&
            remoteLibraryTracks.none { it.id == track.id && it.provider == track.provider }
        if (addedToLibrary) {
            remoteLibraryTracks = listOf(track) + remoteLibraryTracks
        }
        showInfoToast(strings.addedToToast(s2.likedSongsDefault))
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    setProviderTrackFavorite(dataDir, track.provider, track.id, true)
                }
            }
            res.onFailure { err ->
                favoriteTrackKeys = favoriteTrackKeys - key
                if (addedToLibrary) {
                    remoteLibraryTracks = remoteLibraryTracks.filterNot {
                        it.id == track.id && it.provider == track.provider
                    }
                }
                Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
            }
        }
    } else {
        favoriteTrackKeys = favoriteTrackKeys - key
        val idx = if (
            (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
            activeProvider.slug == track.provider
        ) {
            remoteLibraryTracks.indexOfFirst { it.id == track.id && it.provider == track.provider }
        } else {
            -1
        }
        if (idx >= 0) {
            remoteLibraryTracks = remoteLibraryTracks.filterNot { it.id == track.id && it.provider == track.provider }
        }
        val previousPending = pendingFavoriteRemoval
        if (previousPending != null) {
            scope.launch {
                commitFavoriteRemoval(previousPending, restoreOnFailure = true)
            }
        }
        pendingRemovalSeq += 1L
        pendingFavoriteRemoval = PendingFavoriteRemoval(
            id = pendingRemovalSeq,
            track = track,
            libraryIndex = idx,
        )
    }
}

internal fun SonoraAppState.addRemoteTrackToPlaylist(
    playlist: RemotePlaylist,
    track: RemoteTrack,
) {
    val hiddenKey = "${playlist.id}:${track.id}"
    val wasHidden = hiddenKey in hiddenPlaylistTrackKeys
    if (wasHidden) {
        hiddenPlaylistTrackKeys = hiddenPlaylistTrackKeys - hiddenKey
    }
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                addTrackToRemotePlaylist(dataDir, track.provider, playlist.id, track.id)
            }
        }
        res.onSuccess {
            Toast.makeText(context, strings.addedToToast(playlist.title), Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            if (wasHidden) {
                hiddenPlaylistTrackKeys = hiddenPlaylistTrackKeys + hiddenKey
            }
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.removeRemoteTrackFromPlaylist(
    playlist: RemotePlaylist,
    track: RemoteTrack,
) {
    val hiddenKey = "${playlist.id}:${track.id}"
    hiddenPlaylistTrackKeys = hiddenPlaylistTrackKeys + hiddenKey
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                removeTrackFromRemotePlaylist(dataDir, track.provider, playlist.id, track.id)
            }
        }
        res.onSuccess {
            showInfoToast(strings.favoriteRemovedToast(track.title))
        }.onFailure { err ->
            hiddenPlaylistTrackKeys = hiddenPlaylistTrackKeys - hiddenKey
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.refreshPlaylists() {
    scope.launch {
        playlists = withContext(Dispatchers.IO) {
            runCatching { getPlaylists(dataDir) }.getOrDefault(playlists)
        }
    }
}

internal fun SonoraAppState.recordSearchQuery(query: String) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return
    val historyScope = searchHistoryScope
    scope.launch {
        val updated = withContext(Dispatchers.IO) {
            SearchHistoryStore.add(context, historyScope, trimmed)
        }
        if (searchHistoryScope == historyScope) {
            searchHistory = updated
        }
    }
}

internal fun SonoraAppState.removeSearchHistoryItem(query: String) {
    val historyScope = searchHistoryScope
    scope.launch {
        val updated = withContext(Dispatchers.IO) {
            SearchHistoryStore.remove(context, historyScope, query)
        }
        if (searchHistoryScope == historyScope) {
            searchHistory = updated
        }
    }
}

internal fun SonoraAppState.clearSearchHistory() {
    val historyScope = searchHistoryScope
    scope.launch {
        val updated = withContext(Dispatchers.IO) {
            SearchHistoryStore.clear(context, historyScope)
        }
        if (searchHistoryScope == historyScope) {
            searchHistory = updated
        }
    }
}

internal fun SonoraAppState.clearTrackSelection() {
    selectedLocalTrackIds = emptySet()
    selectedRemoteTracks = emptyMap()
}

internal fun SonoraAppState.toggleSelectLocalTrack(track: LocalTrack) {
    if (selectedRemoteTracks.isNotEmpty()) {
        selectedRemoteTracks = emptyMap()
    }
    selectedLocalTrackIds = if (track.id in selectedLocalTrackIds) {
        selectedLocalTrackIds - track.id
    } else {
        selectedLocalTrackIds + track.id
    }
}

internal fun SonoraAppState.toggleSelectRemoteTrack(track: RemoteTrack) {
    if (selectedLocalTrackIds.isNotEmpty()) {
        selectedLocalTrackIds = emptySet()
    }
    val key = "${track.provider}:${track.id}"
    selectedRemoteTracks = if (key in selectedRemoteTracks) {
        selectedRemoteTracks - key
    } else {
        selectedRemoteTracks + (key to track)
    }
}

internal fun SonoraAppState.downloadRemoteTrack(track: RemoteTrack) {
    scope.launch {
        val result = withContext(Dispatchers.IO) {
            OfflineDownloadsStore.downloadTrack(
                context = context,
                track = track,
                streamQuality = settings.streamQuality,
                transcodeFormat = settings.subsonicFormat,
                transcodeBitrate = settings.subsonicBitrate,
            )
        }
        result.onFailure { err ->
            if (err !is CancellationException) {
                Toast.makeText(
                    context,
                    formatSonoraError(err, strings),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
}

internal fun SonoraAppState.downloadRemoteTracks(tracks: List<RemoteTrack>) {
    if (tracks.isEmpty()) return
    val batchEpoch = OfflineDownloadsStore.currentBatchEpoch()
    scope.launch {
        val firstFailure = withContext(Dispatchers.IO) {
            var failure: Throwable? = null
            for (track in tracks) {
                if (OfflineDownloadsStore.currentBatchEpoch() != batchEpoch) break
                if (OfflineDownloadsStore.findLocal(context, track.provider, track.id) == null) {
                    val res = OfflineDownloadsStore.downloadTrack(
                        context = context,
                        track = track,
                        streamQuality = settings.streamQuality,
                        transcodeFormat = settings.subsonicFormat,
                        transcodeBitrate = settings.subsonicBitrate,
                    )
                    val err = res.exceptionOrNull()
                    if (err is CancellationException) {
                        if (OfflineDownloadsStore.currentBatchEpoch() != batchEpoch) break
                    } else if (failure == null) {
                        failure = err
                    }
                }
            }
            failure
        }
        if (firstFailure != null) {
            Toast.makeText(
                context,
                formatSonoraError(firstFailure, strings),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}

internal fun SonoraAppState.refreshSignedInProviders() {
    scope.launch {
        val sessions = withContext(Dispatchers.IO) {
            runCatching {
                getSignedInProviders(dataDir).associateBy { it.provider }
            }.getOrDefault(providerSessions)
        }
        providerSessions = sessions
        signedInProviders = sessions.keys
    }
}

internal fun SonoraAppState.selectMusicProvider(option: MusicProviderOption) {
    val updated = settings.copy(musicProvider = option.slug)
    settings = updated
    scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
}

internal fun SonoraAppState.signOutMusicProvider(option: MusicProviderOption) {
    clearSonoraWebViewData(providerSlug = option.slug)
    if (option == activeProvider) {
        selectMusicProvider(MusicProviderOption.Offline)
    }
    scope.launch {
        withContext(Dispatchers.IO) {
            runCatching { deleteProviderSession(dataDir, option.slug) }
        }
        refreshSignedInProviders()
        accountsRefreshNonce++
    }
}

internal fun SonoraAppState.switchProviderAccountAction(option: MusicProviderOption, accountId: String) {
    scope.launch {
        val ok = withContext(Dispatchers.IO) {
            runCatching { switchProviderAccount(dataDir, option.slug, accountId) }.getOrDefault(false)
        }
        if (ok) {
            refreshSignedInProviders()
            accountsRefreshNonce++
            if (option == activeProvider) {
                remoteRefreshNonce++
            } else {
                selectMusicProvider(option)
            }
            if (option == MusicProviderOption.Subsonic) {
                radioRefreshNonce++
                serverSmartRefreshNonce++
            }
        }
    }
}

internal fun SonoraAppState.removeProviderAccountAction(option: MusicProviderOption, accountId: String) {
    scope.launch {
        val remainingSessions = withContext(Dispatchers.IO) {
            runCatching { removeProviderAccount(dataDir, option.slug, accountId) }
            runCatching { getSignedInProviders(dataDir).associateBy { it.provider } }.getOrNull()
        }
        if (remainingSessions != null) {
            providerSessions = remainingSessions
            signedInProviders = remainingSessions.keys
            if (option == activeProvider && option.slug !in remainingSessions) {
                selectMusicProvider(MusicProviderOption.Offline)
            } else if (option == activeProvider) {
                remoteRefreshNonce++
            }
        } else {
            refreshSignedInProviders()
        }
        accountsRefreshNonce++
    }
}

internal fun SonoraAppState.saveRadioStation(
    existing: RadioStationItem?,
    name: String,
    streamUrl: String,
    homepageUrl: String?,
    saveToServer: Boolean,
) {
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                when {
                    existing?.isServerStation == true -> {
                        updateRadioStation(dataDir, "subsonic", existing.id, name, streamUrl, homepageUrl)
                    }
                    existing == null && saveToServer -> {
                        createRadioStation(dataDir, "subsonic", name, streamUrl, homepageUrl)
                    }
                    else -> {
                        RadioStationsStore.upsert(context, existing?.id, name, streamUrl, homepageUrl)
                    }
                }
            }
        }
        res.onSuccess {
            radioRefreshNonce++
        }.onFailure { err ->
            AppLogger.log("Radio", "Save failed: ${err.message}")
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.deleteRadioStation(station: RadioStationItem) {
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                if (station.isServerStation) {
                    ffiDeleteRadioStation(dataDir, "subsonic", station.id)
                } else {
                    RadioStationsStore.delete(context, station.id)
                }
            }
        }
        res.onSuccess {
            radioRefreshNonce++
        }.onFailure { err ->
            AppLogger.log("Radio", "Delete failed: ${err.message}")
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.saveServerSmartPlaylistAction(
    existing: ServerSmartPlaylist?,
    playlist: SmartPlaylist,
) {
    scope.launch {
        val rulesJson = SmartPlaylistsStore.toNavidromeRulesJson(playlist)
        val res = withContext(Dispatchers.IO) {
            runCatching {
                saveServerSmartPlaylist(
                    dataDir = dataDir,
                    provider = "subsonic",
                    id = existing?.id,
                    name = playlist.name,
                    comment = existing?.comment.orEmpty(),
                    public = existing?.public ?: false,
                    rulesJson = rulesJson,
                )
            }
        }
        res.onSuccess {
            serverSmartRefreshNonce++
        }.onFailure { err ->
            AppLogger.log("ServerSmart", "Save failed: ${err.message}")
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.deleteServerSmartPlaylistAction(playlist: ServerSmartPlaylist) {
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching { deleteServerSmartPlaylist(dataDir, "subsonic", playlist.id) }
        }
        res.onSuccess {
            detailStack = detailStack.filterNot {
                it is LibraryDetail.RemotePlaylist && it.playlist.id == playlist.id && it.playlist.provider == "subsonic"
            }
            serverSmartRefreshNonce++
        }.onFailure { err ->
            AppLogger.log("ServerSmart", "Delete failed: ${err.message}")
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.togglePinRemotePlaylist(playlist: RemotePlaylist) {
    scope.launch {
        val (updated, pinned) = withContext(Dispatchers.IO) {
            PinnedPlaylistsStore.toggleRemote(context, playlist)
        }
        pinnedRemotePlaylists = updated
        Toast.makeText(
            context,
            if (pinned) "${strings.pinAction}: ${playlist.title}" else strings.unpinnedToast(playlist.title),
            Toast.LENGTH_SHORT,
        ).show()
    }
}

internal fun SonoraAppState.togglePinLocalPlaylist(playlist: PlaylistRecord) {
    scope.launch {
        val (updated, pinned) = withContext(Dispatchers.IO) {
            PinnedPlaylistsStore.toggleLocal(context, playlist.id)
        }
        pinnedLocalIds = updated
        Toast.makeText(
            context,
            if (pinned) "${strings.pinAction}: ${playlist.name}" else strings.unpinnedToast(playlist.name),
            Toast.LENGTH_SHORT,
        ).show()
    }
}

internal fun SonoraAppState.togglePinRemoteAlbum(album: RemoteAlbum) {
    scope.launch {
        val (updated, pinned) = withContext(Dispatchers.IO) {
            PinnedPlaylistsStore.toggleRemoteAlbum(context, album)
        }
        pinnedRemoteAlbums = updated
        Toast.makeText(
            context,
            if (pinned) "${strings.pinAction}: ${album.title}" else strings.unpinnedToast(album.title),
            Toast.LENGTH_SHORT,
        ).show()
    }
}

internal fun SonoraAppState.togglePinLocalAlbum(album: LibraryAlbum) {
    scope.launch {
        val (updated, pinned) = withContext(Dispatchers.IO) {
            PinnedPlaylistsStore.toggleLocalAlbum(context, album.key)
        }
        pinnedLocalAlbumKeys = updated
        Toast.makeText(
            context,
            if (pinned) "${strings.pinAction}: ${album.title}" else strings.unpinnedToast(album.title),
            Toast.LENGTH_SHORT,
        ).show()
    }
}

private fun LibraryDetail.isArtistOrAlbumDetail(): Boolean =
    this is LibraryDetail.Artist ||
        this is LibraryDetail.Album ||
        this is LibraryDetail.RemoteArtist ||
        this is LibraryDetail.RemoteAlbum

private fun SonoraAppState.pushNavDetail(detail: LibraryDetail, replaceArtistAlbum: Boolean) {
    detailStack = if (replaceArtistAlbum) {
        detailStack.filterNot { it.isArtistOrAlbumDetail() } + detail
    } else {
        detailStack + detail
    }
}

internal fun SonoraAppState.openTrackDetails(
    detail: LibraryDetail,
    fromNowPlaying: Boolean = showNowPlaying,
) {
    pendingDropSongDetailAfterExpand = false
    showNowPlaying = false
    detailStack = detailStack.filterNot {
        it is LibraryDetail.LocalSong || it is LibraryDetail.RemoteSong
    } + detail
    returnToNowPlayingOnDetailBack = fromNowPlaying
}

internal fun SonoraAppState.popDetailBack() {
    val popped = detailStack.lastOrNull()
    if ((popped is LibraryDetail.LocalSong || popped is LibraryDetail.RemoteSong) &&
        returnToNowPlayingOnDetailBack &&
        nowPlaying != null
    ) {
        returnToNowPlayingOnDetailBack = false
        pendingDropSongDetailAfterExpand = true
        showNowPlaying = true
    } else {
        pendingDropSongDetailAfterExpand = false
        returnToNowPlayingOnDetailBack = false
        detailStack = detailStack.dropLast(1)
    }
}

internal fun SonoraAppState.openNowPlaying() {
    returnToNowPlayingOnDetailBack = false
    pendingDropSongDetailAfterExpand = false
    detailStack = detailStack.filterNot {
        it is LibraryDetail.LocalSong || it is LibraryDetail.RemoteSong
    }
    showNowPlaying = true
}

internal fun SonoraAppState.openLocalArtist(artistName: String) {
    val target = artistName.trim()
    if (target.isEmpty()) return
    val fromNowPlaying = showNowPlaying
    pendingDropSongDetailAfterExpand = false
    showNowPlaying = false
    returnToNowPlayingOnDetailBack = false
    val found = artists.firstOrNull { it.name.equals(target, ignoreCase = true) }
        ?: artists.firstOrNull { it.name.contains(target, ignoreCase = true) }
    if (found != null) {
        pushNavDetail(LibraryDetail.Artist(found.key), replaceArtistAlbum = fromNowPlaying)
    } else {
        Toast.makeText(context, strings.noArtistsFound, Toast.LENGTH_SHORT).show()
    }
}

internal fun SonoraAppState.openLocalAlbum(
    albumTitle: String,
    artistName: String? = null,
    albumKey: String? = null,
) {
    val fromNowPlaying = showNowPlaying
    pendingDropSongDetailAfterExpand = false
    showNowPlaying = false
    returnToNowPlayingOnDetailBack = false
    val byKey = albumKey?.let { k -> albums.firstOrNull { it.key == k } }
    val target = albumTitle.trim()
    val artist = artistName?.trim().orEmpty()
    val found = byKey
        ?: (if (target.isNotEmpty() && artist.isNotEmpty()) {
            albums.firstOrNull {
                it.title.equals(target, ignoreCase = true) &&
                    it.artist.equals(artist, ignoreCase = true)
            }
        } else null)
        ?: target.takeIf { it.isNotEmpty() }?.let { t ->
            albums.firstOrNull { it.title.equals(t, ignoreCase = true) }
                ?: albums.firstOrNull { it.title.contains(t, ignoreCase = true) }
        }
    if (found != null) {
        pushNavDetail(LibraryDetail.Album(found.key), replaceArtistAlbum = fromNowPlaying)
    } else {
        Toast.makeText(context, strings.noAlbumsFound, Toast.LENGTH_SHORT).show()
    }
}

internal fun SonoraAppState.openRemoteArtist(
    artistName: String,
    providerSlug: String = activeProvider.slug,
) {
    val target = artistName.trim()
    if (target.isEmpty() || providerSlug.isBlank()) return
    val fromNowPlaying = showNowPlaying
    pendingDropSongDetailAfterExpand = false
    showNowPlaying = false
    returnToNowPlayingOnDetailBack = false
    val cached = if (providerSlug == activeProvider.slug) {
        remoteSearchResults.artists.firstOrNull { it.name.equals(target, ignoreCase = true) }
            ?: remoteSearchResults.artists.firstOrNull { it.name.contains(target, ignoreCase = true) }
    } else null
    if (cached != null) {
        pushNavDetail(LibraryDetail.RemoteArtist(cached), replaceArtistAlbum = fromNowPlaying)
        return
    }
    resolvingDetailJob?.cancel()
    resolvingDetailJob = scope.launch {
        val primary = target.split(',', '&').firstOrNull()?.trim().orEmpty()
        val match = withContext(Dispatchers.IO) {
            fun pickArtist(list: List<RemoteArtist>, needle: String): RemoteArtist? =
                list.firstOrNull { it.name.equals(needle, ignoreCase = true) }
                    ?: list.firstOrNull { it.name.contains(needle, ignoreCase = true) }
                    ?: list.firstOrNull()
            val res = runCatching { searchProvider(dataDir, providerSlug, target) }.getOrNull()
            val firstTry = res?.artists?.let { pickArtist(it, target) }
            if (firstTry != null || primary.isEmpty() || primary.equals(target, ignoreCase = true)) {
                firstTry
            } else {
                val res2 = runCatching { searchProvider(dataDir, providerSlug, primary) }.getOrNull()
                res2?.artists?.let { pickArtist(it, primary) }
            }
        }
        if (match != null) {
            pushNavDetail(LibraryDetail.RemoteArtist(match), replaceArtistAlbum = fromNowPlaying)
        } else {
            Toast.makeText(context, strings.noArtistsFound, Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.openRemoteAlbum(
    albumTitle: String,
    artistName: String? = null,
    providerSlug: String = activeProvider.slug,
) {
    val target = albumTitle.trim()
    val artist = artistName?.trim().orEmpty()
    if (target.isEmpty() || providerSlug.isBlank()) return
    val fromNowPlaying = showNowPlaying
    pendingDropSongDetailAfterExpand = false
    showNowPlaying = false
    returnToNowPlayingOnDetailBack = false
    fun pickAlbum(list: List<RemoteAlbum>): RemoteAlbum? =
        (if (artist.isNotEmpty()) {
            list.firstOrNull {
                it.title.equals(target, ignoreCase = true) &&
                    it.artist.contains(artist, ignoreCase = true)
            }
        } else null)
            ?: list.firstOrNull { it.title.equals(target, ignoreCase = true) }
            ?: list.firstOrNull { it.title.contains(target, ignoreCase = true) }
            ?: list.firstOrNull()

    val cached = if (providerSlug == activeProvider.slug) {
        remoteSearchResults.albums.takeIf { it.isNotEmpty() }?.let(::pickAlbum)?.takeIf {
            it.title.equals(target, ignoreCase = true)
        }
    } else null
    if (cached != null) {
        pushNavDetail(LibraryDetail.RemoteAlbum(cached), replaceArtistAlbum = fromNowPlaying)
        return
    }
    resolvingDetailJob?.cancel()
    resolvingDetailJob = scope.launch {
        val query = if (artist.isNotEmpty()) "$target $artist" else target
        val match = withContext(Dispatchers.IO) {
            val res = runCatching { searchProvider(dataDir, providerSlug, query) }.getOrNull()
            res?.albums?.let(::pickAlbum)
        }
        if (match != null) {
            pushNavDetail(LibraryDetail.RemoteAlbum(match), replaceArtistAlbum = fromNowPlaying)
        } else {
            Toast.makeText(context, strings.noAlbumsFound, Toast.LENGTH_SHORT).show()
        }
    }
}


internal fun SonoraAppState.addRemoteTracksToPlaylist(
    playlist: RemotePlaylist,
    trackIds: List<String>,
) {
    val cleanIds = trackIds.filter { it.isNotBlank() }.distinct()
    if (cleanIds.isEmpty()) return
    val hiddenToClear = cleanIds.map { "${playlist.id}:$it" }.filter { it in hiddenPlaylistTrackKeys }.toSet()
    if (hiddenToClear.isNotEmpty()) {
        hiddenPlaylistTrackKeys = hiddenPlaylistTrackKeys - hiddenToClear
    }
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                addTracksToRemotePlaylist(dataDir, playlist.provider, playlist.id, cleanIds)
            }
        }
        res.onSuccess {
            showInfoToast(strings.addedToToast(playlist.title))
        }.onFailure { err ->
            if (hiddenToClear.isNotEmpty()) {
                hiddenPlaylistTrackKeys = hiddenPlaylistTrackKeys + hiddenToClear
            }
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.createRemotePlaylistAction(
    provider: String,
    title: String,
    initialTrackIds: List<String> = emptyList(),
) {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val createdId = createRemotePlaylist(dataDir, provider, trimmed)
                if (initialTrackIds.isNotEmpty()) {
                    addTracksToRemotePlaylist(dataDir, provider, createdId, initialTrackIds)
                }
                createdId
            }
        }
        res.onSuccess { createdId ->
            val created = RemotePlaylist(
                id = createdId,
                title = trimmed,
                subtitle = "",
                trackCount = initialTrackIds.size.toUInt(),
                artworkUrl = null,
                provider = provider,
            )
            if (activeProvider.slug == provider && remotePlaylists.none { it.id == createdId }) {
                remotePlaylists = listOf(created) + remotePlaylists
            }
            remoteRefreshNonce++
            showInfoToast(
                if (initialTrackIds.isNotEmpty()) {
                    strings.createdAndAddedToast(trimmed)
                } else {
                    strings.playlistCreatedToast
                },
            )
        }.onFailure { err ->
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.renameRemotePlaylistAction(
    playlist: RemotePlaylist,
    newTitle: String,
) {
    val trimmed = newTitle.trim()
    if (trimmed.isEmpty() || trimmed == playlist.title) return
    val oldTitle = playlist.title
    remotePlaylists = remotePlaylists.map {
        if (it.provider == playlist.provider && it.id == playlist.id) it.copy(title = trimmed) else it
    }
    detailStack = detailStack.map { entry ->
        if (entry is LibraryDetail.RemotePlaylist &&
            entry.playlist.provider == playlist.provider &&
            entry.playlist.id == playlist.id
        ) {
            LibraryDetail.RemotePlaylist(entry.playlist.copy(title = trimmed))
        } else {
            entry
        }
    }
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                renameRemotePlaylist(dataDir, playlist.provider, playlist.id, trimmed)
            }
        }
        res.onSuccess {
            showInfoToast(strings.playlistUpdatedToast)
        }.onFailure { err ->
            remotePlaylists = remotePlaylists.map {
                if (it.provider == playlist.provider && it.id == playlist.id) it.copy(title = oldTitle) else it
            }
            detailStack = detailStack.map { entry ->
                if (entry is LibraryDetail.RemotePlaylist &&
                    entry.playlist.provider == playlist.provider &&
                    entry.playlist.id == playlist.id
                ) {
                    LibraryDetail.RemotePlaylist(entry.playlist.copy(title = oldTitle))
                } else {
                    entry
                }
            }
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.deleteRemotePlaylistAction(playlist: RemotePlaylist) {
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                deleteRemotePlaylist(dataDir, playlist.provider, playlist.id)
            }
        }
        res.onSuccess {
            remotePlaylists = remotePlaylists.filterNot {
                it.provider == playlist.provider && it.id == playlist.id
            }
            detailStack = detailStack.filterNot {
                it is LibraryDetail.RemotePlaylist &&
                    it.playlist.provider == playlist.provider &&
                    it.playlist.id == playlist.id
            }
            if (remotePlaylistPinKey(playlist) in pinnedRemoteKeySet) {
                val (updated, _) = withContext(Dispatchers.IO) {
                    PinnedPlaylistsStore.toggleRemote(context, playlist)
                }
                pinnedRemotePlaylists = updated
            }
            showInfoToast(strings.playlistDeletedToast)
        }.onFailure { err ->
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.ensureRemotePlaylistVisibility(playlist: RemotePlaylist) {
    val key = "${playlist.provider}:${playlist.id}"
    if (key in remotePlaylistIsPublic) return
    scope.launch {
        val isPub = withContext(Dispatchers.IO) {
            runCatching {
                fetchRemotePlaylistIsPublic(dataDir, playlist.provider, playlist.id)
            }.getOrNull()
        }
        if (isPub != null) {
            remotePlaylistIsPublic = remotePlaylistIsPublic + (key to isPub)
        }
    }
}

internal fun SonoraAppState.toggleRemotePlaylistPublicAction(playlist: RemotePlaylist) {
    val key = "${playlist.provider}:${playlist.id}"
    val wasPublic = remotePlaylistIsPublic[key] ?: false
    val targetPublic = !wasPublic
    remotePlaylistIsPublic = remotePlaylistIsPublic + (key to targetPublic)
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                setRemotePlaylistPublic(dataDir, playlist.provider, playlist.id, targetPublic)
            }
        }
        res.onSuccess {
            showInfoToast(if (targetPublic) strings.playlistPublicToast else strings.playlistPrivateToast)
        }.onFailure { err ->
            remotePlaylistIsPublic = remotePlaylistIsPublic + (key to wasPublic)
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.toggleRemoteAlbumFavorite(album: RemoteAlbum) {
    if (album.provider !in FAVORITE_PROVIDERS || album.id.isBlank()) return
    if (album.provider == "youtube" && providerSessions["youtube"]?.isGuest == true) return
    val key = "${album.provider}:${album.id}"
    val wasLiked = key in favoriteAlbumKeys
    val prevAlbums = favoriteRemoteAlbums
    favoriteAlbumKeys = if (wasLiked) favoriteAlbumKeys - key else favoriteAlbumKeys + key
    favoriteRemoteAlbums = if (wasLiked) {
        favoriteRemoteAlbums.filterNot { it.provider == album.provider && it.id == album.id }
    } else if (favoriteRemoteAlbums.none { it.provider == album.provider && it.id == album.id }) {
        listOf(album) + favoriteRemoteAlbums
    } else {
        favoriteRemoteAlbums
    }
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                setProviderAlbumFavorite(dataDir, album.provider, album.id, !wasLiked)
            }
        }
        res.onSuccess {
            showInfoToast(
                if (!wasLiked) strings.albumAddedToFavoritesToast else strings.albumRemovedFromFavoritesToast,
            )
        }.onFailure { err ->
            favoriteAlbumKeys = if (wasLiked) favoriteAlbumKeys + key else favoriteAlbumKeys - key
            favoriteRemoteAlbums = prevAlbums
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.copyTextToClipboard(
    text: String,
    toastMessage: String = strings.linkCopiedToast,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Sonora", text))
    showInfoToast(toastMessage)
}

internal fun SonoraAppState.shareUrlViaSheet(url: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching {
        context.startActivity(Intent.createChooser(send, strings.shareAction))
    }
}


internal fun SonoraAppState.openExternalMediaLink(rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return
    val parsedInitial = parseMediaLink(trimmed)
    if (parsedInitial == null) {
        Toast.makeText(context, strings.linkNotSupportedToast, Toast.LENGTH_SHORT).show()
        return
    }
    showInfoToast(strings.linkOpeningToast)
    scope.launch {
        val parsed = if (parsedInitial.kind == "short") {
            withContext(Dispatchers.IO) { followShortLink(trimmed) }
        } else {
            parsedInitial
        }
        if (parsed == null) {
            Toast.makeText(context, strings.linkResolveFailed, Toast.LENGTH_SHORT).show()
            return@launch
        }
        if (parsed.provider == "sonora") {
            val resolved = withContext(Dispatchers.IO) {
                runCatching { resolveSonoRsLink(parsed.originalUrl) }.getOrNull()
            }
            if (resolved == null) {
                Toast.makeText(context, strings.linkResolveFailed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val preferred = resolved.providerLinks.firstOrNull {
                it.provider == activeProvider.slug && it.provider in signedInProviders
            } ?: resolved.providerLinks.firstOrNull { it.provider in signedInProviders }
            if (preferred != null) {
                openResolvedMediaTarget(
                    provider = preferred.provider,
                    kind = resolved.kind,
                    id = preferred.id,
                    title = resolved.title,
                    artist = resolved.artist,
                )
            } else if (activeProvider != MusicProviderOption.Offline && activeProvider.slug in signedInProviders) {
                val query = listOf(resolved.title, resolved.artist).filter { it.isNotBlank() }.joinToString(" ")
                when (resolved.kind) {
                    "album" -> openRemoteAlbum(resolved.title, resolved.artist, activeProvider.slug)
                    "artist" -> openRemoteArtist(resolved.title.ifBlank { resolved.artist }, activeProvider.slug)
                    else -> {
                        val hit = withContext(Dispatchers.IO) {
                            runCatching { searchProvider(dataDir, activeProvider.slug, query) }
                                .getOrNull()?.tracks?.firstOrNull()
                        }
                        if (hit != null) {
                            showNowPlaying = false
                            showSettings = false
                            showAccountScreen = false
                            playRemoteTrack(listOf(hit), 0)
                        } else {
                            Toast.makeText(context, strings.remoteNoSearchResults, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } else {
                Toast.makeText(context, strings.linkNeedsSignInToast, Toast.LENGTH_SHORT).show()
            }
            return@launch
        }
        if (parsed.provider !in signedInProviders) {
            Toast.makeText(context, strings.linkNeedsSignInToast, Toast.LENGTH_SHORT).show()
            return@launch
        }
        openResolvedMediaTarget(
            provider = parsed.provider,
            kind = parsed.kind,
            id = parsed.id,
            title = "",
            artist = "",
        )
    }
}

private suspend fun SonoraAppState.openResolvedMediaTarget(
    provider: String,
    kind: String,
    id: String,
    title: String,
    artist: String,
) {
    showNowPlaying = false
    showSettings = false
    showAccountScreen = false
    showEqualizer = false
    showDownloadsManager = false
    showRadioOverlay = false
    when (kind) {
        "album" -> {
            detailStack = detailStack + LibraryDetail.RemoteAlbum(
                RemoteAlbum(
                    id = id,
                    title = title.ifBlank { strings.albumDetailTitle },
                    artist = artist,
                    year = null,
                    artworkUrl = null,
                    provider = provider,
                    releaseType = "",
                ),
            )
        }
        "playlist" -> {
            detailStack = detailStack + LibraryDetail.RemotePlaylist(
                RemotePlaylist(
                    id = id,
                    title = title.ifBlank { strings.playlistDetailTitle },
                    subtitle = "",
                    trackCount = 0u,
                    artworkUrl = null,
                    provider = provider,
                ),
            )
        }
        "artist" -> {
            detailStack = detailStack + LibraryDetail.RemoteArtist(
                RemoteArtist(
                    id = id,
                    name = title.ifBlank { strings.artistDetailTitle },
                    subtitle = "",
                    artworkUrl = null,
                    provider = provider,
                ),
            )
        }
        "track" -> {
            val foundTrack = if (title.isNotBlank()) {
                RemoteTrack(
                    id = id,
                    title = title,
                    artist = artist,
                    album = "",
                    durationMs = 0uL,
                    artworkUrl = null,
                    provider = provider,
                    explicit = false,
                )
            } else {
                withContext(Dispatchers.IO) {
                    val res = runCatching { searchProvider(dataDir, provider, id) }.getOrNull()
                    res?.tracks?.firstOrNull { it.id == id }
                } ?: RemoteTrack(
                    id = id,
                    title = id,
                    artist = MusicProviderOption.fromSlug(provider).label(strings),
                    album = "",
                    durationMs = 0uL,
                    artworkUrl = null,
                    provider = provider,
                    explicit = false,
                )
            }
            playRemoteTrack(listOf(foundTrack), 0)
        }
        else -> {
            Toast.makeText(context, strings.linkNotSupportedToast, Toast.LENGTH_SHORT).show()
        }
    }
}
