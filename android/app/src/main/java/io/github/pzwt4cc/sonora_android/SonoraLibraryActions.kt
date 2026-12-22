package io.github.pzwt4cc.sonora_android

import android.app.RecoverableSecurityException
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
import uniffi.sonora_ffi.createRadioStation
import uniffi.sonora_ffi.deleteProviderSession
import uniffi.sonora_ffi.deleteRadioStation as ffiDeleteRadioStation
import uniffi.sonora_ffi.deleteServerSmartPlaylist
import uniffi.sonora_ffi.fetchProviderFavoriteIds
import uniffi.sonora_ffi.fetchProviderPlaylistTracks
import uniffi.sonora_ffi.getPlaylists
import uniffi.sonora_ffi.getSignedInProviders
import uniffi.sonora_ffi.removeProviderAccount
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
        cachedAvailableUpdate(context, appVersion, channel = channel)?.let { updateStatus = it }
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

internal fun SonoraAppState.showLikeBanner(
    track: RemoteTrack,
    destinationName: String,
    addedToStandardLikes: Boolean,
    alreadyPresent: Boolean = false,
) {
    likeToastSeq += 1L
    likeToast = LikeToastState(
        id = likeToastSeq,
        track = track,
        destinationName = destinationName,
        addedToStandardLikes = addedToStandardLikes,
        alreadyPresent = alreadyPresent,
    )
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

internal fun SonoraAppState.applyDefaultLikeDestination(
    track: RemoteTrack,
    wasAddedToStandardLikes: Boolean,
    chosen: RemotePlaylist?,
) {
    val slug = activeProvider.slug
    val nextDest = chosen?.let { it.id to it.title }
    defaultLikePlaylist = nextDest
    SonoraPrefs.setDefaultLikePlaylist(context, slug, chosen?.id, chosen?.title)
    likeDestDialogTrack = null
    val key = favoriteTrackKey(track.provider, track.id)
    scope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                if (chosen != null) {
                    addTrackToRemotePlaylist(dataDir, track.provider, chosen.id, track.id)
                    if (wasAddedToStandardLikes) {
                        runCatching { setProviderTrackFavorite(dataDir, track.provider, track.id, false) }
                    }
                    runCatching { fetchProviderPlaylistTracks(dataDir, track.provider, chosen.id).map { it.id } }
                        .getOrNull()
                } else {
                    if (!wasAddedToStandardLikes) {
                        setProviderTrackFavorite(dataDir, track.provider, track.id, true)
                    }
                    runCatching { fetchProviderFavoriteIds(dataDir, track.provider) }.getOrNull()
                }
            }
        }
        res.onSuccess { updatedIds ->
            if (chosen != null && wasAddedToStandardLikes &&
                (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
                activeProvider.slug == track.provider
            ) {
                remoteLibraryTracks = remoteLibraryTracks.filterNot {
                    it.id == track.id && it.provider == track.provider
                }
            } else if (chosen == null && !wasAddedToStandardLikes &&
                (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
                activeProvider.slug == track.provider &&
                remoteLibraryTracks.none { it.id == track.id && it.provider == track.provider }
            ) {
                remoteLibraryTracks = listOf(track) + remoteLibraryTracks
            }
            if (updatedIds != null) {
                favoriteTrackKeys = updatedIds.mapTo(HashSet()) { favoriteTrackKey(track.provider, it) } + key
            } else {
                favoriteTrackKeys = favoriteTrackKeys + key
            }
            showLikeBanner(
                track = track,
                destinationName = chosen?.title ?: s2.likedSongsDefault,
                addedToStandardLikes = chosen == null,
            )
        }.onFailure { err ->
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun SonoraAppState.toggleRemoteFavorite(track: RemoteTrack) {
    if (track.provider !in FAVORITE_PROVIDERS) return
    if (track.provider == "youtube" && providerSessions["youtube"]?.isGuest == true) return
    val key = favoriteTrackKey(track.provider, track.id)
    val wasLiked = key in favoriteTrackKeys
    val activeDest = defaultLikePlaylist?.takeIf { activeProvider.slug == track.provider }
    if (!wasLiked) {
        if (activeDest == null &&
            pendingFavoriteRemoval?.track?.let { it.provider == track.provider && it.id == track.id } == true
        ) {
            undoPendingFavoriteRemoval()
            showLikeBanner(
                track = track,
                destinationName = s2.likedSongsDefault,
                addedToStandardLikes = true,
            )
            return
        }
        favoriteTrackKeys = favoriteTrackKeys + key
        if (activeDest == null) {
            val addedToLibrary = (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
                activeProvider.slug == track.provider &&
                remoteLibraryTracks.none { it.id == track.id && it.provider == track.provider }
            if (addedToLibrary) {
                remoteLibraryTracks = listOf(track) + remoteLibraryTracks
            }
            showLikeBanner(
                track = track,
                destinationName = s2.likedSongsDefault,
                addedToStandardLikes = true,
            )
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        setProviderTrackFavorite(dataDir, track.provider, track.id, true)
                    }
                }
                res.onFailure { err ->
                    favoriteTrackKeys = favoriteTrackKeys - key
                    if (likeToast?.track?.id == track.id && likeToast?.track?.provider == track.provider) {
                        likeToast = null
                    }
                    if (addedToLibrary) {
                        remoteLibraryTracks = remoteLibraryTracks.filterNot {
                            it.id == track.id && it.provider == track.provider
                        }
                    }
                    Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            showLikeBanner(
                track = track,
                destinationName = activeDest.second,
                addedToStandardLikes = false,
            )
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        addTrackToRemotePlaylist(dataDir, track.provider, activeDest.first, track.id)
                    }
                }
                res.onFailure { err ->
                    favoriteTrackKeys = favoriteTrackKeys - key
                    if (likeToast?.track?.id == track.id && likeToast?.track?.provider == track.provider) {
                        likeToast = null
                    }
                    Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
                }
            }
        }
    } else if (activeDest != null) {
        showLikeBanner(
            track = track,
            destinationName = activeDest.second,
            addedToStandardLikes = false,
            alreadyPresent = true,
        )
    } else {
        likeToast = null
        favoriteTrackKeys = favoriteTrackKeys - key
        val idx = if ((track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") && activeProvider.slug == track.provider) {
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
                commitFavoriteRemoval(previousPending, restoreOnFailure = false)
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

internal fun SonoraAppState.openLocalArtist(artistName: String) {
    val target = artistName.trim()
    if (target.isEmpty()) return
    val found = artists.firstOrNull { it.name.equals(target, ignoreCase = true) }
        ?: artists.firstOrNull { it.name.contains(target, ignoreCase = true) }
    if (found != null) {
        detailStack = detailStack + LibraryDetail.Artist(found.key)
    } else {
        Toast.makeText(context, strings.noArtistsFound, Toast.LENGTH_SHORT).show()
    }
}

internal fun SonoraAppState.openLocalAlbum(
    albumTitle: String,
    artistName: String? = null,
    albumKey: String? = null,
) {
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
        detailStack = detailStack + LibraryDetail.Album(found.key)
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
    val cached = if (providerSlug == activeProvider.slug) {
        remoteSearchResults.artists.firstOrNull { it.name.equals(target, ignoreCase = true) }
            ?: remoteSearchResults.artists.firstOrNull { it.name.contains(target, ignoreCase = true) }
    } else null
    if (cached != null) {
        detailStack = detailStack + LibraryDetail.RemoteArtist(cached)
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
            detailStack = detailStack + LibraryDetail.RemoteArtist(match)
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
        detailStack = detailStack + LibraryDetail.RemoteAlbum(cached)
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
            detailStack = detailStack + LibraryDetail.RemoteAlbum(match)
        } else {
            Toast.makeText(context, strings.noAlbumsFound, Toast.LENGTH_SHORT).show()
        }
    }
}
