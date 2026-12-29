package io.github.pzwt4cc.sonora_android

import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.remoteAlbumPinKey
import io.github.pzwt4cc.sonora_android.data.remotePlaylistPinKey
import io.github.pzwt4cc.sonora_android.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.removeTrackFromPlaylist
import uniffi.sonora_ffi.removeTracksFromPlaylist

private val SAFE_PLAYLIST_NAME_REGEX = Regex("[\\\\/:*?\"<>|]")

@Composable
internal fun SonoraDetailScreen(
    state: SonoraAppState,
    detail: LibraryDetail,
    listBottomPadding: Dp,
) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir
    val strings = state.strings
    val s4 = state.s4
    val s5 = state.s5
    val detailAlbum = (detail as? LibraryDetail.Album)?.let { d -> state.albums.find { it.key == d.key } }
    val detailArtist = (detail as? LibraryDetail.Artist)?.let { d -> state.artists.find { it.key == d.key } }
    val detailPlaylist = (detail as? LibraryDetail.Playlist)?.let { d -> state.playlists.find { it.id == d.id } }
    val detailSmartPlaylist = (detail as? LibraryDetail.SmartPlaylist)?.let { d -> state.smartPlaylists.find { it.id == d.id } }
    val detailRemotePlaylist = (detail as? LibraryDetail.RemotePlaylist)?.playlist
    val detailRemoteAlbum = (detail as? LibraryDetail.RemoteAlbum)?.album
    val detailRemoteArtist = (detail as? LibraryDetail.RemoteArtist)?.artist
    val detailRemoteGenre = (detail as? LibraryDetail.RemoteGenre)?.genre
    val detailLocalSong = (detail as? LibraryDetail.LocalSong)?.track
    val detailRemoteSong = (detail as? LibraryDetail.RemoteSong)?.track

    val detailPlaylistTracks = remember(detailPlaylist, state.trackByUri, state.trackById) {
        detailPlaylist?.let { resolvePlaylistTracks(it, state.trackByUri, state.trackById) } ?: emptyList()
    }
    val detailSmartTracks = remember(detailSmartPlaylist, state.visibleTracks, state.playCounts) {
        detailSmartPlaylist?.let { SmartPlaylistsStore.evaluate(it, state.visibleTracks, state.playCounts) } ?: emptyList()
    }

    if (detailLocalSong != null) {
        val resolvedLocal = state.trackById[detailLocalSong.id.toString()] ?: detailLocalSong
        SongDetailView(
            dataDir = dataDir,
            localTrack = resolvedLocal,
            lyricsEnabled = state.settings.lyricsEnabled,
            lyricsForLocalFiles = state.settings.lyricsForLocalFiles,
            lyricsWordSyncedFirst = state.settings.lyricsWordSyncedFirst,
            lyricsProviderOrder = state.settings.lyricsProviderOrder,
            enabledLyricsProviders = state.settings.enabledLyricsProviders,
            bottomPadding = listBottomPadding,
            onBack = state::popDetailBack,
            onCoverClick = { model -> state.coverViewerModel = model },
            onPlay = { state.playQueue(listOf(resolvedLocal), 0, toggleIfCurrent = true) },
            onPlayNext = { state.playNextLocal(resolvedLocal) },
            onAddToQueue = { state.addToQueueLocal(resolvedLocal) },
            onArtistClick = if (resolvedLocal.artist.isNotBlank()) {
                { state.openLocalArtist(resolvedLocal.artist) }
            } else {
                null
            },
            onAlbumClick = if (resolvedLocal.album.isNotBlank()) {
                {
                    state.openLocalAlbum(
                        resolvedLocal.album,
                        resolvedLocal.artist,
                        resolvedLocal.albumArtUri.toString(),
                    )
                }
            } else {
                null
            },
            onEditTags = { state.trackForTagEditor = resolvedLocal },
        )
    } else if (detailRemoteSong != null) {
        val favKey = favoriteTrackKey(detailRemoteSong.provider, detailRemoteSong.id)
        SongDetailView(
            dataDir = dataDir,
            remoteTrack = detailRemoteSong,
            isFavorite = favKey in state.favoriteTrackKeys,
            lyricsEnabled = state.settings.lyricsEnabled,
            lyricsForLocalFiles = state.settings.lyricsForLocalFiles,
            lyricsWordSyncedFirst = state.settings.lyricsWordSyncedFirst,
            lyricsProviderOrder = state.settings.lyricsProviderOrder,
            enabledLyricsProviders = state.settings.enabledLyricsProviders,
            bottomPadding = listBottomPadding,
            onBack = state::popDetailBack,
            onCoverClick = { model -> state.coverViewerModel = model },
            onPlay = { state.playRemoteTrack(listOf(detailRemoteSong), 0, toggleIfCurrent = true) },
            onPlayNext = { state.playNextRemote(detailRemoteSong) },
            onAddToQueue = { state.addToQueueRemote(detailRemoteSong) },
            onArtistClick = if (detailRemoteSong.artist.isNotBlank()) {
                { state.openRemoteArtist(detailRemoteSong.artist, detailRemoteSong.provider) }
            } else {
                null
            },
            onAlbumClick = if (detailRemoteSong.album.isNotBlank()) {
                {
                    state.openRemoteAlbum(
                        detailRemoteSong.album,
                        detailRemoteSong.artist,
                        detailRemoteSong.provider,
                    )
                }
            } else {
                null
            },
            onToggleFavorite = if (state.canUseNetwork && !state.isYoutubeGuest && detailRemoteSong.provider in FAVORITE_PROVIDERS) {
                { state.toggleRemoteFavorite(detailRemoteSong) }
            } else {
                null
            },
        )
    } else if (detailAlbum != null) {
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
            onCoverClick = { model -> state.coverViewerModel = model },
            selectedTrackIds = state.selectedLocalTrackIds,
            onToggleSelectTrack = state::toggleSelectLocalTrack,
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
            selectedTrackIds = state.selectedLocalTrackIds,
            onToggleSelectTrack = state::toggleSelectLocalTrack,
        )
    } else if (detailPlaylist != null) {
        val plTracks = detailPlaylistTracks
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
            onDeletePlaylist = { state.pendingPlaylistDelete = PendingPlaylistDelete.Local(detailPlaylist) },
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
            onEditPlaylist = { state.editingPlaylist = detailPlaylist },
            onExportPlaylist = {
                state.pendingExportPlaylist = detailPlaylist to plTracks
                val safeName = detailPlaylist.name
                    .replace(SAFE_PLAYLIST_NAME_REGEX, "_")
                    .trim()
                    .ifEmpty { "playlist" }
                state.onLaunchExportPlaylist("$safeName.m3u8")
            },
            onCoverClick = { model -> state.coverViewerModel = model },
            selectedTrackIds = state.selectedLocalTrackIds,
            onToggleSelectTrack = state::toggleSelectLocalTrack,
        )
    } else if (detailSmartPlaylist != null) {
        val smartTracks = detailSmartTracks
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
            onDeletePlaylist = { state.pendingPlaylistDelete = PendingPlaylistDelete.Smart(detailSmartPlaylist) },
            onTrackClick = { idx -> state.playQueue(smartTracks, idx, toggleIfCurrent = true) },
            onTrackMenuClick = { track -> state.trackForPlaylistDialog = track },
            selectedTrackIds = state.selectedLocalTrackIds,
            onToggleSelectTrack = state::toggleSelectLocalTrack,
        )
    } else if (detailRemotePlaylist != null) {
        val isSystemPl = isSystemRemotePlaylist(detailRemotePlaylist.provider, detailRemotePlaylist.id)
        val canManagePl = state.canUseNetwork && !isSystemPl &&
            !(detailRemotePlaylist.provider == "youtube" && state.isYoutubeGuest) &&
            detailRemotePlaylist.provider in FAVORITE_PROVIDERS
        val canTogglePlVisibility = canManagePl && detailRemotePlaylist.provider in PLAYLIST_VISIBILITY_PROVIDERS
        val canSharePl = !isSystemPl && detailRemotePlaylist.provider in SHARE_LINK_PROVIDERS
        val plVisKey = "${detailRemotePlaylist.provider}:${detailRemotePlaylist.id}"
        RemotePlaylistDetailView(
            dataDir = dataDir,
            playlist = detailRemotePlaylist,
            isPinned = remotePlaylistPinKey(detailRemotePlaylist) in state.pinnedRemoteKeySet,
            downloadedKeys = state.downloadedEntries.keys,
            downloadingKeys = state.downloadingKeys,
            favoriteKeys = state.favoriteTrackKeys,
            favoritesLoaded = state.favoritesLoaded,
            hiddenTrackKeys = state.hiddenPlaylistTrackKeys,
            onToggleFavoriteTrack = if (state.canUseNetwork && !state.isYoutubeGuest) state::toggleRemoteFavorite else null,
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
            onStartRadio = if (state.canUseNetwork) state::startRadioFromRemote else null,
            onPlayNext = state::playNextRemoteBatch,
            onAddToQueue = state::addToQueueRemoteBatch,
            onTrackMenuClick = { track -> state.remoteTrackForMenu = track },
            onCoverClick = { model -> state.coverViewerModel = model },
            selectedTrackKeys = state.selectedRemoteTrackKeys,
            onToggleSelectTrack = state::toggleSelectRemoteTrack,
            onTracksLoaded = { loaded -> state.activeRemoteDetailTracks = loaded },
            isPublic = state.remotePlaylistIsPublic[plVisKey],
            onLoadVisibility = if (canTogglePlVisibility) {
                { state.ensureRemotePlaylistVisibility(detailRemotePlaylist) }
            } else {
                null
            },
            onTogglePublic = if (canTogglePlVisibility) {
                { state.toggleRemotePlaylistPublicAction(detailRemotePlaylist) }
            } else {
                null
            },
            onEditPlaylist = if (canManagePl) {
                { state.editingRemotePlaylist = detailRemotePlaylist }
            } else {
                null
            },
            onDeletePlaylist = if (canManagePl) {
                { state.pendingPlaylistDelete = PendingPlaylistDelete.Remote(detailRemotePlaylist) }
            } else {
                null
            },
            onCopyLink = if (canSharePl) {
                {
                    state.copyLinkTarget = CopyLinkTarget(
                        provider = detailRemotePlaylist.provider,
                        kind = "playlist",
                        id = detailRemotePlaylist.id,
                        title = detailRemotePlaylist.title,
                    )
                }
            } else {
                null
            },
        )
    } else if (detailRemoteAlbum != null) {
        val canEditAlbum = state.canUseNetwork && detailRemoteAlbum.id.isNotBlank() &&
            detailRemoteAlbum.provider in FAVORITE_PROVIDERS &&
            !(detailRemoteAlbum.provider == "youtube" && state.isYoutubeGuest)
        val albumFavKey = "${detailRemoteAlbum.provider}:${detailRemoteAlbum.id}"
        RemoteAlbumDetailView(
            dataDir = dataDir,
            album = detailRemoteAlbum,
            isPinned = detailRemoteAlbum.id.isNotBlank() &&
                remoteAlbumPinKey(detailRemoteAlbum) in state.pinnedRemoteAlbumKeySet,
            downloadedKeys = state.downloadedEntries.keys,
            downloadingKeys = state.downloadingKeys,
            favoriteKeys = state.favoriteTrackKeys,
            onToggleFavoriteTrack = if (state.canUseNetwork && !state.isYoutubeGuest) state::toggleRemoteFavorite else null,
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
            onStartRadio = if (state.canUseNetwork) state::startRadioFromRemote else null,
            onPlayNext = state::playNextRemoteBatch,
            onAddToQueue = state::addToQueueRemoteBatch,
            onArtistClick = { artistName ->
                state.openRemoteArtist(artistName, detailRemoteAlbum.provider)
            },
            onTrackMenuClick = { track -> state.remoteTrackForMenu = track },
            onCoverClick = { model -> state.coverViewerModel = model },
            selectedTrackKeys = state.selectedRemoteTrackKeys,
            onToggleSelectTrack = state::toggleSelectRemoteTrack,
            onTracksLoaded = { loaded -> state.activeRemoteDetailTracks = loaded },
            isFavorite = albumFavKey in state.favoriteAlbumKeys,
            onToggleFavoriteAlbum = if (canEditAlbum) {
                { state.toggleRemoteAlbumFavorite(detailRemoteAlbum) }
            } else {
                null
            },
            onAddAlbumToPlaylist = if (canEditAlbum) {
                { albumTracks ->
                    state.remotePlaylistAddTarget = RemotePlaylistAddTarget(
                        provider = detailRemoteAlbum.provider,
                        subtitle = detailRemoteAlbum.title,
                        trackIds = albumTracks.map { it.id },
                    )
                }
            } else {
                null
            },
            onCopyLink = if (detailRemoteAlbum.id.isNotBlank()) {
                {
                    state.copyLinkTarget = CopyLinkTarget(
                        provider = detailRemoteAlbum.provider,
                        kind = "album",
                        id = detailRemoteAlbum.id,
                        title = detailRemoteAlbum.title,
                        artist = detailRemoteAlbum.artist,
                    )
                }
            } else {
                null
            },
        )
    } else if (detailRemoteArtist != null) {
        RemoteArtistDetailView(
            dataDir = dataDir,
            artist = detailRemoteArtist,
            downloadedKeys = state.downloadedEntries.keys,
            downloadingKeys = state.downloadingKeys,
            favoriteKeys = state.favoriteTrackKeys,
            onToggleFavoriteTrack = if (state.canUseNetwork && !state.isYoutubeGuest) state::toggleRemoteFavorite else null,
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
            onCoverClick = { model -> state.coverViewerModel = model },
            selectedTrackKeys = state.selectedRemoteTrackKeys,
            onToggleSelectTrack = state::toggleSelectRemoteTrack,
            onTracksLoaded = { loaded -> state.activeRemoteDetailTracks = loaded },
        )
    } else if (detailRemoteGenre != null) {
        RemoteGenreDetailView(
            dataDir = dataDir,
            genre = detailRemoteGenre,
            currentTrackKey = state.nowPlaying?.mediaId,
            isPlaying = state.isPlaying,
            resolvingTrackId = state.resolvingRemoteTrackId,
            compactRows = state.settings.compactTrackList,
            showCovers = state.settings.showListCovers,
            favoriteTrackIds = state.favoriteTrackKeys,
            pinnedPlaylistIds = state.pinnedRemoteKeySet,
            pinnedAlbumIds = state.pinnedRemoteAlbumKeySet,
            onBack = { state.detailStack = state.detailStack.dropLast(1) },
            onPlayTrack = { track, list ->
                val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                state.playRemoteTrack(list, idx, toggleIfCurrent = true)
            },
            onOpenAlbum = { alb -> state.detailStack = state.detailStack + LibraryDetail.RemoteAlbum(alb) },
            onOpenPlaylist = { pl -> state.detailStack = state.detailStack + LibraryDetail.RemotePlaylist(pl) },
            onOpenArtist = { ar -> state.detailStack = state.detailStack + LibraryDetail.RemoteArtist(ar) },
            onOpenGenre = { g -> state.detailStack = state.detailStack + LibraryDetail.RemoteGenre(g) },
            onToggleFavorite = if (state.canUseNetwork && !state.isYoutubeGuest) state::toggleRemoteFavorite else null,
            onTogglePinPlaylist = { pl -> state.togglePinRemotePlaylist(pl) },
            onTogglePinAlbum = { alb -> state.togglePinRemoteAlbum(alb) },
            onTrackMenu = { track -> state.remoteTrackForMenu = track },
            bottomPadding = listBottomPadding,
        )
        } else {
        LaunchedEffect(detail) { state.popDetailBack() }
    }
}
