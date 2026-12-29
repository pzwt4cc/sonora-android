package io.github.pzwt4cc.sonora_android

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pzwt4cc.sonora_android.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
internal fun SonoraLocalLibraryPager(
    state: SonoraAppState,
    isSearchingView: Boolean,
    libraryPagerSync: SmoothPagerTabSync,
    libraryTopPadding: Dp,
    listBottomPadding: Dp,
) {
    val context = state.context
    val scope = state.scope
    val strings = state.strings
    val s4 = state.s4
    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = state.libraryPagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = !isSearchingView,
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
                                    selected = track.id in state.selectedLocalTrackIds,
                                    onClick = {
                                        if (state.selectedLocalTrackIds.isNotEmpty()) {
                                            state.toggleSelectLocalTrack(track)
                                        } else {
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
                            state.pendingTracksForNewPlaylist = null
                            state.showCreatePlaylistDialog = true
                        },
                        onPlaylistClick = { pl -> state.detailStack = listOf(LibraryDetail.Playlist(pl.id)) },
                        onDeleteClick = { pl -> state.pendingPlaylistDelete = PendingPlaylistDelete.Local(pl) },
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
                        onDeleteSmartClick = { sm -> state.pendingPlaylistDelete = PendingPlaylistDelete.Smart(sm) },
                        onImportPlaylistClick = state.onLaunchImportPlaylist,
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

    }
}
