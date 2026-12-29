package io.github.pzwt4cc.sonora_android

import io.github.pzwt4cc.sonora_android.ui.LibraryDetail
import io.github.pzwt4cc.sonora_android.ui.NowPlayingTab
import android.content.ComponentName
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import io.github.pzwt4cc.sonora_android.data.AppLogger
import io.github.pzwt4cc.sonora_android.data.AppUpdateStatus
import io.github.pzwt4cc.sonora_android.data.LocalMusicScanner
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.data.PinnedPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.PlayHistoryEntry
import io.github.pzwt4cc.sonora_android.data.PlayHistoryStore
import io.github.pzwt4cc.sonora_android.data.RadioStationItem
import io.github.pzwt4cc.sonora_android.data.RadioStationsStore
import io.github.pzwt4cc.sonora_android.data.SearchHistoryStore
import io.github.pzwt4cc.sonora_android.data.SmartPlaylist
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.player.AudioRouteMonitor
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import io.github.pzwt4cc.sonora_android.player.RemoteTransportDelegate
import io.github.pzwt4cc.sonora_android.player.SonoraMediaCache
import io.github.pzwt4cc.sonora_android.ui.FAVORITE_PROVIDERS
import io.github.pzwt4cc.sonora_android.ui.LIBRARY_IS_FAVORITES_PROVIDERS
import io.github.pzwt4cc.sonora_android.ui.MainSection
import io.github.pzwt4cc.sonora_android.ui.RADIO_PROVIDERS
import io.github.pzwt4cc.sonora_android.ui.RemoteSearchTab
import io.github.pzwt4cc.sonora_android.ui.SonoraPrefs
import io.github.pzwt4cc.sonora_android.ui.SonoraThemeState
import io.github.pzwt4cc.sonora_android.ui.extractCoverTint
import io.github.pzwt4cc.sonora_android.ui.favoriteTrackKey
import io.github.pzwt4cc.sonora_android.ui.formatSonoraError
import io.github.pzwt4cc.sonora_android.ui.lerpPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemoteGenreSection
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteSearchResults
import uniffi.sonora_ffi.ScrobbleTrackInput
import uniffi.sonora_ffi.checkStorage
import uniffi.sonora_ffi.eqGetState
import uniffi.sonora_ffi.eqSetNormalisation
import uniffi.sonora_ffi.eqSetTrackLoudness
import uniffi.sonora_ffi.fetchProviderFavoriteAlbums
import uniffi.sonora_ffi.fetchProviderFavoriteIds
import uniffi.sonora_ffi.fetchProviderGenres
import uniffi.sonora_ffi.fetchProviderHome
import uniffi.sonora_ffi.fetchProviderLibrary
import uniffi.sonora_ffi.fetchProviderPlaylistTracks
import uniffi.sonora_ffi.fetchProviderPlaylists
import uniffi.sonora_ffi.fetchRadioStations
import uniffi.sonora_ffi.fetchServerSmartPlaylists
import uniffi.sonora_ffi.fetchSponsorblockSegments
import uniffi.sonora_ffi.fetchUpNextTracks
import uniffi.sonora_ffi.getPlaylists
import uniffi.sonora_ffi.ProviderSessionSummary
import uniffi.sonora_ffi.getSignedInProviders
import uniffi.sonora_ffi.refreshProviderProfile
import uniffi.sonora_ffi.reportYoutubePlay
import uniffi.sonora_ffi.scrobbleFlushBacklog
import uniffi.sonora_ffi.scrobbleNowPlaying
import uniffi.sonora_ffi.scrobbleStopped
import uniffi.sonora_ffi.scrobbleSubmitPlay
import uniffi.sonora_ffi.searchProvider

@Composable
internal fun SonoraAppEffects(
    state: SonoraAppState,
    onSystemBarStyleChange: (Boolean) -> Unit,
) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir

    LaunchedEffect(state.resolvedPalette) {
        val resolvedPalette = state.resolvedPalette
        if (state.lastSystemBarDark != resolvedPalette.isDark) {
            state.lastSystemBarDark = resolvedPalette.isDark
            onSystemBarStyleChange(resolvedPalette.isDark)
        }
        val modeKey = state.themeModeKey
        val modeChanged = state.lastThemeModeKey != modeKey
        state.lastThemeModeKey = modeKey
        val from = SonoraThemeState.palette
        if (from == resolvedPalette) return@LaunchedEffect
        // Adaptive cover tint changes update in one pass to avoid root MaterialTheme
        // recompositions across 320ms while the user is scrolling.
        if (!modeChanged || from.isDark != resolvedPalette.isDark) {
            SonoraThemeState.update(resolvedPalette)
            return@LaunchedEffect
        }
        val progress = Animatable(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 320,
                easing = Easing { t ->
                    val inv = 1f - t
                    1f - inv * inv * inv
                },
            ),
        ) {
            SonoraThemeState.update(lerpPalette(from, resolvedPalette, value))
        }
        SonoraThemeState.update(resolvedPalette)
    }

    LaunchedEffect(state.settings.lyricsEnabled) {
        if (!state.settings.lyricsEnabled && state.nowPlayingTab == NowPlayingTab.Lyrics) {
            state.nowPlayingTab = NowPlayingTab.Artwork
        }
    }

    LaunchedEffect(state.settings.gaplessPlayback) {
        PlaybackService.setGaplessPlayback(state.settings.gaplessPlayback)
    }

    LaunchedEffect(state.settings.appLanguage) {
        PlaybackService.notifyLanguageChanged(context)
    }

    LaunchedEffect(context, state.searchHistoryScope) {
        val historyScope = state.searchHistoryScope
        val loaded = withContext(Dispatchers.IO) {
            SearchHistoryStore.load(context, historyScope)
        }
        if (state.searchHistoryScope == historyScope) {
            state.searchHistory = loaded
        }
    }

    LaunchedEffect(
        state.activeDetail,
        state.mainSection,
        state.selectedTab,
        state.isRemoteMode,
        state.searchExpanded,
    ) {
        if (state.hasTrackSelection) {
            state.clearTrackSelection()
        }
    }

    LaunchedEffect(state.activeDetail) {
        state.activeRemoteDetailTracks = emptyList()
    }

    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            OfflineDownloadsStore.ensureLoaded(context)
            listOf(
                SmartPlaylistsStore.load(context),
                PlayHistoryStore.load(context),
                PinnedPlaylistsStore.loadRemote(context),
                PinnedPlaylistsStore.loadRemoteAlbums(context),
                PinnedPlaylistsStore.loadLocalIds(context),
                PinnedPlaylistsStore.loadLocalAlbumKeys(context),
            )
        }
        @Suppress("UNCHECKED_CAST")
        state.smartPlaylists = loaded[0] as List<SmartPlaylist>
        @Suppress("UNCHECKED_CAST")
        val loadedHistory = loaded[1] as List<PlayHistoryEntry>
        if (!state.playHistoryLoaded) {
            state.syncedPlayHistoryRef = loadedHistory
            state.playHistory = loadedHistory
            state.playHistoryLoaded = true
        }
        @Suppress("UNCHECKED_CAST")
        state.pinnedRemotePlaylists = loaded[2] as List<RemotePlaylist>
        @Suppress("UNCHECKED_CAST")
        state.pinnedRemoteAlbums = loaded[3] as List<RemoteAlbum>
        @Suppress("UNCHECKED_CAST")
        state.pinnedLocalIds = loaded[4] as List<String>
        @Suppress("UNCHECKED_CAST")
        state.pinnedLocalAlbumKeys = loaded[5] as List<String>
    }

    LaunchedEffect(state.settings.keepTracks, state.settings.cacheGb) {
        withContext(Dispatchers.IO) {
            SonoraMediaCache.configure(state.settings.keepTracks, state.settings.cacheGb)
        }
    }

    LaunchedEffect(state.cacheRevision, state.settings.keepTracks, state.settings.cacheGb) {
        state.cachedTrackKeys = if (state.settings.keepTracks) {
            withContext(Dispatchers.IO) {
                SonoraMediaCache.cachedTrackKeys(context, state.settings.cacheGb)
            }
        } else {
            emptySet()
        }
    }

    LaunchedEffect(
        state.nowPlaying?.artworkUri,
        state.settings.adaptiveTheme,
        state.settings.dynamicAccent,
        state.settings.ambientBackdrop,
    ) {
        val uri = state.nowPlaying?.artworkUri
        if (uri == null || (!state.settings.adaptiveTheme && !state.settings.dynamicAccent && !state.settings.ambientBackdrop)) {
            state.activeCoverTint = null
            return@LaunchedEffect
        }
        state.activeCoverTint = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .size(128)
                    .allowHardware(false)
                    .build()
                val result = Coil.imageLoader(context).execute(request) as? SuccessResult
                val bitmap = (result?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                extractCoverTint(bitmap)
            }.getOrNull()
        }
    }

    LaunchedEffect(state.settings.onboardingCompleted) {
        if (state.settings.onboardingCompleted && !SonoraPrefs.hasPromptedPermissions(context)) {
            state.requestAllPlayerPermissionsNow()
        }
    }

    LaunchedEffect(state.incomingDeepLinkUrl, state.providersLoaded, state.settings.onboardingCompleted) {
        val pendingUrl = state.incomingDeepLinkUrl
        if (!pendingUrl.isNullOrBlank() && state.providersLoaded && state.settings.onboardingCompleted) {
            state.incomingDeepLinkUrl = null
            state.openExternalMediaLink(pendingUrl)
        }
    }

    LaunchedEffect(dataDir) {
        AudioRouteMonitor.ensureStarted(context, dataDir)
        val loaded = withContext(Dispatchers.IO) {
            runCatching { checkStorage(dataDir) }
            runCatching { eqSetNormalisation(dataDir, state.settings.normalizeLoudness) }
            val pl = runCatching { getPlaylists(dataDir) }.getOrDefault(emptyList())
            val sessions = runCatching {
                getSignedInProviders(dataDir).associateBy { it.provider }
            }.getOrDefault(emptyMap())
            val eqOn = runCatching { eqGetState(dataDir).enabled }.getOrDefault(false)
            Triple(pl, sessions, eqOn)
        }
        state.playlists = loaded.first
        state.providerSessions = loaded.second
        state.signedInProviders = loaded.second.keys
        state.providersLoaded = true
        state.eqEnabled = loaded.third
    }

    LaunchedEffect(dataDir, state.activeProvider.slug, state.isOnlineAuthorized, state.isLocalFallback, state.remoteRefreshNonce) {
        val slug = state.activeProvider.slug
        if (!state.isOnlineAuthorized || slug != "youtube") return@LaunchedEffect
        val cur = state.providerSessions[slug]
        if (cur?.isGuest == true) return@LaunchedEffect
        if (cur != null && !cur.avatarUrl.isNullOrBlank() && !cur.accountDetail.isNullOrBlank()) return@LaunchedEffect
        val updated = withContext(Dispatchers.IO) {
            runCatching { refreshProviderProfile(dataDir, slug) }.getOrNull()
        }
        if (updated != null) {
            state.providerSessions = state.providerSessions + (slug to updated)
        }
    }

    LaunchedEffect(state.routeAppliedSnapshot) {
        state.routeAppliedSnapshot?.let { state.eqEnabled = it.enabled }
    }

    LaunchedEffect(state.settings.onboardingCompleted) {
        if (state.settings.onboardingCompleted && state.settings.autoCheckUpdates && state.updateStatus is AppUpdateStatus.Idle) {
            state.checkForUpdates(force = false)
        }
    }

    LaunchedEffect(state.pendingFavoriteRemoval?.id) {
        val current = state.pendingFavoriteRemoval ?: return@LaunchedEffect
        delay(4_500L)
        if (state.pendingFavoriteRemoval?.id == current.id) {
            state.pendingFavoriteRemoval = null
            state.commitFavoriteRemoval(current, restoreOnFailure = true)
        }
    }

    LaunchedEffect(state.infoToast?.id) {
        val current = state.infoToast ?: return@LaunchedEffect
        delay(3_500L)
        if (state.infoToast?.id == current.id) {
            state.infoToast = null
        }
    }

    LaunchedEffect(state.isYoutubeGuest, state.mainSection) {
        if (!state.isYoutubeGuest) {
            state.youtubeGuestLibraryNoticeShown = false
            state.showYoutubeGuestLibraryModal = false
        } else if (state.mainSection == MainSection.Library) {
            if (!SonoraPrefs.isYoutubeGuestModalShown(context)) {
                SonoraPrefs.setYoutubeGuestModalShown(context, true)
                state.youtubeGuestLibraryNoticeShown = true
                state.showYoutubeGuestLibraryModal = true
            } else if (!state.youtubeGuestLibraryNoticeShown) {
                state.youtubeGuestLibraryNoticeShown = true
                state.showInfoToast(state.s5.youtubeGuestLibraryNotice)
            }
        }
    }

    LaunchedEffect(state.activeProvider.slug, state.isOnlineAuthorized) {
        state.pendingFavoriteRemoval?.let { pending ->
            state.pendingFavoriteRemoval = null
            scope.launch { state.commitFavoriteRemoval(pending, restoreOnFailure = false) }
        }
        state.favoriteTrackKeys = emptySet()
        state.favoriteAlbumKeys = emptySet()
        state.favoriteRemoteAlbums = emptyList()
        state.remotePlaylistIsPublic = emptyMap()
        state.favoritesLoaded = false
        state.remoteLibraryTracks = emptyList()
        state.remotePlaylists = emptyList()
        state.remoteGenres = emptyList()
        state.remoteHomeSections = emptyList()
        state.serverSmartPlaylists = emptyList()
        state.serverSmartSupported = false
        state.remoteSearchResults = RemoteSearchResults(emptyList(), emptyList(), emptyList(), emptyList())
        state.remoteSearchTab = RemoteSearchTab.Tracks
        state.showLocalInRemote = false
        state.remoteError = null
        if (!state.isOnlineAuthorized) {
            state.remoteLoading = false
            state.remotePlaylistsLoading = false
            state.remoteSearching = false
        }
    }

    LaunchedEffect(state.isRemoteMode) {
        state.searchQuery = ""
        state.searchExpanded = false
        if (state.isRemoteMode) {
            state.detailStack = emptyList()
        } else {
            state.showLocalInRemote = false
        }
    }

    LaunchedEffect(state.activeProvider.slug, state.settings.offlineMode) {
        state.isLocalFallback = state.isOnlineAuthorized && !state.settings.offlineMode && !state.isNetworkOnline
    }

    LaunchedEffect(state.isOnlineAuthorized, state.isNetworkOnline, state.settings.offlineMode) {
        if (!state.isOnlineAuthorized || state.settings.offlineMode) {
            state.isLocalFallback = false
        } else if (!state.isNetworkOnline) {
            state.isLocalFallback = true
        }
    }

    LaunchedEffect(state.showingOnlineLibrary) {
        if (!state.showingOnlineLibrary) {
            state.remoteLoading = false
            state.remotePlaylistsLoading = false
            state.remoteSearching = false
            state.remoteError = null
        }
    }

    LaunchedEffect(dataDir, state.activeProvider.slug, state.showingOnlineLibrary, state.remoteRefreshNonce) {
        if (!state.showingOnlineLibrary) return@LaunchedEffect
        val providerSlug = state.activeProvider.slug
        state.remoteLoading = true
        state.remotePlaylistsLoading = true
        state.remoteError = null
        val libDeferred = scope.async(Dispatchers.IO) {
            runCatching { fetchProviderLibrary(dataDir, providerSlug) }
        }
        val playlistsDeferred = scope.async(Dispatchers.IO) {
            runCatching { fetchProviderPlaylists(dataDir, providerSlug) }
        }
        val favIdsDeferred = if (state.isYoutubeGuest) {
            null
        } else if (providerSlug in FAVORITE_PROVIDERS && providerSlug !in LIBRARY_IS_FAVORITES_PROVIDERS) {
            scope.async(Dispatchers.IO) {
                runCatching { fetchProviderFavoriteIds(dataDir, providerSlug) }
            }
        } else {
            null
        }
        val favAlbumIdsDeferred = if (state.isYoutubeGuest || providerSlug !in FAVORITE_PROVIDERS) {
            null
        } else {
            scope.async(Dispatchers.IO) {
                runCatching { fetchProviderFavoriteAlbums(dataDir, providerSlug) }
            }
        }
        val libResult = try {
            withTimeoutOrNull(12_000L) { libDeferred.await() }
        } catch (ce: CancellationException) {
            libDeferred.cancel()
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            throw ce
        }
        if (libResult == null) {
            libDeferred.cancel()
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            state.remoteLoading = false
            state.remotePlaylistsLoading = false
            if (!state.settings.offlineMode) {
                state.isLocalFallback = true
            } else {
                state.remoteError = state.strings.remoteLoading
            }
            return@LaunchedEffect
        }
        val libFailure = libResult.exceptionOrNull()
        if (libFailure != null) {
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            val msg = formatSonoraError(libFailure, state.strings)
            state.remoteLoading = false
            state.remotePlaylistsLoading = false
            if (!state.settings.offlineMode && isRemoteConnectivityFailure(libFailure)) {
                if (state.remoteLibraryTracks.isNotEmpty()) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                state.isLocalFallback = true
            } else {
                state.remoteError = msg
                if (state.remoteLibraryTracks.isNotEmpty()) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
            return@LaunchedEffect
        }
        val fetchedTracks = libResult.getOrDefault(emptyList())
        state.remoteLibraryTracks = fetchedTracks
        if (providerSlug in LIBRARY_IS_FAVORITES_PROVIDERS) {
            state.favoriteTrackKeys = fetchedTracks.mapTo(HashSet()) { favoriteTrackKey(it.provider, it.id) }
            state.favoritesLoaded = true
        }
        state.remoteLoading = false
        val playlistsResult = try {
            withTimeoutOrNull(8_000L) { playlistsDeferred.await() }
        } catch (ce: CancellationException) {
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            throw ce
        }
        if (playlistsResult == null) {
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            state.remotePlaylistsLoading = false
            if (fetchedTracks.isEmpty() && !state.settings.offlineMode) {
                state.isLocalFallback = true
            }
            return@LaunchedEffect
        }
        playlistsResult.onSuccess { fetchedPlaylists ->
            state.remotePlaylists = fetchedPlaylists
        }.onFailure { err ->
            if (fetchedTracks.isEmpty() && !state.settings.offlineMode && isRemoteConnectivityFailure(err)) {
                state.isLocalFallback = true
            }
        }
        state.remotePlaylistsLoading = false
        if (favIdsDeferred != null) {
            val favResult = try {
                withTimeoutOrNull(8_000L) { favIdsDeferred.await() }
            } catch (ce: CancellationException) {
                favIdsDeferred.cancel()
                throw ce
            }
            if (favResult == null) {
                favIdsDeferred.cancel()
            } else {
                favResult.onSuccess { ids ->
                    val favSet = ids.mapTo(HashSet()) { favoriteTrackKey(providerSlug, it) }
                    state.favoriteTrackKeys = favSet
                    state.favoritesLoaded = true
                    if (providerSlug == "youtube" && ids.isNotEmpty()) {
                        state.remoteLibraryTracks = state.remoteLibraryTracks.filter {
                            favoriteTrackKey(it.provider, it.id) in favSet
                        }
                    }
                }
            }
        }
        if (favAlbumIdsDeferred != null) {
            val favAlbumResult = try {
                withTimeoutOrNull(8_000L) { favAlbumIdsDeferred.await() }
            } catch (ce: CancellationException) {
                favAlbumIdsDeferred.cancel()
                throw ce
            }
            if (favAlbumResult == null) {
                favAlbumIdsDeferred.cancel()
            } else {
                favAlbumResult.onSuccess { albums ->
                    state.favoriteRemoteAlbums = albums
                    state.favoriteAlbumKeys = albums.mapTo(HashSet()) { "$providerSlug:${it.id}" }
                }
            }
        }
    }

    LaunchedEffect(
        dataDir,
        state.activeProvider.slug,
        state.showingOnlineLibrary,
        state.viewingLocalLibrary,
        state.searchQuery,
        state.remoteSearchNonce,
    ) {
        if (!state.showingOnlineLibrary || state.viewingLocalLibrary) {
            state.remoteSearching = false
            return@LaunchedEffect
        }
        val trimmed = state.searchQuery.trim()
        if (trimmed.isEmpty()) {
            state.remoteSearchResults = RemoteSearchResults(emptyList(), emptyList(), emptyList(), emptyList())
            state.remoteSearchTab = RemoteSearchTab.Tracks
            state.remoteSearching = false
            return@LaunchedEffect
        }
        delay(400L)
        state.remoteSearching = true
        state.remoteError = null
        val result = withContext(Dispatchers.IO) {
            runCatching { searchProvider(dataDir, state.activeProvider.slug, trimmed) }
        }
        result.onSuccess { fetched ->
            state.remoteSearchResults = fetched
        }.onFailure { err ->
            val msg = formatSonoraError(err, state.strings)
            state.remoteError = msg
            val hasResults = state.remoteSearchResults.tracks.isNotEmpty() ||
                state.remoteSearchResults.albums.isNotEmpty() ||
                state.remoteSearchResults.artists.isNotEmpty() ||
                state.remoteSearchResults.playlists.isNotEmpty()
            if (hasResults) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
        state.remoteSearching = false
    }

    LaunchedEffect(context, dataDir, state.signedInProviders, state.canUseNetwork, state.radioRefreshNonce) {
        val custom = withContext(Dispatchers.IO) {
            RadioStationsStore.load(context)
        }
        val server = if ("subsonic" in state.signedInProviders && state.canUseNetwork) {
            withContext(Dispatchers.IO) {
                runCatching { fetchRadioStations(dataDir, "subsonic") }
                    .getOrDefault(emptyList())
                    .map { rec ->
                        RadioStationItem(
                            id = rec.id,
                            name = rec.name,
                            streamUrl = rec.streamUrl,
                            homepageUrl = rec.homepageUrl,
                            isServerStation = true,
                        )
                    }
            }
        } else {
            emptyList()
        }
        state.radioStations = custom + server
    }

    LaunchedEffect(dataDir, state.activeProvider.slug, state.showingOnlineLibrary, state.remoteRefreshNonce) {
        val slug = state.activeProvider.slug
        if (!state.showingOnlineLibrary || slug !in setOf("tidal", "soundcloud", "youtube")) {
            state.remoteGenres = emptyList()
            state.remoteHomeSections = emptyList()
            return@LaunchedEffect
        }
        val (genres, homeSections) = withContext(Dispatchers.IO) {
            coroutineScope {
                val genresDeferred = async {
                    runCatching { fetchProviderGenres(dataDir, slug) }.getOrDefault(emptyList())
                }
                val homeDeferred = async {
                    if (slug == "youtube") {
                        runCatching { fetchProviderHome(dataDir, slug) }.getOrDefault(emptyList())
                    } else {
                        emptyList<RemoteGenreSection>()
                    }
                }
                genresDeferred.await() to homeDeferred.await()
            }
        }
        state.remoteGenres = genres
        state.remoteHomeSections = homeSections
    }

    LaunchedEffect(
        dataDir,
        state.activeProvider.slug,
        state.showingOnlineLibrary,
        state.remoteRefreshNonce,
        state.serverSmartRefreshNonce,
    ) {
        if (!state.showingOnlineLibrary || state.activeProvider.slug != "subsonic") {
            state.serverSmartPlaylists = emptyList()
            state.serverSmartSupported = false
            return@LaunchedEffect
        }
        val res = withContext(Dispatchers.IO) {
            runCatching { fetchServerSmartPlaylists(dataDir, "subsonic") }
        }
        res.onSuccess { list ->
            state.serverSmartPlaylists = list
            state.serverSmartSupported = true
        }.onFailure {
            state.serverSmartPlaylists = emptyList()
            state.serverSmartSupported = false
        }
    }

    LaunchedEffect(state.hasAudioPermission, state.localRefreshNonce) {
        if (state.hasAudioPermission) {
            state.isLocalRefreshing = true
            state.tracks = withContext(Dispatchers.IO) {
                LocalMusicScanner.scan(context.contentResolver)
            }
            state.isLocalRefreshing = false
        }
    }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var attachedController: MediaController? = null

        fun syncPlaybackState(mc: MediaController) {
            state.isPlaying = mc.isPlaying
            state.playWhenReady = mc.playWhenReady
            val currentItem = mc.currentMediaItem
            state.nowPlaying = currentItem?.toNowPlaying()
            state.syncLocalTrackLoudness(currentItem?.localConfiguration?.uri)
            state.positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
            state.durationMs = mc.duration.takeIf { it > 0L } ?: 0L
            state.shuffleEnabled = mc.shuffleModeEnabled
            state.repeatMode = mc.repeatMode
            state.localQueueVersionState.intValue++
        }

        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                state.playWhenReady = playWhenReady
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                state.isPlaying = playing
                attachedController?.let { mc ->
                    state.playWhenReady = mc.playWhenReady
                    state.positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
                    state.durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                attachedController?.let { mc ->
                    state.durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                    state.positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
                }
                if (playbackState == Player.STATE_READY && state.activeRemoteQueue.isNotEmpty()) {
                    state.lastAutoRetriedRemoteKey = null
                }
                if (playbackState == Player.STATE_ENDED) {
                    state.remoteEndedNonce++
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                state.localQueueVersionState.intValue++
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                state.nowPlaying = mediaItem?.toNowPlaying()
                state.scrobbleTransitionNonce++
                state.localQueueVersionState.intValue++
                if (mediaItem != null) {
                    val remoteActive = state.activeRemoteQueue.isNotEmpty()
                    val transitionedForward = (attachedController?.currentMediaItemIndex ?: 0) > 0
                    if (remoteActive &&
                        (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                            reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) &&
                        (transitionedForward || state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)?.id != mediaItem.mediaId)
                    ) {
                        val candidateNext = (state.activeRemoteIndex + 1).takeIf { it in state.activeRemoteQueue.indices }
                        val nextIdx = when {
                            candidateNext != null && state.activeRemoteQueue[candidateNext].id == mediaItem.mediaId -> candidateNext
                            state.activeRemoteQueue.firstOrNull()?.id == mediaItem.mediaId && state.repeatMode == Player.REPEAT_MODE_ALL -> 0
                            else -> state.activeRemoteQueue.indexOfFirst { it.id == mediaItem.mediaId }
                        }
                        if (nextIdx in state.activeRemoteQueue.indices) {
                            state.activeRemoteIndex = nextIdx
                            val track = state.activeRemoteQueue[nextIdx]
                            val loudness = state.preloadedRemoteLoudness.remove(track.id)
                            state.loudnessJob?.cancel()
                            state.loudnessJob = scope.launch(Dispatchers.IO) {
                                runCatching { eqSetTrackLoudness(dataDir, loudness?.first, loudness?.second) }
                            }
                            attachedController?.let { mc ->
                                val curIdx = mc.currentMediaItemIndex
                                if (curIdx > 0 && curIdx <= mc.mediaItemCount) {
                                    runCatching { mc.removeMediaItems(0, curIdx) }
                                }
                            }
                            val cacheKey = "remote:${track.provider}:${track.id}"
                            state.playedRemoteCache = state.playedRemoteCache + (cacheKey to track)
                            state.recordPlayHistory(
                                id = track.id,
                                uri = cacheKey,
                                title = track.title,
                                artist = track.artist,
                                album = track.album,
                                artworkUri = track.artworkUrl.orEmpty(),
                                durationMs = track.durationMs.toLong(),
                                provider = track.provider,
                            )
                        }
                    } else if (!remoteActive) {
                        val rawUri = mediaItem.localConfiguration?.uri?.toString().orEmpty()
                        if (rawUri.startsWith("content://") || rawUri.startsWith("file://")) {
                            state.syncLocalTrackLoudness(mediaItem.localConfiguration?.uri)
                            val matchedLocal = state.trackByUri[rawUri]
                                ?: state.trackById[mediaItem.mediaId]
                                ?: state.tracks.firstOrNull {
                                    it.contentUri.toString() == rawUri || it.id.toString() == mediaItem.mediaId
                                }
                            state.recordPlayHistory(
                                id = mediaItem.mediaId,
                                uri = rawUri,
                                title = matchedLocal?.title ?: mediaItem.mediaMetadata.title?.toString().orEmpty(),
                                artist = matchedLocal?.artist ?: mediaItem.mediaMetadata.artist?.toString().orEmpty(),
                                album = matchedLocal?.album ?: mediaItem.mediaMetadata.albumTitle?.toString().orEmpty(),
                                artworkUri = (matchedLocal?.albumArtUri ?: mediaItem.mediaMetadata.artworkUri)?.toString().orEmpty(),
                                durationMs = matchedLocal?.durationMs ?: 0L,
                                provider = "local",
                            )
                        }
                    }
                }
                attachedController?.let { mc ->
                    state.positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
                    val metaDur = mediaItem?.mediaMetadata?.durationMs?.takeIf { it > 0L }
                    state.durationMs = mc.duration.takeIf { it > 0L } ?: metaDur ?: 0L
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                state.positionMsState.longValue = newPosition.positionMs.coerceAtLeast(0L)
            }

            override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                if (state.activeRemoteQueue.isEmpty()) {
                    state.shuffleEnabled = enabled
                }
            }

            override fun onRepeatModeChanged(mode: Int) {
                state.repeatMode = mode
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("SonoraPlayer", "Playback error: ${error.errorCodeName} (${error.errorCode})", error)
                AppLogger.log("Player", "${error.errorCodeName}: ${error.cause?.localizedMessage ?: error.localizedMessage}")
                val track = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)
                val retryKey = track?.let { "${it.provider}:${it.id}:${state.activeRemoteIndex}" }
                val isRetryableError = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_REMOTE_ERROR ||
                    error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
                if (retryKey != null && isRetryableError && state.lastAutoRetriedRemoteKey != retryKey) {
                    state.lastAutoRetriedRemoteKey = retryKey
                    state.remoteRetryNonce++
                    return
                }
                val detail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: error.localizedMessage
                    ?: "Playback failed"
                Toast.makeText(
                    context,
                    detail,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }

        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mediaController ->
                    attachedController = mediaController
                    state.controller = mediaController
                    syncPlaybackState(mediaController)
                    mediaController.addListener(listener)
                }
            },
            ContextCompat.getMainExecutor(context),
        )

        onDispose {
            attachedController?.removeListener(listener)
            state.controller = null
            MediaController.releaseFuture(future)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasSponsorSkip = state.validSponsorSegments.isNotEmpty()
    LaunchedEffect(state.controller, state.isPlaying, isLifecycleStarted, hasSponsorSkip) {
        val mc = state.controller ?: return@LaunchedEffect
        state.positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
        state.durationMs = mc.duration.takeIf { it > 0L }
            ?: mc.currentMediaItem?.mediaMetadata?.durationMs?.takeIf { it > 0L }
            ?: 0L
        if (!state.isPlaying) return@LaunchedEffect
        if (!isLifecycleStarted && !hasSponsorSkip) return@LaunchedEffect
        val pollMs = if (isLifecycleStarted) 250L else 500L
        while (state.isPlaying) {
            delay(pollMs)
            state.positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
            state.durationMs = mc.duration.takeIf { it > 0L }
                ?: mc.currentMediaItem?.mediaMetadata?.durationMs?.takeIf { it > 0L }
                ?: 0L
        }
    }

    LaunchedEffect(state.nowPlaying) {
        if (state.nowPlaying == null) {
            state.showNowPlaying = false
            state.nowPlayingTab = NowPlayingTab.Artwork
        }
    }

    LaunchedEffect(state.canUseNetwork, dataDir) {
        if (state.canUseNetwork) {
            withContext(Dispatchers.IO) {
                runCatching { scrobbleFlushBacklog(dataDir) }
            }
        }
    }

    val currentScrobbleMediaId = state.nowPlaying?.mediaId
    LaunchedEffect(currentScrobbleMediaId, state.scrobbleTransitionNonce) {
        val scrobbleRuntime = state.scrobbleRuntime
        val prevInput = scrobbleRuntime.input
        val prevPlayedMs = scrobbleRuntime.playedMs
        val prevProvider = scrobbleRuntime.providerSlug
        val prevSubmitted = scrobbleRuntime.submitted
        if (prevInput != null && !prevSubmitted && prevPlayedMs > 0L && prevProvider !in state.settings.scrobbleProvidersDisabled) {
            scope.launch(Dispatchers.IO) {
                runCatching { scrobbleSubmitPlay(dataDir, prevInput, prevPlayedMs.toULong()) }
            }
        }

        val currentNp = state.nowPlaying
        if (currentNp == null || currentNp.mediaId.startsWith("radio:")) {
            scrobbleRuntime.key = null
            scrobbleRuntime.providerSlug = "local"
            scrobbleRuntime.input = null
            scrobbleRuntime.playedMs = 0L
            scrobbleRuntime.submitted = false
            scope.launch(Dispatchers.IO) {
                runCatching { scrobbleStopped(dataDir) }
            }
            return@LaunchedEffect
        }

        val remoteMatch = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)?.takeIf { it.id == currentNp.mediaId }
        val localMatch = if (remoteMatch == null) {
            state.trackById[currentNp.mediaId] ?: state.trackByUri[currentNp.mediaId]
        } else {
            null
        }
        val nextProvider = remoteMatch?.provider ?: "local"
        val nextDurationMs = when {
            remoteMatch != null && remoteMatch.durationMs > 0uL -> remoteMatch.durationMs.toLong()
            localMatch != null && localMatch.durationMs > 0L -> localMatch.durationMs
            state.durationMs > 0L -> state.durationMs
            else -> 0L
        }
        val nextInput = ScrobbleTrackInput(
            title = (remoteMatch?.title ?: localMatch?.title ?: currentNp.title).trim(),
            artist = (remoteMatch?.artist ?: localMatch?.artist ?: currentNp.artist).trim(),
            album = (remoteMatch?.album ?: localMatch?.album ?: currentNp.album).trim().ifBlank { null },
            durationMs = nextDurationMs.coerceAtLeast(0L).toULong(),
            startedAtSecs = System.currentTimeMillis() / 1000L,
            isrc = null,
        )
        scrobbleRuntime.key = "$nextProvider:${currentNp.mediaId}"
        scrobbleRuntime.providerSlug = nextProvider
        scrobbleRuntime.input = nextInput
        scrobbleRuntime.playedMs = 0L
        scrobbleRuntime.submitted = false
        if (nextProvider !in state.settings.scrobbleProvidersDisabled &&
            nextInput.title.isNotEmpty() &&
            nextInput.artist.isNotEmpty()
        ) {
            scope.launch(Dispatchers.IO) {
                runCatching { scrobbleNowPlaying(dataDir, nextInput, 0uL) }
            }
        }
        if (nextProvider == "youtube" && state.canUseNetwork) {
            val ytVideoId = currentNp.mediaId
            scope.launch(Dispatchers.IO) {
                runCatching { reportYoutubePlay(dataDir, ytVideoId) }
            }
        }
    }

    LaunchedEffect(
        state.isPlaying,
        currentScrobbleMediaId,
        state.scrobbleTransitionNonce,
        state.settings.scrobbleProvidersDisabled,
    ) {
        val scrobbleRuntime = state.scrobbleRuntime
        if (!state.isPlaying || scrobbleRuntime.input == null) return@LaunchedEffect
        while (state.isPlaying) {
            delay(1_000L)
            val currentInput = scrobbleRuntime.input ?: break
            val resolvedDurMs = if (currentInput.durationMs > 0uL) currentInput.durationMs.toLong() else state.durationMs
            val updatedInput = if (currentInput.durationMs == 0uL && resolvedDurMs > 0L) {
                currentInput.copy(durationMs = resolvedDurMs.toULong())
            } else {
                currentInput
            }
            scrobbleRuntime.input = updatedInput
            scrobbleRuntime.playedMs += 1_000L
            val playedSecs = scrobbleRuntime.playedMs / 1_000L
            val durSecs = updatedInput.durationMs.toLong() / 1_000L
            val ready = if (durSecs >= 120L) {
                playedSecs >= 240L || playedSecs * 2L >= durSecs
            } else {
                durSecs >= 30L && playedSecs + 3L >= durSecs
            }
            if (!scrobbleRuntime.submitted &&
                ready &&
                scrobbleRuntime.providerSlug !in state.settings.scrobbleProvidersDisabled
            ) {
                scrobbleRuntime.submitted = true
                val submitPlayedMs = scrobbleRuntime.playedMs
                scope.launch(Dispatchers.IO) {
                    runCatching { scrobbleSubmitPlay(dataDir, updatedInput, submitPlayedMs.toULong()) }
                }
            }
        }
    }

    val activeRemoteTrack = state.activeRemoteTrack
    LaunchedEffect(activeRemoteTrack?.id, activeRemoteTrack?.provider, state.showingOnlineLibrary, dataDir) {
        val current = activeRemoteTrack
        if (current == null || current.provider !in RADIO_PROVIDERS || !state.showingOnlineLibrary) {
            state.upNextLoading = false
            if (current == null) {
                state.upNextSeedId = null
                state.upNextTracks = emptyList()
            }
            return@LaunchedEffect
        }
        if (state.upNextSeedId == current.id && state.upNextTracks.isNotEmpty()) {
            return@LaunchedEffect
        }
        state.upNextLoading = true
        val fetched = withContext(Dispatchers.IO) {
            runCatching { fetchUpNextTracks(dataDir, current.provider, current.id) }
                .getOrDefault(emptyList())
        }
        if (state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)?.id == current.id) {
            state.upNextSeedId = current.id
            state.upNextTracks = fetched
        }
        state.upNextLoading = false
    }

    LaunchedEffect(
        state.remoteSmartShuffleEnabled,
        state.activeRemoteIndex,
        activeRemoteTrack?.id,
        activeRemoteTrack?.provider,
        state.smartShuffleFetchNonce,
        state.canUseNetwork,
        dataDir,
    ) {
        val current = activeRemoteTrack ?: return@LaunchedEffect
        if (!state.remoteSmartShuffleEnabled || !state.canUseNetwork || current.provider !in RADIO_PROVIDERS) {
            return@LaunchedEffect
        }
        val queueSnapshot = state.activeRemoteQueue
        val idxSnapshot = state.activeRemoteIndex
        val pickIdsSnapshot = state.remoteSmartPickIds
        if (!needsSmartShuffleRefill(queueSnapshot, idxSnapshot, pickIdsSnapshot, { it.id })) {
            return@LaunchedEffect
        }
        val ownSeeds = queueSnapshot.drop(idxSnapshot.coerceAtLeast(0))
            .filter { it.id !in pickIdsSnapshot && it.provider == current.provider }
            .map { it.id }
        val seedId = ownSeeds.firstOrNull { it != state.smartShuffleLastSeedId } ?: current.id
        state.smartShuffleLastSeedId = seedId
        val candidates = if (state.upNextSeedId == seedId && state.upNextTracks.isNotEmpty()) {
            state.upNextTracks
        } else {
            withContext(Dispatchers.IO) {
                runCatching { fetchUpNextTracks(dataDir, current.provider, seedId) }
                    .getOrDefault(emptyList())
            }
        }
        if (!state.remoteSmartShuffleEnabled || candidates.isEmpty()) return@LaunchedEffect
        val liveQueue = state.activeRemoteQueue
        val liveIdx = state.activeRemoteIndex
        if (liveQueue.getOrNull(liveIdx)?.id != current.id) return@LaunchedEffect
        val (woven, updatedPickIds) = weaveSmartPicks(
            queue = liveQueue,
            currentIndex = liveIdx,
            smartPickIds = state.remoteSmartPickIds,
            candidates = candidates,
            idOf = { it.id },
        )
        if (woven.size != liveQueue.size) {
            state.activeRemoteQueue = woven
            state.remoteSmartPickIds = updatedPickIds
        }
    }

    LaunchedEffect(
        activeRemoteTrack?.id,
        activeRemoteTrack?.provider,
        state.settings.sponsorblock,
        state.canUseNetwork,
    ) {
        val current = activeRemoteTrack
        state.lastSkippedSegmentKey = null
        if (current == null || current.provider != "youtube" || !state.settings.sponsorblock || !state.canUseNetwork) {
            state.sponsorSegments = emptyList()
            return@LaunchedEffect
        }
        val fetched = withContext(Dispatchers.IO) {
            runCatching { fetchSponsorblockSegments(current.id) }.getOrDefault(emptyList())
        }
        if (state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)?.id == current.id) {
            state.sponsorSegments = fetched
        }
    }

    LaunchedEffect(state.validSponsorSegments, state.isPlaying, activeRemoteTrack?.id, state.durationMs) {
        val validSegments = state.validSponsorSegments
        if (!state.isPlaying || validSegments.isEmpty()) return@LaunchedEffect
        val trackId = activeRemoteTrack?.id ?: return@LaunchedEffect
        val mc = state.controller ?: return@LaunchedEffect
        snapshotFlow { state.positionMsState.longValue }.collect { currentPos ->
            val hit = validSegments.firstOrNull { seg ->
                currentPos >= seg.startMs.toLong() && currentPos < seg.endMs.toLong()
            }
            if (hit == null) {
                state.lastSkippedSegmentKey = null
            } else {
                val key = "$trackId:${hit.startMs}:${hit.endMs}"
                if (state.lastSkippedSegmentKey != key) {
                    state.lastSkippedSegmentKey = key
                    val targetMs = if (state.durationMs > 0L) hit.endMs.toLong().coerceAtMost(state.durationMs) else hit.endMs.toLong()
                    mc.seekTo(targetMs)
                    state.positionMsState.longValue = targetMs
                }
            }
        }
    }

    DisposableEffect(state.controller) {
        if (state.controller == null) return@DisposableEffect onDispose {}
        val delegate = object : RemoteTransportDelegate {
            override fun hasRemoteQueue(): Boolean = state.activeRemoteQueue.isNotEmpty()
            override fun canSkipNext(): Boolean {
                val q = state.activeRemoteQueue
                val idx = state.activeRemoteIndex
                if (q.isEmpty()) return false
                if (idx + 1 in q.indices) return true
                if (state.repeatMode == Player.REPEAT_MODE_ALL) return true
                return state.upNextTracks.any { sim -> q.none { it.id == sim.id } }
            }
            override fun canSkipPrevious(): Boolean {
                val q = state.activeRemoteQueue
                val idx = state.activeRemoteIndex
                return q.isNotEmpty() && (idx - 1 in q.indices)
            }
            override fun isRemoteShuffleEnabled(): Boolean = state.remoteShuffleEnabled
            override fun canToggleFavorite(): Boolean {
                val track = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex) ?: return false
                val isRadio = state.nowPlaying?.mediaId?.startsWith("radio:") == true
                return !isRadio && track.provider in FAVORITE_PROVIDERS && state.canUseNetwork && !state.isYoutubeGuest
            }
            override fun isCurrentFavorite(): Boolean {
                val track = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex) ?: return false
                return favoriteTrackKey(track.provider, track.id) in state.favoriteTrackKeys
            }
            override fun onSkipNext() = state.skipNextTrack()
            override fun onSkipPrevious() = state.skipPreviousTrack()
            override fun onToggleShuffle() = state.toggleShuffle()
            override fun onToggleFavorite() {
                val track = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex) ?: return
                if (canToggleFavorite()) {
                    state.toggleRemoteFavorite(track)
                }
            }
        }
        PlaybackService.setRemoteTransportDelegate(delegate)
        onDispose {
            PlaybackService.setRemoteTransportDelegate(null)
        }
    }

    LaunchedEffect(
        state.controller,
        state.activeRemoteQueue,
        state.activeRemoteIndex,
        state.remoteShuffleEnabled,
        state.repeatMode,
        state.upNextTracks,
        state.favoriteTrackKeys,
        state.canUseNetwork,
        state.isYoutubeGuest,
    ) {
        if (state.controller != null) {
            PlaybackService.notifyRemoteTransportChanged()
        }
    }

    LaunchedEffect(
        state.controller,
        state.activeRemoteQueue,
        state.activeRemoteIndex,
        state.repeatMode,
        state.isPlaying,
        state.resolvingRemoteTrackId,
        state.settings.gaplessPlayback,
    ) {
        val mc = state.controller ?: return@LaunchedEffect
        if (state.activeRemoteQueue.isEmpty()) return@LaunchedEffect
        val expectedCount = mc.currentMediaItemIndex + 1
        if (!state.settings.gaplessPlayback) {
            if (expectedCount >= 0 && mc.mediaItemCount > expectedCount) {
                runCatching { mc.removeMediaItems(expectedCount, mc.mediaItemCount) }
            }
            return@LaunchedEffect
        }
        if (state.repeatMode == Player.REPEAT_MODE_ONE) {
            if (expectedCount >= 0 && mc.mediaItemCount > expectedCount) {
                runCatching { mc.removeMediaItems(expectedCount, mc.mediaItemCount) }
            }
            return@LaunchedEffect
        }
        val nextIdx = when {
            state.activeRemoteIndex + 1 in state.activeRemoteQueue.indices -> state.activeRemoteIndex + 1
            state.repeatMode == Player.REPEAT_MODE_ALL && state.activeRemoteQueue.size > 1 -> 0
            else -> {
                if (expectedCount >= 0 && mc.mediaItemCount > expectedCount) {
                    runCatching { mc.removeMediaItems(expectedCount, mc.mediaItemCount) }
                }
                return@LaunchedEffect
            }
        }
        val nextTrack = state.activeRemoteQueue[nextIdx]
        if (expectedCount >= 0 && mc.mediaItemCount > expectedCount) {
            val queuedNext = runCatching { mc.getMediaItemAt(expectedCount).mediaId }.getOrNull()
            if (queuedNext == nextTrack.id) {
                return@LaunchedEffect
            }
            runCatching { mc.removeMediaItems(expectedCount, mc.mediaItemCount) }
        }
        if (!state.isPlaying || state.resolvingRemoteTrackId != null) return@LaunchedEffect
        delay(1_500L)
        val built = runCatching { state.buildRemoteMediaItem(nextTrack) }.getOrNull() ?: return@LaunchedEffect
        if (!state.isPlaying ||
            state.resolvingRemoteTrackId != null ||
            !state.settings.gaplessPlayback ||
            state.repeatMode == Player.REPEAT_MODE_ONE ||
            state.activeRemoteQueue.getOrNull(nextIdx)?.id != nextTrack.id
        ) {
            return@LaunchedEffect
        }
        val currentExpected = mc.currentMediaItemIndex + 1
        if (currentExpected <= 0 || mc.mediaItemCount != currentExpected) {
            return@LaunchedEffect
        }
        state.preloadedRemoteLoudness[nextTrack.id] = built.second to built.third
        runCatching { mc.addMediaItem(built.first) }
    }

    LaunchedEffect(state.remoteEndedNonce) {
        if (state.remoteEndedNonce == 0) return@LaunchedEffect
        if (PlaybackService.consumeSleepEndOfTrackStop()) return@LaunchedEffect
        state.controller ?: return@LaunchedEffect
        if (state.activeRemoteQueue.isNotEmpty()) {
            val nextIdx = state.activeRemoteIndex + 1
            if (nextIdx in state.activeRemoteQueue.indices) {
                state.playRemoteTrack(state.activeRemoteQueue, nextIdx, preserveBase = true)
            } else if (state.repeatMode == Player.REPEAT_MODE_ALL) {
                state.playRemoteTrack(state.activeRemoteQueue, 0, preserveBase = true)
            } else if (state.repeatMode == Player.REPEAT_MODE_OFF) {
                val similar = state.upNextTracks.firstOrNull { sim ->
                    state.activeRemoteQueue.none { it.id == sim.id }
                }
                if (similar != null) {
                    val extended = state.activeRemoteQueue + similar
                    state.playRemoteTrack(
                        queue = extended,
                        startIndex = extended.lastIndex,
                        preserveBase = true,
                        baseQueueOverride = state.remoteBaseQueue + similar,
                    )
                }
            }
        }
    }

    LaunchedEffect(state.remoteRetryNonce) {
        if (state.remoteRetryNonce == 0) return@LaunchedEffect
        state.activeRemoteQueue.getOrNull(state.activeRemoteIndex) ?: return@LaunchedEffect
        state.playRemoteTrack(state.activeRemoteQueue, state.activeRemoteIndex, preserveBase = true)
    }

    BackHandler(
        enabled = state.searchExpanded &&
            state.activeDetail == null &&
            !state.showSettings &&
            !state.showRadioOverlay &&
            !state.showNowPlaying &&
            !state.showAccountScreen &&
            state.authTargetProvider == null,
    ) {
        state.searchExpanded = false
    }

    BackHandler(
        enabled = !state.searchExpanded &&
            state.searchQuery.isNotBlank() &&
            state.activeDetail == null &&
            !state.showSettings &&
            !state.showRadioOverlay &&
            !state.showNowPlaying &&
            !state.showAccountScreen &&
            state.authTargetProvider == null,
    ) {
        state.searchQuery = ""
    }

    BackHandler(
        enabled = state.activeDetail != null &&
            !state.showSettings &&
            !state.showRadioOverlay &&
            !state.showNowPlaying &&
            !state.showAccountScreen &&
            state.authTargetProvider == null,
    ) {
        state.popDetailBack()
    }

    BackHandler(
        enabled = state.mainSection == MainSection.Library &&
            state.activeDetail == null &&
            !state.searchExpanded &&
            state.searchQuery.isBlank() &&
            !state.showSettings &&
            !state.showRadioOverlay &&
            !state.showNowPlaying &&
            !state.showAccountScreen &&
            state.authTargetProvider == null,
    ) {
        state.mainSection = MainSection.Home
    }

    BackHandler(
        enabled = state.hasTrackSelection &&
            !state.showSettings &&
            !state.showRadioOverlay &&
            !state.showNowPlaying &&
            !state.showAccountScreen &&
            state.authTargetProvider == null &&
            state.coverViewerModel == null,
    ) {
        state.clearTrackSelection()
    }

    LaunchedEffect(state.showNowPlaying, state.nowPlaying != null) {
        val target = if (state.showNowPlaying && state.nowPlaying != null) 1f else 0f
        if (target == 1f && state.playerExpandAnim.value < 0.01f) {
            // Wait for NowPlayingScreen's first mount frame before stepping the spring.
            withFrameNanos { }
        }
        state.playerExpandAnim.animateTo(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (target == 0f) 520f else 480f,
                visibilityThreshold = 0.0005f,
            ),
        )
        if (state.pendingDropSongDetailAfterExpand) {
            state.pendingDropSongDetailAfterExpand = false
            state.detailStack = state.detailStack.filterNot {
                it is LibraryDetail.LocalSong || it is LibraryDetail.RemoteSong
            }
        }
    }

    LaunchedEffect(state.isNowPlayingMounted) {
        if (!state.isNowPlayingMounted) {
            state.nowPlayingTab = NowPlayingTab.Artwork
        }
    }

    LaunchedEffect(
        state.isHomeVisible,
        state.recentTracks,
        state.effectiveRecentRemote,
        state.playHistory,
        state.activeProvider.slug,
        state.isRemoteMode,
        state.showingRemoteOffline,
    ) {
        val immediateSync = state.playHistory.isEmpty() ||
            state.playHistory === state.syncedPlayHistoryRef ||
            state.syncedHomeProvider != state.activeProvider.slug ||
            state.syncedHomeRemoteMode != state.isRemoteMode ||
            state.syncedRemoteOffline != state.showingRemoteOffline
        if (!immediateSync && state.isHomeVisible) {
            return@LaunchedEffect
        }
        if (!immediateSync) {
            delay(350L)
        }
        state.homeRecentLocalTracks = state.recentTracks
        state.homeRecentRemoteTracks = state.effectiveRecentRemote
        state.syncedPlayHistoryRef = state.playHistory
        state.syncedHomeProvider = state.activeProvider.slug
        state.syncedHomeRemoteMode = state.isRemoteMode
        state.syncedRemoteOffline = state.showingRemoteOffline
    }
}
