package io.github.pzwt4cc.sonora_android

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.snapshotFlow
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
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.remoteAlbumPinKey
import io.github.pzwt4cc.sonora_android.data.remotePlaylistPinKey
import io.github.pzwt4cc.sonora_android.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.removeTrackFromPlaylist
import uniffi.sonora_ffi.removeTracksFromPlaylist

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.unit.Dp

@Composable
internal fun SonoraMainContent(state: SonoraAppState) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir
    val strings = state.strings
    val s4 = state.s4
    val s5 = state.s5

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
        val selectionExtraPadding = if (state.hasTrackSelection) 108.dp else 0.dp
        val listBottomPadding = selectionExtraPadding + when {
            showBottomNav && state.nowPlaying != null -> navBarInset + 40.dp + 60.dp
            showBottomNav -> navBarInset + 40.dp + 10.dp
            state.nowPlaying != null -> navBarInset + 60.dp + 12.dp
            else -> navBarInset + 16.dp
        }
        val detail = state.activeDetail
        if (detail != null) {
            SonoraDetailScreen(
                state = state,
                detail = detail,
                listBottomPadding = listBottomPadding,
            )
        } else {
            val density = LocalDensity.current
            var topBarHeightPx by remember { mutableFloatStateOf(with(density) { 56.dp.toPx() }) }
            var tabStripHeightPx by remember { mutableFloatStateOf(with(density) { 68.dp.toPx() }) }
            val isSearchingView = state.searchExpanded || state.isSearchFiltering
            val showSourceSwitch = state.isRemoteMode && !state.isYoutubeGuest && state.mainSection == MainSection.Library && !isSearchingView
            val hasLibraryTabs = state.viewingLocalLibrary && state.mainSection == MainSection.Library && !isSearchingView
            val hasHeaderStrip = showSourceSwitch || hasLibraryTabs
            val totalHeaderHeightPx = topBarHeightPx + if (hasHeaderStrip) tabStripHeightPx else 0f
            val canCollapseHeader = !state.searchExpanded && totalHeaderHeightPx > 0f
            var headerOffsetPx by remember { mutableFloatStateOf(0f) }
            var snapHeaderJob by remember { mutableStateOf<Job?>(null) }
            var searchSwipeStartOffset by remember { mutableStateOf<Float?>(null) }

            val currentCanCollapse by rememberUpdatedState(canCollapseHeader)
            val currentHasLibraryTabs by rememberUpdatedState(hasHeaderStrip)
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

            LaunchedEffect(state.mainSection, state.selectedTab, state.remoteSearchTab, state.searchExpanded, state.isRemoteMode, state.showLocalInRemote, state.isSearchFiltering) {
                if (headerOffsetPx != 0f) {
                    animateHeaderTo(0f)
                }
            }

            LaunchedEffect(state.libraryPagerState, state.showLocalLibraryPager) {
                if (!state.showLocalLibraryPager) return@LaunchedEffect
                var startPage: Float? = null
                var startOffset = 0f
                snapshotFlow {
                    Triple(
                        state.libraryPagerState.isScrollInProgress,
                        state.libraryPagerState.currentPage,
                        state.libraryPagerState.currentPageOffsetFraction,
                    )
                }.collect { (scrolling, page, fraction) ->
                    if (!scrolling) {
                        startPage = null
                        return@collect
                    }
                    val pos = page + fraction
                    val origin = startPage ?: pos.also {
                        startPage = it
                        startOffset = headerOffsetPx
                        if (startOffset < 0f) snapHeaderJob?.cancel()
                    }
                    if (startOffset < 0f) {
                        val progress = abs(pos - origin).coerceIn(0f, 1f)
                        headerOffsetPx = startOffset * (1f - progress)
                    }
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
            val libraryTopPadding = topBarHeightDp + if (hasHeaderStrip) tabStripHeightDp else 0.dp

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
                        if (section == MainSection.Home) {
                            SonoraHomeSection(
                                state = state,
                                topBarHeightDp = topBarHeightDp,
                                listBottomPadding = listBottomPadding,
                            )
                        } else if (!state.viewingLocalLibrary) {
                            SonoraRemoteLibrarySection(
                                state = state,
                                libraryTopPadding = libraryTopPadding,
                                listBottomPadding = listBottomPadding,
                            )
                        } else {
                            SonoraLocalLibraryPager(
                                state = state,
                                isSearchingView = isSearchingView,
                                libraryPagerSync = libraryPagerSync,
                                libraryTopPadding = libraryTopPadding,
                                listBottomPadding = listBottomPadding,
                            )
                        }
                        AnimatedVisibility(
                            visible = isSearchingView,
                            enter = fadeIn(animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)),
                            exit = fadeOut(animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(SonoraBg)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {},
                            ) {
                                if (!state.viewingLocalLibrary) {
                            if (!state.isSearchFiltering) {
                                SearchHistoryView(
                                    queries = state.searchHistory,
                                    prompt = s5.searchPromptProvider(state.activeProvider.displayName),
                                    onSelectQuery = { selected ->
                                        state.searchQuery = selected
                                        state.recordSearchQuery(selected)
                                    },
                                    onRemoveQuery = state::removeSearchHistoryItem,
                                    onClearAll = state::clearSearchHistory,
                                    genres = emptyList(),
                                    genresTitle = s5.genresAndMoodsTitle,
                                    onOpenGenre = { genre -> state.detailStack = state.detailStack + LibraryDetail.RemoteGenre(genre) },
                                    topPadding = topBarHeightDp,
                                    bottomPadding = listBottomPadding,
                                )
                            } else {
                                RemoteLibraryContent(
                                    tracks = state.displayedRemoteTracks,
                                    albums = if (state.showingOnlineLibrary) state.remoteSearchResults.albums else emptyList(),
                                    artists = if (state.showingOnlineLibrary) state.remoteSearchResults.artists else emptyList(),
                                    playlists = if (state.showingOnlineLibrary) state.remoteSearchResults.playlists else emptyList(),
                                    pinnedPlaylistKeys = state.pinnedRemoteKeySet,
                                    pinnedAlbumKeys = state.pinnedRemoteAlbumKeySet,
                                    downloadedKeys = state.downloadedEntries.keys,
                                    downloadingKeys = state.downloadingKeys,
                                    favoriteKeys = state.favoriteTrackKeys,
                                    onToggleFavoriteTrack = if (state.canUseNetwork && !state.isYoutubeGuest) state::toggleRemoteFavorite else null,
                                    selectedSearchTab = state.remoteSearchTab,
                                    onSelectSearchTab = { state.remoteSearchTab = it },
                                    recentItems = emptyList(),
                                    isLoading = state.isRemoteBusy,
                                    isSearchActive = state.showingOnlineLibrary,
                                    errorMessage = if (state.showingRemoteOffline) null else state.remoteError,
                                    nowPlayingId = state.nowPlaying?.mediaId,
                                    isPlaying = state.isPlaying,
                                    resolvingTrackId = state.resolvingRemoteTrackId,
                                    showTrackNumbers = state.settings.showTrackNumbers,
                                    compactRows = state.settings.compactTrackList,
                                    showCovers = state.settings.showListCovers,
                                    bottomPadding = listBottomPadding,
                                    onRetry = { state.remoteSearchNonce++ },
                                    onRecentTrackClick = {},
                                    remoteSortBar = null,
                                    onTrackClick = { idx ->
                                        state.recordSearchQuery(state.searchQuery)
                                        state.playRemoteTrack(state.displayedRemoteTracks, idx, toggleIfCurrent = true)
                                    },
                                    onAlbumClick = { album ->
                                        state.recordSearchQuery(state.searchQuery)
                                        state.detailStack = state.detailStack + LibraryDetail.RemoteAlbum(album)
                                    },
                                    onTogglePinAlbum = { album -> state.togglePinRemoteAlbum(album) },
                                    onArtistClick = { artist ->
                                        state.recordSearchQuery(state.searchQuery)
                                        state.detailStack = state.detailStack + LibraryDetail.RemoteArtist(artist)
                                    },
                                    onPlaylistClick = { pl ->
                                        state.recordSearchQuery(state.searchQuery)
                                        state.detailStack = state.detailStack + LibraryDetail.RemotePlaylist(pl)
                                    },
                                    onTogglePinPlaylist = { pl -> state.togglePinRemotePlaylist(pl) },
                                    onTrackMenuClick = { track -> state.remoteTrackForMenu = track },
                                    selectedTrackKeys = state.selectedRemoteTrackKeys,
                                    onToggleSelectTrack = state::toggleSelectRemoteTrack,
                                    topPadding = topBarHeightDp,
                                    headerTranslationY = { headerOffsetPx },
                                    onHeaderSwipeProgress = { progress ->
                                        if (progress == null) {
                                            searchSwipeStartOffset = null
                                        } else {
                                            val start = searchSwipeStartOffset ?: headerOffsetPx.also {
                                                searchSwipeStartOffset = it
                                                if (it < 0f) snapHeaderJob?.cancel()
                                            }
                                            if (start < 0f) {
                                                headerOffsetPx = start * (1f - progress.coerceIn(0f, 1f))
                                            }
                                        }
                                    },
                                )
                            }
                                } else {
                            if (!state.hasAudioPermission) {
                                PermissionCard(
                                    onGrantClick = { state.onLaunchPermissions(arrayOf(state.permission)) },
                                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = topBarHeightDp + 12.dp, bottom = 12.dp),
                                )
                            } else if (!state.isSearchFiltering) {
                                SearchHistoryView(
                                    queries = state.searchHistory,
                                    prompt = s5.searchPromptLocal,
                                    onSelectQuery = { selected ->
                                        state.searchQuery = selected
                                        state.recordSearchQuery(selected)
                                    },
                                    onRemoveQuery = state::removeSearchHistoryItem,
                                    onClearAll = state::clearSearchHistory,
                                    topPadding = topBarHeightDp,
                                    bottomPadding = listBottomPadding,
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
                                            selected = track.id in state.selectedLocalTrackIds,
                                            onClick = {
                                                if (state.selectedLocalTrackIds.isNotEmpty()) {
                                                    state.toggleSelectLocalTrack(track)
                                                } else {
                                                    state.recordSearchQuery(state.searchQuery)
                                                    state.playQueue(state.filteredTracks, index, toggleIfCurrent = true)
                                                }
                                            },
                                            onLongClick = { state.toggleSelectLocalTrack(track) },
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
                            }
                        }
                        if (hasHeaderStrip && section == MainSection.Library) {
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
                                if (showSourceSwitch) {
                                    LibrarySourceSwitch(
                                        providerLabel = state.activeProvider.displayName,
                                        onDeviceLabel = s5.onDeviceTab,
                                        showLocal = state.showLocalInRemote,
                                        onSelectLocal = { isLocal ->
                                            state.showLocalInRemote = isLocal
                                            state.detailStack = emptyList()
                                            state.clearTrackSelection()
                                        },
                                        modifier = Modifier.padding(
                                            start = 14.dp,
                                            end = 10.dp,
                                            top = 10.dp,
                                            bottom = if (hasLibraryTabs) 0.dp else 10.dp,
                                        ),
                                    )
                                }
                                if (hasLibraryTabs) {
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
                                            top = if (showSourceSwitch) 8.dp else 10.dp,
                                            bottom = 10.dp,
                                        ),
                                    )
                                }
                                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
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
                        onExpandSearch = {
                            state.clearTrackSelection()
                            if (state.viewingLocalLibrary) {
                                state.detailStack = emptyList()
                                state.selectedTab = LibraryTab.Tracks
                                state.mainSection = MainSection.Library
                            }
                            state.searchExpanded = true
                        },
                        onCollapseSearch = {
                            state.searchQuery = ""
                            state.searchExpanded = false
                        },
                        onHideSearchInput = {
                            state.searchExpanded = false
                        },
                        onSearchQueryChange = { state.searchQuery = it },
                        onSearchSubmit = { q -> state.recordSearchQuery(q) },
                        searchPlaceholder = if (!state.viewingLocalLibrary) {
                            strings.searchProviderPlaceholder(state.activeProvider.displayName)
                        } else {
                            strings.searchPlaceholder
                        },
                        isRefreshing = state.isRefreshing,
                        hasUpdateAvailable = state.updateStatus is AppUpdateStatus.Available ||
                            state.updateStatus is AppUpdateStatus.ReadyToInstall,
                        activeDownloadCount = state.activeDownloads.size,
                        hasSignedInAccount = state.isOnlineAuthorized,
                        onAccountClick = { state.showAccountScreen = true },
                        onDownloadsClick = { state.showDownloadsManager = true },
                        onRefreshClick = {
                            if (!state.viewingLocalLibrary) {
                                if (state.canUseNetwork && !state.isRemoteBusy && !state.remotePlaylistsLoading) {
                                    if (state.isRemoteSearchActive) {
                                        state.remoteSearchNonce++
                                    } else {
                                        val pending = state.pendingFavoriteRemoval
                                        if (pending != null) {
                                            state.pendingFavoriteRemoval = null
                                            scope.launch {
                                                state.commitFavoriteRemoval(pending, restoreOnFailure = false)
                                                state.remoteRefreshNonce++
                                            }
                                        } else {
                                            state.remoteRefreshNonce++
                                        }
                                    }
                                }
                            } else if (!state.showLocalInRemote && state.isOnlineAuthorized && !state.settings.offlineMode && state.isNetworkOnline) {
                                state.isLocalFallback = false
                            } else if (!state.isLocalRefreshing) {
                                if (state.hasAudioPermission) {
                                    state.localRefreshNonce++
                                } else {
                                    state.onLaunchPermissions(arrayOf(state.permission))
                                }
                            }
                        },
                        onSettingsClick = {
                            state.openSettingsOnAbout = false
                            state.showSettings = true
                        },
                    )
                    if (!state.searchExpanded) {
                        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
                    }
                }
            }
        }


        SonoraBottomDock(
            state = state,
            showBottomNav = showBottomNav,
        )
    }
}

@Composable
private fun SonoraHomeSection(
    state: SonoraAppState,
    topBarHeightDp: Dp,
    listBottomPadding: Dp,
) {
    val scope = state.scope
    val s5 = state.s5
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
        favoriteRemoteAlbums = if (state.showingOnlineLibrary) state.favoriteRemoteAlbums else emptyList(),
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
        onOpenRemoteArtist = { ar -> state.detailStack = listOf(LibraryDetail.RemoteArtist(ar)) },
        onRemoteTrackMenu = { track -> state.remoteTrackForMenu = track },
        onLocalTrackMenu = { track -> state.trackForPlaylistDialog = track },
        onOpenLocalPlaylist = { pl -> state.detailStack = listOf(LibraryDetail.Playlist(pl.id)) },
        onCreateRemotePlaylist = if (state.canUseNetwork && !state.isYoutubeGuest &&
            state.activeProvider.slug in FAVORITE_PROVIDERS
        ) {
            {
                state.pendingRemoteTrackIdsForNewPlaylist = null
                state.showCreateRemotePlaylistDialog = true
            }
        } else {
            null
        },
        onOpenRemotePlaylist = { pl -> state.detailStack = listOf(LibraryDetail.RemotePlaylist(pl)) },
        onUnpinRemotePlaylist = { pl -> state.togglePinRemotePlaylist(pl) },
        onUnpinRemoteAlbum = { al -> state.togglePinRemoteAlbum(al) },
        onUnpinLocalPlaylist = { pl -> state.togglePinLocalPlaylist(pl) },
        onUnpinLocalAlbum = { al -> state.togglePinLocalAlbum(al) },
        onCreatePlaylist = {
            state.pendingTrackForNewPlaylist = null
            state.pendingTracksForNewPlaylist = null
            state.showCreatePlaylistDialog = true
        },
        onOpenLibraryTab = { tab ->
            state.selectedTab = tab
            state.detailStack = emptyList()
            state.mainSection = MainSection.Library
        },
        onOpenDownloadsManager = { state.showDownloadsManager = true },
        radioStations = state.radioStations,
        onPlayRadioStation = state::playRadioStation,
        onOpenRadioManager = { state.showRadioOverlay = true },
        remoteGenres = if (state.showingOnlineLibrary) state.remoteGenres else emptyList(),
        remoteHomeSections = if (state.showingOnlineLibrary) state.remoteHomeSections else emptyList(),
        onOpenGenre = { genre -> state.detailStack = listOf(LibraryDetail.RemoteGenre(genre)) },
        serverSmartPlaylists = if (state.showingOnlineLibrary && state.activeProvider == MusicProviderOption.Subsonic) {
            state.serverSmartPlaylists
        } else {
            emptyList()
        },
        showServerSmartSection = state.showingOnlineLibrary &&
            state.activeProvider == MusicProviderOption.Subsonic &&
            state.serverSmartSupported,
        onOpenServerSmartPlaylist = { sp ->
            state.detailStack = listOf(
                LibraryDetail.RemotePlaylist(
                    RemotePlaylist(
                        id = sp.id,
                        title = sp.name,
                        subtitle = sp.comment,
                        trackCount = sp.songCount,
                        artworkUrl = null,
                        provider = "subsonic",
                    ),
                ),
            )
        },
        onCreateServerSmartPlaylist = {
            state.editingServerSmartPlaylist = null
            state.showServerSmartEditor = true
        },
        onEditServerSmartPlaylist = { sp ->
            state.editingServerSmartPlaylist = sp
            state.showServerSmartEditor = true
        },
        onDeleteServerSmartPlaylist = { sp ->
            state.pendingPlaylistDelete = PendingPlaylistDelete.ServerSmart(sp)
        },
        topPadding = topBarHeightDp,
    )
}

@Composable
private fun SonoraRemoteLibrarySection(
    state: SonoraAppState,
    libraryTopPadding: Dp,
    listBottomPadding: Dp,
) {
    val context = state.context
    val scope = state.scope
    val strings = state.strings
    val s4 = state.s4
    val s5 = state.s5
    val remoteRecentCards = remember(
        state.showingRemoteOffline,
        state.effectiveRecentRemote,
    ) {
        if (state.showingRemoteOffline) {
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
        albums = emptyList(),
        artists = emptyList(),
        playlists = emptyList(),
        pinnedPlaylistKeys = state.pinnedRemoteKeySet,
        pinnedAlbumKeys = state.pinnedRemoteAlbumKeySet,
        downloadedKeys = state.downloadedEntries.keys,
        downloadingKeys = state.downloadingKeys,
        favoriteKeys = state.favoriteTrackKeys,
        onToggleFavoriteTrack = if (state.canUseNetwork && !state.isYoutubeGuest) state::toggleRemoteFavorite else null,
        selectedSearchTab = state.remoteSearchTab,
        onSelectSearchTab = { state.remoteSearchTab = it },
        recentItems = remoteRecentCards,
        isLoading = state.isRemoteBusy,
        isSearchActive = false,
        errorMessage = if (state.showingRemoteOffline) null else state.remoteError,
        emptyMessage = if (state.isYoutubeGuest && !state.showingRemoteOffline) s5.youtubeGuestHint else null,
        nowPlayingId = state.nowPlaying?.mediaId,
        isPlaying = state.isPlaying,
        resolvingTrackId = state.resolvingRemoteTrackId,
        showTrackNumbers = state.settings.showTrackNumbers,
        compactRows = state.settings.compactTrackList,
        showCovers = state.settings.showListCovers,
        bottomPadding = listBottomPadding,
        onRetry = { state.remoteRefreshNonce++ },
        onRecentTrackClick = { idx ->
            state.playRemoteTrack(state.effectiveRecentRemote, idx, toggleIfCurrent = true)
        },
        remoteSortBar = {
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
        selectedTrackKeys = state.selectedRemoteTrackKeys,
        onToggleSelectTrack = state::toggleSelectRemoteTrack,
        topPadding = libraryTopPadding,
    )
}

private class SelectionBarSnapshot(
    var count: Int = 0,
    var allSelected: Boolean = false,
    var showAddToPlaylist: Boolean = false,
    var showRemoveFromPlaylist: Boolean = false,
)

@Composable
private fun BoxScope.SonoraBottomDock(
    state: SonoraAppState,
    showBottomNav: Boolean,
) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir
    val strings = state.strings
    val s5 = state.s5
    val detail = state.activeDetail
    val detailAlbum = (detail as? LibraryDetail.Album)?.let { d -> state.albums.find { it.key == d.key } }
    val detailArtist = (detail as? LibraryDetail.Artist)?.let { d -> state.artists.find { it.key == d.key } }
    val detailPlaylist = (detail as? LibraryDetail.Playlist)?.let { d -> state.playlists.find { it.id == d.id } }
    val detailSmartPlaylist = (detail as? LibraryDetail.SmartPlaylist)?.let { d -> state.smartPlaylists.find { it.id == d.id } }
    val detailRemotePlaylist = (detail as? LibraryDetail.RemotePlaylist)?.playlist
    val detailRemoteAlbum = (detail as? LibraryDetail.RemoteAlbum)?.album
    val detailRemoteArtist = (detail as? LibraryDetail.RemoteArtist)?.artist
    val detailPlaylistTracks = remember(detailPlaylist, state.trackByUri, state.trackById) {
        detailPlaylist?.let { resolvePlaylistTracks(it, state.trackByUri, state.trackById) } ?: emptyList()
    }
    val detailSmartTracks = remember(detailSmartPlaylist, state.visibleTracks, state.playCounts) {
        detailSmartPlaylist?.let { SmartPlaylistsStore.evaluate(it, state.visibleTracks, state.playCounts) } ?: emptyList()
    }
    val selectionSnapshot = remember { SelectionBarSnapshot() }
    val dockEaseOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val renderSelectionBar: @Composable () -> Unit = {
        val isLocalSelection = state.selectedLocalTrackIds.isNotEmpty()
        val localPool = when {
            detailAlbum != null -> detailAlbum.tracks
            detailArtist != null -> detailArtist.tracks
            detailPlaylist != null -> detailPlaylistTracks
            detailSmartPlaylist != null -> detailSmartTracks
            else -> state.filteredTracks
        }
        val remotePool = when {
            detailRemotePlaylist != null || detailRemoteAlbum != null || detailRemoteArtist != null ->
                state.activeRemoteDetailTracks
            else -> state.displayedRemoteTracks
        }
        val selectedLocal = remember(localPool, state.visibleTracks, state.selectedLocalTrackIds) {
            if (state.selectedLocalTrackIds.isEmpty()) {
                emptyList()
            } else {
                val inPool = localPool.filter { it.id in state.selectedLocalTrackIds }
                inPool.ifEmpty { state.visibleTracks.filter { it.id in state.selectedLocalTrackIds } }
            }
        }
        val selectedRemote = remember(state.selectedRemoteTracks) {
            state.selectedRemoteTracks.values.toList()
        }
        val selectedCount = if (isLocalSelection) selectedLocal.size else selectedRemote.size
        val allSelected = if (isLocalSelection) {
            localPool.isNotEmpty() && localPool.all { it.id in state.selectedLocalTrackIds }
        } else {
            remotePool.isNotEmpty() && remotePool.all { "${it.provider}:${it.id}" in state.selectedRemoteTracks }
        }
        val showAddToPlaylist = isLocalSelection && selectedLocal.isNotEmpty()
        val showRemoveFromPlaylist = showAddToPlaylist && detailPlaylist != null
        if (selectedCount > 0) {
            selectionSnapshot.count = selectedCount
            selectionSnapshot.allSelected = allSelected
            selectionSnapshot.showAddToPlaylist = showAddToPlaylist
            selectionSnapshot.showRemoveFromPlaylist = showRemoveFromPlaylist
        }
        MultiSelectActionBar(
            selectedCount = selectionSnapshot.count,
            allSelected = selectionSnapshot.allSelected,
            modifier = Modifier.navigationBarsPadding(),
            onClear = state::clearTrackSelection,
            onSelectAll = {
                if (selectedCount == 0) return@MultiSelectActionBar
                if (isLocalSelection) {
                    state.selectedLocalTrackIds = localPool.mapTo(LinkedHashSet()) { it.id }
                } else {
                    state.selectedRemoteTracks = remotePool.associateByTo(LinkedHashMap()) {
                        "${it.provider}:${it.id}"
                    }
                }
            },
            onPlayNext = {
                if (selectedCount == 0) return@MultiSelectActionBar
                if (isLocalSelection) {
                    state.playNextLocalBatch(selectedLocal)
                } else {
                    state.playNextRemoteBatch(selectedRemote)
                }
                state.clearTrackSelection()
            },
            onAddToQueue = {
                if (selectedCount == 0) return@MultiSelectActionBar
                if (isLocalSelection) {
                    state.addToQueueLocalBatch(selectedLocal)
                } else {
                    state.addToQueueRemoteBatch(selectedRemote)
                }
                state.clearTrackSelection()
            },
            onAddToPlaylist = if (selectionSnapshot.showAddToPlaylist) {
                { if (selectedLocal.isNotEmpty()) state.batchAddToPlaylistTracks = selectedLocal }
            } else {
                null
            },
            onRemoveFromPlaylist = if (selectionSnapshot.showRemoveFromPlaylist) {
                {
                    val targetPlaylist = detailPlaylist ?: return@MultiSelectActionBar
                    if (selectedLocal.isEmpty()) return@MultiSelectActionBar
                    val targetPlaylistId = targetPlaylist.id
                    val toRemove = selectedLocal
                    state.clearTrackSelection()
                    scope.launch {
                        val removed = withContext(Dispatchers.IO) {
                            val ids = buildList(toRemove.size * 2) {
                                toRemove.forEach { tr ->
                                    add(tr.contentUri.toString())
                                    add(tr.id.toString())
                                }
                            }
                            removeTracksFromPlaylist(dataDir, targetPlaylistId, ids)
                        }
                        state.refreshPlaylists()
                        Toast.makeText(
                            context,
                            s5.removedCountFromPlaylist(removed.toInt().coerceAtLeast(toRemove.size)),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            } else {
                null
            },
        )
    }
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .onSizeChanged { state.bottomChromeHeightPx = it.height },
        contentAlignment = Alignment.BottomCenter,
    ) {
        val playerBarIsland = state.settings.playerBarIsland
        AnimatedVisibility(
            visible = !state.hasTrackSelection,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                initialOffsetY = { (it * 0.28f).toInt() },
            ) + fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                targetOffsetY = { (it * 0.28f).toInt() },
            ) + fadeOut(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = state.nowPlaying != null,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 220, easing = dockEaseOut),
                        initialOffsetY = { it },
                    ) + fadeIn(animationSpec = tween(durationMillis = 180, easing = dockEaseOut)),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        targetOffsetY = { it },
                    ) + fadeOut(animationSpec = tween(durationMillis = 130)),
                    modifier = if (playerBarIsland) {
                        Modifier
                            .then(if (showBottomNav) Modifier else Modifier.navigationBarsPadding())
                            .padding(
                                start = 10.dp,
                                end = 10.dp,
                                top = 4.dp,
                                bottom = if (showBottomNav) 6.dp else 8.dp,
                            )
                    } else {
                        Modifier
                    },
                ) {
                    state.nowPlaying?.let { current ->
                        val isRadio = current.mediaId.startsWith("radio:")
                        val activeFavoriteRemote = state.activeRemoteQueue.getOrNull(state.activeRemoteIndex)
                            ?.takeIf { !isRadio && it.provider in FAVORITE_PROVIDERS }
                        MiniPlayer(
                            state = current,
                            isIsland = playerBarIsland,
                            bottomNavInset = !playerBarIsland && !showBottomNav,
                            isFavorite = activeFavoriteRemote != null &&
                                favoriteTrackKey(activeFavoriteRemote.provider, activeFavoriteRemote.id) in state.favoriteTrackKeys,
                            onToggleFavorite = if (activeFavoriteRemote != null && state.canUseNetwork && !state.isYoutubeGuest) {
                                { state.toggleRemoteFavorite(activeFavoriteRemote) }
                            } else {
                                null
                            },
                            isPlaying = state.playWhenReady,
                            progressProvider = {
                                if (state.durationMs > 0L) {
                                    (state.positionMsState.longValue.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            },
                            progressBarVisible = !state.isNowPlayingMounted,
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
                            onContainerBoundsChanged = { bounds ->
                                if (bounds.width > 1f && bounds.height > 1f) {
                                    state.miniPlayerBounds = bounds
                                }
                            },
                            onOpenNowPlaying = state::openNowPlaying,
                            onDismiss = state::dismissActiveTrack,
                            onPrevious = state::skipPreviousTrack,
                            onTogglePlayPause = {
                                val mc = state.controller ?: return@MiniPlayer
                                if (mc.playWhenReady) mc.pause() else mc.play()
                            },
                            onNext = state::skipNextTrack,
                            canSkipNext = state.canSkipNextTrack(),
                        )
                    }
                }
                if (showBottomNav) {
                    SonoraBottomBar(
                        selectedSection = state.mainSection,
                        onSelectSection = { section ->
                            if (section != state.mainSection || state.detailStack.isNotEmpty() || state.searchQuery.isNotEmpty() || state.searchExpanded) {
                                state.mainSection = section
                                state.returnToNowPlayingOnDetailBack = false
                                state.detailStack = emptyList()
                                state.searchQuery = ""
                                state.searchExpanded = false
                            }
                        },
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = state.hasTrackSelection,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                initialOffsetY = { (it * 0.65f).toInt() },
            ) + fadeIn(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                targetOffsetY = { (it * 0.65f).toInt() },
            ) + fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)),
        ) {
            renderSelectionBar()
        }
    }
}
