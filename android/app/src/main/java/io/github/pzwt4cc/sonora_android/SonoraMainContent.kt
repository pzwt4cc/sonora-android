package io.github.pzwt4cc.sonora_android

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.pzwt4cc.sonora_android.data.AppUpdateStatus
import io.github.pzwt4cc.sonora_android.data.PinnedPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.remoteAlbumPinKey
import io.github.pzwt4cc.sonora_android.data.remotePlaylistPinKey
import io.github.pzwt4cc.sonora_android.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.deletePlaylist
import uniffi.sonora_ffi.removeTrackFromPlaylist

@Composable
internal fun SonoraMainContent(state: SonoraAppState) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir
    val strings = state.strings
    val s4 = state.s4

    val libraryPagerSync = rememberSmoothPagerTabSync(
        pagerState = state.libraryPagerState,
        selectedIndex = state.selectedTab.ordinal,
        attached = state.showLocalLibraryPager,
        onSettledIndex = { idx ->
            LibraryTab.entries.getOrNull(idx)?.let { state.selectedTab = it }
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        val showBottomNav = state.activeDetail == null
        val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val listBottomPadding = when {
            showBottomNav && state.nowPlaying != null -> navBarInset + 40.dp + 60.dp
            showBottomNav -> navBarInset + 40.dp + 10.dp
            state.nowPlaying != null -> navBarInset + 60.dp + 12.dp
            else -> navBarInset + 16.dp
        }
        val detail = state.activeDetail
        val detailAlbum = (detail as? LibraryDetail.Album)?.let { d -> state.albums.find { it.key == d.key } }
        val detailArtist = (detail as? LibraryDetail.Artist)?.let { d -> state.artists.find { it.key == d.key } }
        val detailPlaylist = (detail as? LibraryDetail.Playlist)?.let { d -> state.playlists.find { it.id == d.id } }
        val detailSmartPlaylist = (detail as? LibraryDetail.SmartPlaylist)?.let { d -> state.smartPlaylists.find { it.id == d.id } }
        val detailRemotePlaylist = (detail as? LibraryDetail.RemotePlaylist)?.playlist
        val detailRemoteAlbum = (detail as? LibraryDetail.RemoteAlbum)?.album
        val detailRemoteArtist = (detail as? LibraryDetail.RemoteArtist)?.artist

        if (detailAlbum != null) {
            AlbumDetailView(
                album = detailAlbum,
                isPinned = detailAlbum.key in state.pinnedLocalAlbumKeys,
                nowPlayingId = state.nowPlaying?.mediaId,
                isPlaying = state.isPlaying,
                showTrackNumbers = state.settings.showTrackNumbers,
                compactRows = state.settings.compactTrackList,
                showCovers = state.settings.showListCovers,
                bottomPadding = listBottomPadding,
                onBack = { state.detailStack = state.detailStack.dropLast(1) },
                onTogglePin = { state.togglePinLocalAlbum(detailAlbum) },
                onPlayAll = { state.playQueue(detailAlbum.tracks, 0) },
                onShuffleAll = { state.playQueueShuffled(detailAlbum.tracks) },
                onTrackClick = { idx -> state.playQueue(detailAlbum.tracks, idx, toggleIfCurrent = true) },
                onTrackMenuClick = { track -> state.trackForPlaylistDialog = track },
                onArtistClick = { artistName -> state.openLocalArtist(artistName) },
            )
        } else if (detailArtist != null) {
            ArtistDetailView(
                artist = detailArtist,
                nowPlayingId = state.nowPlaying?.mediaId,
                isPlaying = state.isPlaying,
                showTrackNumbers = state.settings.showTrackNumbers,
                compactRows = state.settings.compactTrackList,
                showCovers = state.settings.showListCovers,
                bottomPadding = listBottomPadding,
                onBack = { state.detailStack = state.detailStack.dropLast(1) },
                onPlayAll = { state.playQueue(detailArtist.tracks, 0) },
                onTrackClick = { idx -> state.playQueue(detailArtist.tracks, idx, toggleIfCurrent = true) },
                onTrackMenuClick = { track -> state.trackForPlaylistDialog = track },
            )
        } else if (detailPlaylist != null) {
            val plTracks = resolvePlaylistTracks(detailPlaylist, state.trackByUri, state.trackById)
            PlaylistDetailView(
                playlist = detailPlaylist,
                tracks = plTracks,
                isPinned = detailPlaylist.id in state.pinnedLocalIds,
                nowPlayingId = state.nowPlaying?.mediaId,
                isPlaying = state.isPlaying,
                showTrackNumbers = state.settings.showTrackNumbers,
                compactRows = state.settings.compactTrackList,
                showCovers = state.settings.showListCovers,
                bottomPadding = listBottomPadding,
                onBack = { state.detailStack = state.detailStack.dropLast(1) },
                onPlayAll = { state.playQueue(plTracks, 0) },
                onShuffleAll = { state.playQueueShuffled(plTracks) },
                onTogglePin = { state.togglePinLocalPlaylist(detailPlaylist) },
                onDeletePlaylist = {
                    scope.launch {
                        val (ok, updatedPins) = withContext(Dispatchers.IO) {
                            val deleted = deletePlaylist(dataDir, detailPlaylist.id)
                            val pins = if (deleted) PinnedPlaylistsStore.removeLocal(context, detailPlaylist.id) else null
                            deleted to pins
                        }
                        if (ok && updatedPins != null) {
                            state.pinnedLocalIds = updatedPins
                            state.detailStack = emptyList()
                            state.refreshPlaylists()
                        }
                    }
                },
                onTrackClick = { idx -> state.playQueue(plTracks, idx, toggleIfCurrent = true) },
                onRemoveTrack = { track ->
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            removeTrackFromPlaylist(dataDir, detailPlaylist.id, track.contentUri.toString())
                            removeTrackFromPlaylist(dataDir, detailPlaylist.id, track.id.toString())
                        }
                        state.refreshPlaylists()
                    }
                },
            )
        } else if (detailSmartPlaylist != null) {
            val smartTracks = remember(detailSmartPlaylist, state.visibleTracks, state.playCounts) {
                SmartPlaylistsStore.evaluate(detailSmartPlaylist, state.visibleTracks, state.playCounts)
            }
            SmartPlaylistDetailView(
                playlist = detailSmartPlaylist,
                tracks = smartTracks,
                nowPlayingId = state.nowPlaying?.mediaId,
                isPlaying = state.isPlaying,
                showTrackNumbers = state.settings.showTrackNumbers,
                compactRows = state.settings.compactTrackList,
                showCovers = state.settings.showListCovers,
                bottomPadding = listBottomPadding,
                onBack = { state.detailStack = state.detailStack.dropLast(1) },
                onPlayAll = { state.playQueue(smartTracks, 0) },
                onShuffleAll = { state.playQueueShuffled(smartTracks) },
                onEditRules = {
                    state.editingSmartPlaylist = detailSmartPlaylist
                    state.showSmartPlaylistEditor = true
                },
                onDeletePlaylist = {
                    val idToDelete = detailSmartPlaylist.id
                    state.detailStack = state.detailStack.dropLast(1)
                    scope.launch {
                        state.smartPlaylists = withContext(Dispatchers.IO) {
                            SmartPlaylistsStore.delete(context, idToDelete)
                        }
                    }
                },
                onTrackClick = { idx -> state.playQueue(smartTracks, idx, toggleIfCurrent = true) },
                onTrackMenuClick = { track -> state.trackForPlaylistDialog = track },
            )
        } else if (detailRemotePlaylist != null) {
            RemotePlaylistDetailView(
                dataDir = dataDir,
                playlist = detailRemotePlaylist,
                isPinned = remotePlaylistPinKey(detailRemotePlaylist) in state.pinnedRemoteKeySet,
                downloadedKeys = state.downloadedEntries.keys,
                downloadingKeys = state.downloadingKeys,
                favoriteKeys = state.favoriteTrackKeys,
                onToggleFavoriteTrack = if (state.canUseNetwork) state::toggleRemoteFavorite else null,
                nowPlayingId = state.nowPlaying?.mediaId,
                isPlaying = state.isPlaying,
                resolvingTrackId = state.resolvingRemoteTrackId,
                showTrackNumbers = state.settings.showTrackNumbers,
                compactRows = state.settings.compactTrackList,
                showCovers = state.settings.showListCovers,
                bottomPadding = listBottomPadding,
                onBack = { state.detailStack = state.detailStack.dropLast(1) },
                onTogglePin = { state.togglePinRemotePlaylist(detailRemotePlaylist) },
                onDownloadAll = if (state.canUseNetwork) state::downloadRemoteTracks else null,
                onPlayTrack = { queue, idx -> state.playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                onShufflePlay = { queue -> state.playRemoteQueueShuffled(queue) },
                onTrackMenuClick = { track -> state.remoteTrackForMenu = track },
            )
        } else if (detailRemoteAlbum != null) {
            RemoteAlbumDetailView(
                dataDir = dataDir,
                album = detailRemoteAlbum,
                isPinned = detailRemoteAlbum.id.isNotBlank() &&
                    remoteAlbumPinKey(detailRemoteAlbum) in state.pinnedRemoteAlbumKeySet,
                downloadedKeys = state.downloadedEntries.keys,
                downloadingKeys = state.downloadingKeys,
                favoriteKeys = state.favoriteTrackKeys,
                onToggleFavoriteTrack = if (state.canUseNetwork) state::toggleRemoteFavorite else null,
                nowPlayingId = state.nowPlaying?.mediaId,
                isPlaying = state.isPlaying,
                resolvingTrackId = state.resolvingRemoteTrackId,
                showTrackNumbers = state.settings.showTrackNumbers,
                compactRows = state.settings.compactTrackList,
                showCovers = state.settings.showListCovers,
                bottomPadding = listBottomPadding,
                onBack = { state.detailStack = state.detailStack.dropLast(1) },
                onTogglePin = if (detailRemoteAlbum.id.isNotBlank()) {
                    { state.togglePinRemoteAlbum(detailRemoteAlbum) }
                } else {
                    null
                },
                onDownloadAll = if (state.canUseNetwork) state::downloadRemoteTracks else null,
                onPlayTrack = { queue, idx -> state.playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                onShufflePlay = { queue -> state.playRemoteQueueShuffled(queue) },
                onArtistClick = { artistName ->
                    state.openRemoteArtist(artistName, detailRemoteAlbum.provider)
                },
                onTrackMenuClick = { track -> state.remoteTrackForMenu = track },
            )
        } else if (detailRemoteArtist != null) {
            RemoteArtistDetailView(
                dataDir = dataDir,
                artist = detailRemoteArtist,
                downloadedKeys = state.downloadedEntries.keys,
                downloadingKeys = state.downloadingKeys,
                favoriteKeys = state.favoriteTrackKeys,
                onToggleFavoriteTrack = if (state.canUseNetwork) state::toggleRemoteFavorite else null,
                nowPlayingId = state.nowPlaying?.mediaId,
                isPlaying = state.isPlaying,
                resolvingTrackId = state.resolvingRemoteTrackId,
                showTrackNumbers = state.settings.showTrackNumbers,
                compactRows = state.settings.compactTrackList,
                showCovers = state.settings.showListCovers,
                bottomPadding = listBottomPadding,
                onBack = { state.detailStack = state.detailStack.dropLast(1) },
                onPlayTrack = { queue, idx -> state.playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                onAlbumClick = { alb -> state.detailStack = state.detailStack + LibraryDetail.RemoteAlbum(alb) },
                onTrackMenuClick = { track -> state.remoteTrackForMenu = track },
            )
        } else {
            val density = LocalDensity.current
            var topBarHeightPx by remember { mutableFloatStateOf(with(density) { 56.dp.toPx() }) }
            var tabStripHeightPx by remember { mutableFloatStateOf(with(density) { 68.dp.toPx() }) }
            val hasLibraryTabs = !state.isRemoteMode && state.mainSection == MainSection.Library && !state.isSearchFiltering
            val totalHeaderHeightPx = topBarHeightPx + if (hasLibraryTabs) tabStripHeightPx else 0f
            val canCollapseHeader = !state.searchExpanded && totalHeaderHeightPx > 0f
            var headerOffsetPx by remember { mutableFloatStateOf(0f) }
            var snapHeaderJob by remember { mutableStateOf<Job?>(null) }

            val currentCanCollapse by rememberUpdatedState(canCollapseHeader)
            val currentHasLibraryTabs by rememberUpdatedState(hasLibraryTabs)
            val currentTopBarHeightPx by rememberUpdatedState(topBarHeightPx)
            val currentTabStripHeightPx by rememberUpdatedState(tabStripHeightPx)
            val currentTotalHeaderPx by rememberUpdatedState(totalHeaderHeightPx)

            fun animateHeaderTo(target: Float) {
                val clamped = target.coerceIn(-currentTotalHeaderPx, 0f)
                snapHeaderJob?.cancel()
                snapHeaderJob = scope.launch {
                    AnimationState(initialValue = headerOffsetPx).animateTo(
                        targetValue = clamped,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    ) {
                        headerOffsetPx = value
                    }
                }
            }

            LaunchedEffect(state.mainSection, state.selectedTab, state.searchExpanded, state.isRemoteMode, state.isSearchFiltering) {
                if (headerOffsetPx != 0f) {
                    animateHeaderTo(0f)
                }
            }

            LaunchedEffect(totalHeaderHeightPx) {
                val clamped = headerOffsetPx.coerceIn(-totalHeaderHeightPx, 0f)
                if (clamped != headerOffsetPx) {
                    headerOffsetPx = clamped
                }
            }

            val headerNestedScroll = remember {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (!currentCanCollapse) return Offset.Zero
                        val delta = if (consumed.y != 0f) {
                            consumed.y
                        } else if (available.y > 0f) {
                            available.y
                        } else {
                            0f
                        }
                        if (delta != 0f) {
                            snapHeaderJob?.cancel()
                            val next = (headerOffsetPx + delta).coerceIn(-currentTotalHeaderPx, 0f)
                            if (next != headerOffsetPx) {
                                headerOffsetPx = next
                            }
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        if (!currentCanCollapse) return Velocity.Zero
                        if (available.y > 0f) {
                            animateHeaderTo(0f)
                            return Velocity.Zero
                        }
                        val current = headerOffsetPx
                        if (current == 0f || current == -currentTotalHeaderPx) return Velocity.Zero
                        val topH = currentTopBarHeightPx
                        val tabH = currentTabStripHeightPx
                        val target = if (currentHasLibraryTabs && topH > 0f) {
                            when {
                                current > -topH * 0.5f -> 0f
                                current > -topH - tabH * 0.5f -> -topH
                                else -> -currentTotalHeaderPx
                            }
                        } else {
                            if (current > -topH * 0.5f) 0f else -topH
                        }
                        animateHeaderTo(target)
                        return Velocity.Zero
                    }
                }
            }

            val topBarHeightDp = with(density) { topBarHeightPx.toDp() }
            val tabStripHeightDp = with(density) { tabStripHeightPx.toDp() }
            val libraryTopPadding = topBarHeightDp + if (!state.isSearchFiltering) tabStripHeightDp else 0.dp

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .nestedScroll(headerNestedScroll),
            ) {
                AnimatedContent(
                    targetState = state.mainSection,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        val slideSpec = tween<IntOffset>(
                            durationMillis = 220,
                            easing = FastOutSlowInEasing,
                        )
                        val enter = slideInHorizontally(animationSpec = slideSpec) { width ->
                            if (forward) width else -width
                        }
                        val exit = slideOutHorizontally(animationSpec = slideSpec) { width ->
                            if (forward) -width else width
                        }
                        (enter togetherWith exit).using(
                            SizeTransform(clip = true) { _, _ -> snap() },
                        )
                    },
                    label = "main_section_transition",
                ) { section ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!state.isSearchFiltering && section == MainSection.Home) {
                            HomeScreenContent(
                                showingOnlineLibrary = state.isRemoteMode,
                                hasAudioPermission = state.hasAudioPermission,
                                onGrantPermission = { state.onLaunchPermissions(arrayOf(state.permission)) },
                                recentLocalTracks = state.homeRecentLocalTracks,
                                visibleLocalTracks = state.visibleTracks,
                                localAlbums = state.albums,
                                localPlaylists = state.playlists,
                                trackByUri = state.trackByUri,
                                trackById = state.trackById,
                                recentRemoteTracks = state.homeRecentRemoteTracks,
                                downloadedRemoteTracks = state.allDownloadedRemote,
                                remoteLibraryTracks = state.effectiveRemoteTracks,
                                remotePlaylists = state.effectiveRemotePlaylists,
                                pinnedRemotePlaylists = state.effectivePinnedRemote,
                                pinnedRemoteAlbums = state.effectivePinnedRemoteAlbums,
                                pinnedLocalPlaylists = state.pinnedLocalPlaylists,
                                pinnedLocalAlbums = state.pinnedLocalAlbums,
                                remoteLoading = if (state.showingRemoteOffline) false else state.remoteLoading,
                                remotePlaylistsLoading = if (state.showingRemoteOffline) false else state.remotePlaylistsLoading,
                                remoteError = if (state.showingRemoteOffline) null else state.remoteError,
                                resolvingTrackId = state.resolvingRemoteTrackId,
                                nowPlayingId = state.nowPlaying?.mediaId,
                                isPlaying = state.isPlaying,
                                bottomPadding = listBottomPadding,
                                onRetryRemote = { state.remoteRefreshNonce++ },
                                onPlayLocalQueue = { queue, idx -> state.playQueue(queue, idx, toggleIfCurrent = true) },
                                onPlayRemoteQueue = { queue, idx -> state.playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                                onOpenAlbum = { album -> state.detailStack = listOf(LibraryDetail.Album(album.key)) },
                                onOpenRemoteAlbum = { album ->
                                    if (album.id.isNotBlank()) {
                                        state.detailStack = listOf(LibraryDetail.RemoteAlbum(album))
                                    } else {
                                        state.openRemoteAlbum(album.title, album.artist, album.provider.ifBlank { state.activeProvider.slug })
                                    }
                                },
                                onOpenLocalPlaylist = { pl -> state.detailStack = listOf(LibraryDetail.Playlist(pl.id)) },
                                onOpenRemotePlaylist = { pl -> state.detailStack = listOf(LibraryDetail.RemotePlaylist(pl)) },
                                onUnpinRemotePlaylist = { pl -> state.togglePinRemotePlaylist(pl) },
                                onUnpinRemoteAlbum = { al -> state.togglePinRemoteAlbum(al) },
                                onUnpinLocalPlaylist = { pl -> state.togglePinLocalPlaylist(pl) },
                                onUnpinLocalAlbum = { al -> state.togglePinLocalAlbum(al) },
                                onCreatePlaylist = {
                                    state.pendingTrackForNewPlaylist = null
                                    state.showCreatePlaylistDialog = true
                                },
                                onOpenLibraryTab = { tab ->
                                    state.selectedTab = tab
                                    state.detailStack = emptyList()
                                    state.mainSection = MainSection.Library
                                },
                                onViewAllHistory = { state.showPlayHistory = true },
                                onOpenDownloadsManager = { state.showDownloadsManager = true },
                                topPadding = topBarHeightDp,
                            )
                        } else if (state.isRemoteMode) {
                            val remoteRecentCards = remember(
                                state.isRemoteSearchActive,
                                state.showingRemoteOffline,
                                state.effectiveRecentRemote,
                            ) {
                                if (state.isRemoteSearchActive || state.showingRemoteOffline) {
                                    emptyList()
                                } else {
                                    state.effectiveRecentRemote.map { track ->
                                        RecentlyPlayedCardItem(
                                            key = "${track.provider}:${track.id}",
                                            id = track.id,
                                            title = track.title,
                                            artist = track.artist,
                                            artworkUri = track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                                        )
                                    }
                                }
                            }
                            RemoteLibraryContent(
                                tracks = state.displayedRemoteTracks,
                                albums = if (state.isRemoteSearchActive) state.remoteSearchResults.albums else emptyList(),
                                artists = if (state.isRemoteSearchActive) state.remoteSearchResults.artists else emptyList(),
                                playlists = if (state.isRemoteSearchActive) state.remoteSearchResults.playlists else emptyList(),
                                pinnedPlaylistKeys = state.pinnedRemoteKeySet,
                                pinnedAlbumKeys = state.pinnedRemoteAlbumKeySet,
                                downloadedKeys = state.downloadedEntries.keys,
                                downloadingKeys = state.downloadingKeys,
                                favoriteKeys = state.favoriteTrackKeys,
                                onToggleFavoriteTrack = if (state.canUseNetwork) state::toggleRemoteFavorite else null,
                                selectedSearchTab = state.remoteSearchTab,
                                onSelectSearchTab = { state.remoteSearchTab = it },
                                recentItems = remoteRecentCards,
                                isLoading = state.isRemoteBusy,
                                isSearchActive = state.isRemoteSearchActive,
                                errorMessage = if (state.showingRemoteOffline) null else state.remoteError,
                                nowPlayingId = state.nowPlaying?.mediaId,
                                isPlaying = state.isPlaying,
                                resolvingTrackId = state.resolvingRemoteTrackId,
                                showTrackNumbers = state.settings.showTrackNumbers,
                                compactRows = state.settings.compactTrackList,
                                showCovers = state.settings.showListCovers,
                                bottomPadding = listBottomPadding,
                                onRetry = {
                                    if (state.isRemoteSearchActive) {
                                        state.remoteSearchNonce++
                                    } else {
                                        state.remoteRefreshNonce++
                                    }
                                },
                                onRecentTrackClick = { idx ->
                                    state.playRemoteTrack(state.effectiveRecentRemote, idx, toggleIfCurrent = true)
                                },
                                onViewAllHistory = { state.showPlayHistory = true },
                                remoteSortBar = if (!state.isRemoteSearchActive) {
                                    {
                                        LibrarySortRow(
                                            countText = strings.formatTracksCount(state.displayedRemoteTracks.size),
                                            sortLabel = state.remoteSortOption.label(s4),
                                            options = RemoteSortOption.entries.map { it.id to it.label(s4) },
                                            selectedId = state.remoteSortOption.id,
                                            onSelectSort = { chosen ->
                                                val updated = state.settings.copy(remoteSort = chosen)
                                                state.settings = updated
                                                scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                            },
                                        )
                                    }
                                } else {
                                    null
                                },
                                onTrackClick = { idx ->
                                    state.playRemoteTrack(state.displayedRemoteTracks, idx, toggleIfCurrent = true)
                                },
                                onAlbumClick = { album ->
                                    state.detailStack = state.detailStack + LibraryDetail.RemoteAlbum(album)
                                },
                                onTogglePinAlbum = { album -> state.togglePinRemoteAlbum(album) },
                                onArtistClick = { artist ->
                                    state.detailStack = state.detailStack + LibraryDetail.RemoteArtist(artist)
                                },
                                onPlaylistClick = { pl ->
                                    state.detailStack = state.detailStack + LibraryDetail.RemotePlaylist(pl)
                                },
                                onTogglePinPlaylist = { pl -> state.togglePinRemotePlaylist(pl) },
                                onTrackMenuClick = { track -> state.remoteTrackForMenu = track },
                                topPadding = topBarHeightDp,
                            )
                        } else if (state.isSearchFiltering && section == MainSection.Home) {
                            if (!state.hasAudioPermission) {
                                PermissionCard(
                                    onGrantClick = { state.onLaunchPermissions(arrayOf(state.permission)) },
                                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = topBarHeightDp + 12.dp, bottom = 12.dp),
                                )
                            } else if (state.filteredTracks.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = topBarHeightDp, bottom = listBottomPadding),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (state.visibleTracks.isEmpty()) strings.noLocalAudio else strings.noMatchingTracks,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SonoraTextSecondary,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = topBarHeightDp, bottom = listBottomPadding),
                                ) {
                                    itemsIndexed(state.filteredTracks, key = { _, track -> track.id }) { index, track ->
                                        val isCurrent = state.nowPlaying?.mediaId == track.id.toString()
                                        TrackRow(
                                            index = index + 1,
                                            track = track,
                                            showIndex = state.settings.showTrackNumbers,
                                            compact = state.settings.compactTrackList,
                                            showCover = state.settings.showListCovers,
                                            isCurrent = isCurrent,
                                            isPlaying = isCurrent && state.isPlaying,
                                            onClick = { state.playQueue(state.filteredTracks, index, toggleIfCurrent = true) },
                                            onMenuClick = { state.trackForPlaylistDialog = track },
                                        )
                                        if (index < state.filteredTracks.lastIndex) {
                                            HorizontalDivider(
                                                color = SonoraRowDivider,
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(horizontal = 14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                HorizontalPager(
                                    state = state.libraryPagerState,
                                    beyondViewportPageCount = 1,
                                    userScrollEnabled = !state.isSearchFiltering,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(libraryPagerSync.contentModifier),
                                ) { page ->
                                    when (LibraryTab.entries[page]) {
                                        LibraryTab.Tracks -> {
                                            if (!state.hasAudioPermission) {
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    PermissionCard(
                                                        onGrantClick = { state.onLaunchPermissions(arrayOf(state.permission)) },
                                                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = libraryTopPadding + 12.dp, bottom = 12.dp),
                                                    )
                                                }
                                            } else if (state.filteredTracks.isEmpty()) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(top = libraryTopPadding, bottom = listBottomPadding),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = if (state.visibleTracks.isEmpty()) strings.noLocalAudio else strings.noMatchingTracks,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = SonoraTextSecondary,
                                                    )
                                                }
                                            } else {
                                                val showRecentlyPlayed = state.searchQuery.trim().isEmpty() && state.recentTracks.isNotEmpty()
                                                val recentCards = remember(showRecentlyPlayed, state.recentTracks) {
                                                    if (!showRecentlyPlayed) {
                                                        emptyList()
                                                    } else {
                                                        state.recentTracks.map { track ->
                                                            RecentlyPlayedCardItem(
                                                                key = track.id.toString(),
                                                                id = track.id.toString(),
                                                                title = track.title,
                                                                artist = track.artist,
                                                                artworkUri = track.albumArtUri,
                                                            )
                                                        }
                                                    }
                                                }
                                                LazyColumn(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentPadding = PaddingValues(top = libraryTopPadding, bottom = listBottomPadding),
                                                ) {
                                                    item(key = "sort_header") {
                                                        Column {
                                                            LibrarySortRow(
                                                                countText = strings.formatTracksCount(state.filteredTracks.size),
                                                                sortLabel = state.trackSortOption.label(s4),
                                                                options = TrackSortOption.entries.map { it.id to it.label(s4) },
                                                                selectedId = state.trackSortOption.id,
                                                                onSelectSort = { chosen ->
                                                                    val updated = state.settings.copy(trackSort = chosen)
                                                                    state.settings = updated
                                                                    scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                                },
                                                            )
                                                            HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                        }
                                                    }
                                                    if (recentCards.isNotEmpty()) {
                                                        item(key = "recently_played") {
                                                            RecentlyPlayedSection(
                                                                items = recentCards,
                                                                nowPlayingId = state.nowPlaying?.mediaId,
                                                                onItemClick = { idx -> state.playQueue(state.recentTracks, idx, toggleIfCurrent = true) },
                                                                onViewAllClick = { state.showPlayHistory = true },
                                                            )
                                                        }
                                                    }
                                                    itemsIndexed(state.filteredTracks, key = { _, track -> track.id }) { index, track ->
                                                        val isCurrent = state.nowPlaying?.mediaId == track.id.toString()
                                                        TrackRow(
                                                            index = index + 1,
                                                            track = track,
                                                            showIndex = state.settings.showTrackNumbers,
                                                            compact = state.settings.compactTrackList,
                                                            showCover = state.settings.showListCovers,
                                                            isCurrent = isCurrent,
                                                            isPlaying = isCurrent && state.isPlaying,
                                                            onClick = { state.playQueue(state.filteredTracks, index, toggleIfCurrent = true) },
                                                            onMenuClick = { state.trackForPlaylistDialog = track },
                                                        )
                                                        if (index < state.filteredTracks.lastIndex) {
                                                            HorizontalDivider(
                                                                color = SonoraRowDivider,
                                                                thickness = 0.5.dp,
                                                                modifier = Modifier.padding(horizontal = 14.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        LibraryTab.Albums -> {
                                            if (!state.hasAudioPermission) {
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    PermissionCard(
                                                        onGrantClick = { state.onLaunchPermissions(arrayOf(state.permission)) },
                                                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = libraryTopPadding + 12.dp, bottom = 12.dp),
                                                    )
                                                }
                                            } else {
                                                AlbumsGrid(
                                                    albums = state.filteredAlbums,
                                                    bottomPadding = listBottomPadding,
                                                    onAlbumClick = { album -> state.detailStack = listOf(LibraryDetail.Album(album.key)) },
                                                    topPadding = libraryTopPadding,
                                                    header = {
                                                        Column {
                                                            LibrarySortRow(
                                                                countText = strings.formatAlbumsCount(state.filteredAlbums.size),
                                                                sortLabel = state.albumSortOption.label(s4),
                                                                options = AlbumSortOption.entries.map { it.id to it.label(s4) },
                                                                selectedId = state.albumSortOption.id,
                                                                onSelectSort = { chosen ->
                                                                    val updated = state.settings.copy(albumSort = chosen)
                                                                    state.settings = updated
                                                                    scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                                },
                                                                horizontalPadding = 0.dp,
                                                            )
                                                            HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                        }
                                                    },
                                                )
                                            }
                                        }

                                        LibraryTab.Artists -> {
                                            if (!state.hasAudioPermission) {
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    PermissionCard(
                                                        onGrantClick = { state.onLaunchPermissions(arrayOf(state.permission)) },
                                                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = libraryTopPadding + 12.dp, bottom = 12.dp),
                                                    )
                                                }
                                            } else {
                                                ArtistsList(
                                                    artists = state.filteredArtists,
                                                    bottomPadding = listBottomPadding,
                                                    onArtistClick = { artist -> state.detailStack = listOf(LibraryDetail.Artist(artist.key)) },
                                                    topPadding = libraryTopPadding,
                                                    header = {
                                                        Column {
                                                            LibrarySortRow(
                                                                countText = "${state.filteredArtists.size} ${strings.libraryTabArtists}",
                                                                sortLabel = state.artistSortOption.label(s4),
                                                                options = ArtistSortOption.entries.map { it.id to it.label(s4) },
                                                                selectedId = state.artistSortOption.id,
                                                                onSelectSort = { chosen ->
                                                                    val updated = state.settings.copy(artistSort = chosen)
                                                                    state.settings = updated
                                                                    scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                                },
                                                            )
                                                            HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                        }
                                                    },
                                                )
                                            }
                                        }

                                        LibraryTab.Playlists -> {
                                            PlaylistsTab(
                                                playlists = state.filteredPlaylists,
                                                trackByUri = state.trackByUri,
                                                trackById = state.trackById,
                                                bottomPadding = listBottomPadding,
                                                onCreateClick = {
                                                    state.pendingTrackForNewPlaylist = null
                                                    state.showCreatePlaylistDialog = true
                                                },
                                                onPlaylistClick = { pl -> state.detailStack = listOf(LibraryDetail.Playlist(pl.id)) },
                                                onDeleteClick = { pl ->
                                                    scope.launch {
                                                        val updatedPins = withContext(Dispatchers.IO) {
                                                            if (deletePlaylist(dataDir, pl.id)) {
                                                                PinnedPlaylistsStore.removeLocal(context, pl.id)
                                                            } else {
                                                                null
                                                            }
                                                        }
                                                        if (updatedPins != null) {
                                                            state.pinnedLocalIds = updatedPins
                                                        }
                                                        state.refreshPlaylists()
                                                    }
                                                },
                                                smartPlaylists = state.smartPlaylists,
                                                allTracks = state.visibleTracks,
                                                playCounts = state.playCounts,
                                                onCreateSmartClick = {
                                                    state.editingSmartPlaylist = null
                                                    state.showSmartPlaylistEditor = true
                                                },
                                                onSmartPlaylistClick = { sm ->
                                                    state.detailStack = listOf(LibraryDetail.SmartPlaylist(sm.id))
                                                },
                                                onEditSmartClick = { sm ->
                                                    state.editingSmartPlaylist = sm
                                                    state.showSmartPlaylistEditor = true
                                                },
                                                onDeleteSmartClick = { sm ->
                                                    scope.launch {
                                                        state.smartPlaylists = withContext(Dispatchers.IO) {
                                                            SmartPlaylistsStore.delete(context, sm.id)
                                                        }
                                                    }
                                                },
                                                topPadding = libraryTopPadding,
                                                header = {
                                                    Column {
                                                        LibrarySortRow(
                                                            countText = "${state.filteredPlaylists.size + state.smartPlaylists.size} ${strings.libraryTabPlaylists}",
                                                            sortLabel = state.playlistSortOption.label(s4),
                                                            options = PlaylistSortOption.entries.map { it.id to it.label(s4) },
                                                            selectedId = state.playlistSortOption.id,
                                                            onSelectSort = { chosen ->
                                                                val updated = state.settings.copy(playlistSort = chosen)
                                                                state.settings = updated
                                                                scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                            },
                                                        )
                                                        HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }

                                if (!state.isSearchFiltering) {
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .onSizeChanged {
                                                if (it.height > 0) tabStripHeightPx = it.height.toFloat()
                                            }
                                            .graphicsLayer {
                                                translationY = topBarHeightPx + headerOffsetPx
                                                val extra = (headerOffsetPx + topBarHeightPx).coerceAtMost(0f)
                                                alpha = if (tabStripHeightPx > 0f) {
                                                    (1f + extra / tabStripHeightPx).coerceIn(0f, 1f)
                                                } else {
                                                    1f
                                                }
                                            }
                                            .background(SonoraBg),
                                    ) {
                                        LibraryTabStrip(
                                            selectedTab = state.selectedTab,
                                            onSelectTab = { tab ->
                                                state.selectedTab = tab
                                                state.detailStack = emptyList()
                                            },
                                            pageProgressProvider = libraryPagerSync.progressProvider,
                                            modifier = Modifier.padding(
                                                start = 14.dp,
                                                end = 10.dp,
                                                top = 10.dp,
                                                bottom = 10.dp,
                                            ),
                                        )
                                        HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .onSizeChanged {
                            if (it.height > 0) topBarHeightPx = it.height.toFloat()
                        }
                        .graphicsLayer {
                            translationY = headerOffsetPx
                            alpha = if (topBarHeightPx > 0f) {
                                (1f + headerOffsetPx / topBarHeightPx).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        }
                        .background(SonoraBg),
                ) {
                    LibraryTopBar(
                        searchQuery = state.searchQuery,
                        searchExpanded = state.searchExpanded,
                        onExpandSearch = { state.searchExpanded = true },
                        onCollapseSearch = {
                            state.searchQuery = ""
                            state.searchExpanded = false
                        },
                        onSearchQueryChange = { state.searchQuery = it },
                        searchPlaceholder = if (state.isRemoteMode) {
                            strings.searchProviderPlaceholder(state.activeProvider.displayName)
                        } else {
                            strings.searchPlaceholder
                        },
                        isRefreshing = state.isRefreshing,
                        hasUpdateAvailable = state.updateStatus is AppUpdateStatus.Available ||
                            state.updateStatus is AppUpdateStatus.ReadyToInstall,
                        activeDownloadCount = state.activeDownloads.size,
                        onDownloadsClick = { state.showDownloadsManager = true },
                        onRefreshClick = {
                            if (state.isRemoteMode) {
                                if (state.canUseNetwork && !state.isRemoteBusy && !state.remotePlaylistsLoading) {
                                    if (state.isRemoteSearchActive) {
                                        state.remoteSearchNonce++
                                    } else {
                                        state.pendingFavoriteRemoval?.let { pending ->
                                            state.pendingFavoriteRemoval = null
                                            scope.launch { state.commitFavoriteRemoval(pending, restoreOnFailure = false) }
                                        }
                                        state.remoteRefreshNonce++
                                    }
                                }
                            } else if (state.isOnlineAuthorized && !state.settings.offlineMode && state.isNetworkOnline) {
                                state.isLocalFallback = false
                            } else if (!state.isLocalRefreshing) {
                                if (state.hasAudioPermission) {
                                    state.localRefreshNonce++
                                } else {
                                    state.onLaunchPermissions(arrayOf(state.permission))
                                }
                            }
                        },
                        onSettingsClick = { state.showSettings = true },
                    )
                    HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            AnimatedVisibility(
                visible = state.nowPlaying != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .then(if (showBottomNav) Modifier else Modifier.navigationBarsPadding())
                    .padding(
                        start = 10.dp,
                        end = 10.dp,
                        top = 4.dp,
                        bottom = if (showBottomNav) 6.dp else 8.dp,
                    ),
            ) {
                state.nowPlaying?.let { current ->
                    MiniPlayer(
                        state = current,
                        isPlaying = state.isPlaying,
                        progressProvider = {
                            if (state.durationMs > 0L) {
                                (state.positionMsState.longValue.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                        },
                        artworkAlphaProvider = {
                            val hide = state.isNowPlayingMounted &&
                                state.nowPlayingTab == NowPlayingTab.Artwork &&
                                state.miniPlayerArtBounds != null &&
                                state.playerExpandAnim.value > 0.005f
                            if (hide) 0f else 1f
                        },
                        onArtworkBoundsChanged = { bounds ->
                            if (bounds.width > 1f && bounds.height > 1f) {
                                state.miniPlayerArtBounds = bounds
                            }
                        },
                        onOpenNowPlaying = { state.showNowPlaying = true },
                        onDismiss = state::dismissActiveTrack,
                        onPrevious = state::skipPreviousTrack,
                        onTogglePlayPause = {
                            val mc = state.controller ?: return@MiniPlayer
                            if (mc.isPlaying) mc.pause() else mc.play()
                        },
                        onNext = state::skipNextTrack,
                    )
                }
            }
            if (showBottomNav) {
                SonoraBottomBar(
                    selectedSection = state.mainSection,
                    onSelectSection = { section ->
                        if (section != state.mainSection || state.detailStack.isNotEmpty() || state.searchQuery.isNotEmpty() || state.searchExpanded) {
                            state.mainSection = section
                            state.detailStack = emptyList()
                            state.searchQuery = ""
                            state.searchExpanded = false
                        }
                    },
                )
            }
        }
    }
}
