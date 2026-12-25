package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.data.RadioStationItem
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage2StringsFor

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemoteArtist
import uniffi.sonora_ffi.RemoteGenre
import uniffi.sonora_ffi.RemoteGenreSection
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.ServerSmartPlaylist
import uniffi.sonora_ffi.RemoteTrack
import kotlin.random.Random

internal enum class MainSection {
    Home,
    Library,
}

private data class HomePickItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUri: Uri?,
)

private data class RemoteAlbumShelfItem(
    val key: String,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
    val tracks: List<RemoteTrack>,
)

@Composable
internal fun SonoraBottomBar(
    selectedSection: MainSection,
    onSelectSection: (MainSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SonoraPopover),
    ) {
        HorizontalDivider(color = SonoraBorder, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                Triple(MainSection.Home, R.drawable.ic_sonora_home, strings.navHome),
                Triple(MainSection.Library, R.drawable.ic_sonora_music_note, strings.navLibrary),
            ).forEach { (section, iconRes, label) ->
                val selected = section == selectedSection
                val pillColor by animateColorAsState(
                    targetValue = if (selected) SonoraTableActive else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "bottom_nav_bg",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) SonoraPrimary.copy(alpha = 0.45f) else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "bottom_nav_border",
                )
                val iconColor by animateColorAsState(
                    targetValue = if (selected) SonoraPrimary else SonoraTextSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "bottom_nav_icon",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "bottom_nav_content",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(pillColor)
                        .border(
                            width = 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelectSection(section) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeScreenContent(
    showingOnlineLibrary: Boolean,
    hasAudioPermission: Boolean,
    onGrantPermission: () -> Unit,
    // Offline library data
    recentLocalTracks: List<LocalTrack>,
    visibleLocalTracks: List<LocalTrack>,
    localAlbums: List<LibraryAlbum>,
    localPlaylists: List<PlaylistRecord>,
    trackByUri: Map<String, LocalTrack>,
    trackById: Map<String, LocalTrack>,
    // Online library data
    recentRemoteTracks: List<RemoteTrack>,
    downloadedRemoteTracks: List<RemoteTrack> = emptyList(),
    remoteLibraryTracks: List<RemoteTrack>,
    remotePlaylists: List<RemotePlaylist>,
    pinnedRemotePlaylists: List<RemotePlaylist> = emptyList(),
    pinnedRemoteAlbums: List<RemoteAlbum> = emptyList(),
    favoriteRemoteAlbums: List<RemoteAlbum> = emptyList(),
    pinnedLocalPlaylists: List<PlaylistRecord> = emptyList(),
    pinnedLocalAlbums: List<LibraryAlbum> = emptyList(),
    remoteLoading: Boolean,
    remotePlaylistsLoading: Boolean,
    remoteError: String?,
    resolvingTrackId: String?,
    // Player state
    nowPlayingId: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    // Actions
    onRetryRemote: () -> Unit,
    onPlayLocalQueue: (List<LocalTrack>, Int) -> Unit,
    onPlayRemoteQueue: (List<RemoteTrack>, Int) -> Unit,
    onOpenAlbum: (LibraryAlbum) -> Unit,
    onOpenRemoteAlbum: (RemoteAlbum) -> Unit = {},
    onOpenRemoteArtist: (RemoteArtist) -> Unit = {},
    onRemoteTrackMenu: (RemoteTrack) -> Unit = {},
    onLocalTrackMenu: (LocalTrack) -> Unit = {},
    onOpenLocalPlaylist: (PlaylistRecord) -> Unit,
    onCreateRemotePlaylist: (() -> Unit)? = null,
    onOpenRemotePlaylist: (RemotePlaylist) -> Unit,
    onUnpinRemotePlaylist: (RemotePlaylist) -> Unit = {},
    onUnpinRemoteAlbum: (RemoteAlbum) -> Unit = {},
    onUnpinLocalPlaylist: (PlaylistRecord) -> Unit = {},
    onUnpinLocalAlbum: (LibraryAlbum) -> Unit = {},
    onCreatePlaylist: () -> Unit,
    onOpenLibraryTab: (LibraryTab) -> Unit,
    onOpenDownloadsManager: (() -> Unit)? = null,
    radioStations: List<RadioStationItem> = emptyList(),
    onPlayRadioStation: (RadioStationItem) -> Unit = {},
    onOpenRadioManager: () -> Unit = {},
    remoteGenres: List<RemoteGenre> = emptyList(),
    remoteHomeSections: List<RemoteGenreSection> = emptyList(),
    onOpenGenre: (RemoteGenre) -> Unit = {},
    serverSmartPlaylists: List<ServerSmartPlaylist> = emptyList(),
    showServerSmartSection: Boolean = false,
    onOpenServerSmartPlaylist: (ServerSmartPlaylist) -> Unit = {},
    onCreateServerSmartPlaylist: () -> Unit = {},
    onEditServerSmartPlaylist: (ServerSmartPlaylist) -> Unit = {},
    onDeleteServerSmartPlaylist: (ServerSmartPlaylist) -> Unit = {},
    topPadding: Dp = 0.dp,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    var pickSeed by remember { mutableIntStateOf(0) }

    if (showingOnlineLibrary) {
        val nothingLoaded = remoteLibraryTracks.isEmpty() &&
            remotePlaylists.isEmpty() &&
            recentRemoteTracks.isEmpty() &&
            pinnedRemotePlaylists.isEmpty() &&
            pinnedRemoteAlbums.isEmpty() &&
            favoriteRemoteAlbums.isEmpty() &&
            remoteHomeSections.isEmpty()
        if ((remoteLoading || remotePlaylistsLoading) && nothingLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topPadding, bottom = bottomPadding),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = SonoraPrimary,
                    )
                    Text(
                        text = strings.remoteLoading,
                        fontSize = 14.sp,
                        color = SonoraTextSecondary,
                    )
                }
            }
            return
        }

        if (remoteError != null && nothingLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .padding(top = topPadding, bottom = bottomPadding),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = remoteError,
                        fontSize = 14.sp,
                        color = SonoraTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    OutlinedButton(
                        shape = SonoraButtonShape,
                        onClick = onRetryRemote,
                        border = BorderStroke(1.dp, SonoraBorder),
                    ) {
                        Text(strings.retryAction, color = SonoraTextPrimary)
                    }
                }
            }
            return
        }

        val quickPicks = remember(recentRemoteTracks, remoteLibraryTracks, pickSeed) {
            val head = recentRemoteTracks.take(4)
            val usedIds = head.mapTo(HashSet()) { it.id }
            val tail = remoteLibraryTracks.filter { it.id !in usedIds }
            val shuffled = if (pickSeed == 0) tail else tail.shuffled(Random(pickSeed))
            (head + shuffled).take(16)
        }
        val remoteAlbums = remember(remoteLibraryTracks) {
            remoteLibraryTracks
                .filter { it.album.isNotBlank() }
                .groupBy { it.album.trim().lowercase() }
                .values
                .map { group ->
                    val first = group.first()
                    val artist = group.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key
                        ?: first.artist
                    RemoteAlbumShelfItem(
                        key = "${first.provider}:${first.album.lowercase()}",
                        title = first.album,
                        artist = artist,
                        artworkUri = group.firstNotNullOfOrNull { tr ->
                            tr.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                        },
                        tracks = group,
                    )
                }
                .sortedByDescending { it.tracks.size }
                .take(15)
        }

        if (pinnedRemotePlaylists.isEmpty() &&
            pinnedRemoteAlbums.isEmpty() &&
            favoriteRemoteAlbums.isEmpty() &&
            remotePlaylists.isEmpty() &&
            !remotePlaylistsLoading &&
            quickPicks.isEmpty() &&
            remoteGenres.isEmpty() &&
            remoteHomeSections.isEmpty() &&
            radioStations.isEmpty() &&
            !showServerSmartSection
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .padding(top = topPadding, bottom = bottomPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = strings.homeEmptyHint,
                    fontSize = 14.sp,
                    color = SonoraTextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topPadding + 10.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (quickPicks.isNotEmpty()) {
                item(key = "home_remote_picks", contentType = "home_picks") {
                    val quickPickItems = remember(quickPicks) {
                        quickPicks.map { tr ->
                            HomePickItem(
                                id = tr.id,
                                title = tr.title,
                                subtitle = if (tr.album.isNotBlank()) "${tr.artist} · ${tr.album}" else tr.artist,
                                artworkUri = tr.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                            )
                        }
                    }
                    QuickPicksSection(
                        items = quickPickItems,
                        nowPlayingId = nowPlayingId,
                        isPlaying = isPlaying,
                        resolvingTrackId = resolvingTrackId,
                        onShuffleClick = { pickSeed++ },
                        onSeeAllClick = { onOpenLibraryTab(LibraryTab.Tracks) },
                        onItemClick = { idx -> onPlayRemoteQueue(quickPicks, idx) },
                        onItemMenuClick = { idx -> quickPicks.getOrNull(idx)?.let(onRemoteTrackMenu) },
                    )
                }
            }

            if (remotePlaylists.isNotEmpty() || remotePlaylistsLoading || onCreateRemotePlaylist != null) {
                item(key = "home_remote_playlists") {
                    RemotePlaylistsShelf(
                        playlists = remotePlaylists,
                        isLoading = remotePlaylistsLoading,
                        onPlaylistClick = onOpenRemotePlaylist,
                        onCreateClick = onCreateRemotePlaylist,
                    )
                }
            }

            if (favoriteRemoteAlbums.isNotEmpty()) {
                item(key = "home_remote_favorite_albums") {
                    FavoriteRemoteAlbumsShelf(
                        albums = favoriteRemoteAlbums,
                        onAlbumClick = onOpenRemoteAlbum,
                    )
                }
            }

            if (pinnedRemotePlaylists.isNotEmpty() || pinnedRemoteAlbums.isNotEmpty()) {
                item(key = "home_remote_pinned") {
                    PinnedRemoteShelf(
                        playlists = pinnedRemotePlaylists,
                        albums = pinnedRemoteAlbums,
                        onPlaylistClick = onOpenRemotePlaylist,
                        onAlbumClick = onOpenRemoteAlbum,
                        onUnpinPlaylist = onUnpinRemotePlaylist,
                        onUnpinAlbum = onUnpinRemoteAlbum,
                    )
                }
            }

            if (showServerSmartSection) {
                item(key = "home_server_smart_playlists") {
                    ServerSmartPlaylistsShelf(
                        title = s5.serverSmartPlaylistsSection,
                        playlists = serverSmartPlaylists,
                        readonlyBadge = s5.syncedReadonlyBadge,
                        onOpen = onOpenServerSmartPlaylist,
                        onCreate = onCreateServerSmartPlaylist,
                        onEdit = onEditServerSmartPlaylist,
                        onDelete = onDeleteServerSmartPlaylist,
                    )
                }
            }

            if (remoteGenres.isNotEmpty()) {
                item(key = "home_remote_genres") {
                    GenresAndMoodsShelf(
                        title = s5.genresAndMoodsTitle,
                        genres = remoteGenres,
                        onOpenGenre = onOpenGenre,
                    )
                }
            }

            remoteHomeSections.forEachIndexed { secIdx, section ->
                item(key = "home_remote_section_${secIdx}_${section.title}") {
                    RemoteHomeSectionShelf(
                        section = section,
                        nowPlayingId = nowPlayingId,
                        isPlaying = isPlaying,
                        resolvingTrackId = resolvingTrackId,
                        onPlayTracks = onPlayRemoteQueue,
                        onTrackMenu = onRemoteTrackMenu,
                        onPlaylistClick = onOpenRemotePlaylist,
                        onAlbumClick = onOpenRemoteAlbum,
                        onArtistClick = onOpenRemoteArtist,
                    )
                }
            }

            if (radioStations.isNotEmpty()) {
                item(key = "home_remote_radio") {
                    RadioStationsShelf(
                        title = s5.internetRadioTitle,
                        manageLabel = s5.manageRadioAction,
                        liveBadge = s5.radioLiveBadge,
                        stations = radioStations,
                        nowPlayingId = nowPlayingId,
                        onPlayStation = onPlayRadioStation,
                        onManage = onOpenRadioManager,
                    )
                }
            }

            if (remoteAlbums.isNotEmpty()) {
                item(key = "home_remote_albums") {
                    RemoteAlbumsShelf(
                        albums = remoteAlbums,
                        onAlbumClick = { album ->
                            onOpenRemoteAlbum(
                                RemoteAlbum(
                                    id = "",
                                    title = album.title,
                                    artist = album.artist,
                                    year = null,
                                    artworkUrl = album.artworkUri?.toString(),
                                    provider = album.tracks.firstOrNull()?.provider.orEmpty(),
                                    releaseType = "album",
                                ),
                            )
                        },
                    )
                }
            }
        }
        return
    }

    // Offline / Local Home feed
    val quickPicks = remember(recentLocalTracks, visibleLocalTracks, pickSeed) {
        val head = recentLocalTracks.take(4)
        val usedIds = head.mapTo(HashSet()) { it.id }
        val tail = visibleLocalTracks.filter { it.id !in usedIds }
        val shuffled = if (pickSeed == 0) tail else tail.shuffled(Random(pickSeed))
        (head + shuffled).take(16)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding + 10.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        if (!hasAudioPermission) {
            item(key = "home_permission") {
                PermissionCard(
                    onGrantClick = onGrantPermission,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        if (quickPicks.isNotEmpty()) {
            item(key = "home_local_picks") {
                QuickPicksSection(
                    items = quickPicks.map { tr ->
                        HomePickItem(
                            id = tr.id.toString(),
                            title = tr.title,
                            subtitle = tr.artist,
                            artworkUri = tr.albumArtUri,
                        )
                    },
                    nowPlayingId = nowPlayingId,
                    isPlaying = isPlaying,
                    resolvingTrackId = null,
                    onShuffleClick = { pickSeed++ },
                    onSeeAllClick = { onOpenLibraryTab(LibraryTab.Tracks) },
                    onItemClick = { idx -> onPlayLocalQueue(quickPicks, idx) },
                    onItemMenuClick = { idx -> quickPicks.getOrNull(idx)?.let(onLocalTrackMenu) },
                )
            }
        }

        item(key = "home_local_playlists") {
            LocalPlaylistsShelf(
                playlists = localPlaylists,
                trackByUri = trackByUri,
                trackById = trackById,
                onPlaylistClick = onOpenLocalPlaylist,
                onCreateClick = onCreatePlaylist,
                onSeeAllClick = { onOpenLibraryTab(LibraryTab.Playlists) },
            )
        }

        if (pinnedLocalPlaylists.isNotEmpty() || pinnedLocalAlbums.isNotEmpty()) {
            item(key = "home_local_pinned") {
                PinnedLocalShelf(
                    playlists = pinnedLocalPlaylists,
                    albums = pinnedLocalAlbums,
                    trackByUri = trackByUri,
                    trackById = trackById,
                    onPlaylistClick = onOpenLocalPlaylist,
                    onAlbumClick = onOpenAlbum,
                    onUnpinPlaylist = onUnpinLocalPlaylist,
                    onUnpinAlbum = onUnpinLocalAlbum,
                )
            }
        }

        if (localAlbums.isNotEmpty()) {
            item(key = "home_local_albums") {
                LocalAlbumsShelf(
                    albums = localAlbums.take(15),
                    onAlbumClick = onOpenAlbum,
                    onSeeAllClick = { onOpenLibraryTab(LibraryTab.Albums) },
                )
            }
        }

        if (downloadedRemoteTracks.isNotEmpty()) {
            item(key = "home_local_downloaded_remote", contentType = "home_picks") {
                val downloadedPickItems = remember(downloadedRemoteTracks) {
                    downloadedRemoteTracks.map { tr ->
                        HomePickItem(
                            id = tr.id,
                            title = tr.title,
                            subtitle = if (tr.album.isNotBlank()) "${tr.artist} · ${tr.album}" else tr.artist,
                            artworkUri = tr.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                        )
                    }
                }
                QuickPicksSection(
                    title = s2.groupDownloads,
                    items = downloadedPickItems,
                    nowPlayingId = nowPlayingId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingTrackId,
                    onShuffleClick = null,
                    onSeeAllClick = onOpenDownloadsManager,
                    onItemClick = { idx -> onPlayRemoteQueue(downloadedRemoteTracks, idx) },
                    onItemMenuClick = { idx -> downloadedRemoteTracks.getOrNull(idx)?.let(onRemoteTrackMenu) },
                )
            }
        }

        if (radioStations.isNotEmpty()) {
            item(key = "home_local_radio") {
                RadioStationsShelf(
                    title = s5.internetRadioTitle,
                    manageLabel = s5.manageRadioAction,
                    liveBadge = s5.radioLiveBadge,
                    stations = radioStations,
                    nowPlayingId = nowPlayingId,
                    onPlayStation = onPlayRadioStation,
                    onManage = onOpenRadioManager,
                )
            }
        }

        if (hasAudioPermission && localPlaylists.isEmpty() && quickPicks.isEmpty() && downloadedRemoteTracks.isEmpty() && radioStations.isEmpty()) {
            item(key = "home_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.homeEmptyHint,
                        fontSize = 14.sp,
                        color = SonoraTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    trailingControl: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = SonoraTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            trailingControl?.invoke()
            if (actionLabel != null && onActionClick != null) {
                Text(
                    text = actionLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PinnedRemoteShelf(
    playlists: List<RemotePlaylist>,
    albums: List<RemoteAlbum>,
    onPlaylistClick: (RemotePlaylist) -> Unit,
    onAlbumClick: (RemoteAlbum) -> Unit,
    onUnpinPlaylist: (RemotePlaylist) -> Unit,
    onUnpinAlbum: (RemoteAlbum) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionHeader(title = strings.pinnedSectionTitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { "pin_pl:${it.provider}:${it.id}" }, contentType = { "shelf_card" }) { playlist ->
                val artworkUri = remember(playlist.artworkUrl) {
                    playlist.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                }
                val subtitle = when {
                    playlist.trackCount > 0u -> strings.formatTracksCount(playlist.trackCount.toInt())
                    playlist.subtitle.isNotBlank() -> playlist.subtitle
                    else -> strings.playlistDetailTitle
                }
                ShelfSquareCard(
                    title = playlist.title,
                    subtitle = subtitle,
                    artworkUri = artworkUri,
                    onClick = { onPlaylistClick(playlist) },
                    onUnpinClick = { onUnpinPlaylist(playlist) },
                )
            }
            items(albums, key = { "pin_al:${it.provider}:${it.id}" }, contentType = { "shelf_card" }) { album ->
                val artworkUri = remember(album.artworkUrl) {
                    album.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                }
                val subtitle = buildString {
                    if (album.artist.isNotBlank()) append(album.artist)
                    album.year?.let { y ->
                        if (isNotEmpty()) append(" · ")
                        append(y)
                    }
                    if (isEmpty()) append(strings.albumDetailTitle)
                }
                ShelfSquareCard(
                    title = album.title,
                    subtitle = subtitle,
                    artworkUri = artworkUri,
                    onClick = { onAlbumClick(album) },
                    onUnpinClick = { onUnpinAlbum(album) },
                )
            }
        }
    }
}

@Composable
private fun PinnedLocalShelf(
    playlists: List<PlaylistRecord>,
    albums: List<LibraryAlbum>,
    trackByUri: Map<String, LocalTrack>,
    trackById: Map<String, LocalTrack>,
    onPlaylistClick: (PlaylistRecord) -> Unit,
    onAlbumClick: (LibraryAlbum) -> Unit,
    onUnpinPlaylist: (PlaylistRecord) -> Unit,
    onUnpinAlbum: (LibraryAlbum) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionHeader(title = strings.pinnedSectionTitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { "pin_local_pl:${it.id}" }, contentType = { "shelf_card" }) { playlist ->
                val resolved = resolvePlaylistTracks(playlist, trackByUri, trackById)
                val coverUri = remember(playlist.coverPath, resolved) {
                    playlistCoverFile(playlist.coverPath)?.let(Uri::fromFile) ?: resolved.firstOrNull()?.albumArtUri
                }
                ShelfSquareCard(
                    title = playlist.name,
                    subtitle = strings.formatTracksCount(resolved.size),
                    artworkUri = coverUri,
                    onClick = { onPlaylistClick(playlist) },
                    onUnpinClick = { onUnpinPlaylist(playlist) },
                )
            }
            items(albums, key = { "pin_local_al:${it.key}" }, contentType = { "shelf_card" }) { album ->
                ShelfSquareCard(
                    title = album.title,
                    subtitle = album.artist.ifBlank { strings.albumDetailTitle },
                    artworkUri = album.artworkUri,
                    onClick = { onAlbumClick(album) },
                    onUnpinClick = { onUnpinAlbum(album) },
                )
            }
        }
    }
}

@Composable
private fun RemotePlaylistsShelf(
    playlists: List<RemotePlaylist>,
    isLoading: Boolean,
    onPlaylistClick: (RemotePlaylist) -> Unit,
    onCreateClick: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionHeader(
            title = strings.playlistsSectionTitle,
            trailingControl = if (isLoading || onCreateClick != null) {
                {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .size(14.dp),
                                strokeWidth = 1.5.dp,
                                color = SonoraTextSecondary,
                            )
                        }
                        if (onCreateClick != null) {
                            IconButton(
                                onClick = onCreateClick,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_plus),
                                    contentDescription = strings.newPlaylist,
                                    tint = SonoraTextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                null
            },
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { "${it.provider}:${it.id}" }, contentType = { "shelf_card" }) { playlist ->
                val artworkUri = remember(playlist.artworkUrl) {
                    playlist.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                }
                val subtitle = when {
                    playlist.trackCount > 0u -> strings.formatTracksCount(playlist.trackCount.toInt())
                    playlist.subtitle.isNotBlank() -> playlist.subtitle
                    else -> strings.fromLibraryLabel
                }
                ShelfSquareCard(
                    title = playlist.title,
                    subtitle = subtitle,
                    artworkUri = artworkUri,
                    onClick = { onPlaylistClick(playlist) },
                )
            }
        }
    }
}

@Composable
private fun LocalPlaylistsShelf(
    playlists: List<PlaylistRecord>,
    trackByUri: Map<String, LocalTrack>,
    trackById: Map<String, LocalTrack>,
    onPlaylistClick: (PlaylistRecord) -> Unit,
    onCreateClick: () -> Unit,
    onSeeAllClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    if (playlists.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SonoraPopover,
            border = BorderStroke(1.dp, SonoraBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onCreateClick),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SonoraSurface)
                        .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_plus),
                        contentDescription = null,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = strings.newPlaylist,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = strings.playlistsSectionTitle,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_chevron_right),
                    contentDescription = null,
                    tint = SonoraTextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionHeader(
            title = strings.playlistsSectionTitle,
            actionLabel = strings.seeAllAction,
            onActionClick = onSeeAllClick,
            trailingControl = {
                IconButton(
                    onClick = onCreateClick,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_plus),
                        contentDescription = strings.newPlaylist,
                        tint = SonoraTextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            },
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { it.id }, contentType = { "shelf_card" }) { playlist ->
                val resolved = resolvePlaylistTracks(playlist, trackByUri, trackById)
                val coverUri = remember(playlist.coverPath, resolved) {
                    playlistCoverFile(playlist.coverPath)?.let(Uri::fromFile) ?: resolved.firstOrNull()?.albumArtUri
                }
                ShelfSquareCard(
                    title = playlist.name,
                    subtitle = strings.formatTracksCount(resolved.size),
                    artworkUri = coverUri,
                    onClick = { onPlaylistClick(playlist) },
                )
            }
        }
    }
}

@Composable
private fun ShelfSquareCard(
    title: String,
    subtitle: String,
    artworkUri: Uri?,
    onClick: () -> Unit,
    onUnpinClick: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp)),
        ) {
            AlbumArt(
                uri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 8.dp,
                iconSize = 30.dp,
                isActive = false,
                imageSizePx = 512,
            )
            if (onUnpinClick != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(SonoraBg.copy(alpha = 0.8f))
                        .border(1.dp, SonoraBorder, CircleShape)
                        .clickable(onClick = onUnpinClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_pin),
                        contentDescription = strings.unpinAction,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = SonoraTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPicksSection(
    items: List<HomePickItem>,
    nowPlayingId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    onShuffleClick: (() -> Unit)?,
    onSeeAllClick: (() -> Unit)?,
    onItemClick: (Int) -> Unit,
    title: String? = null,
    onItemMenuClick: ((Int) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val visibleItems = remember(items) { items.take(6) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title != "") HomeSectionHeader(
            title = title ?: strings.quickPicksTitle,
            actionLabel = if (onSeeAllClick != null) strings.seeAllAction else null,
            onActionClick = onSeeAllClick,
            trailingControl = if (onShuffleClick != null) {
                {
                    IconButton(
                        onClick = onShuffleClick,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_refresh),
                            contentDescription = strings.shuffleMixDesc,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else {
                null
            },
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SonoraPopover,
            border = BorderStroke(1.dp, SonoraBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                visibleItems.forEachIndexed { index, item ->
                    val isCurrent = nowPlayingId == item.id
                    val isResolving = resolvingTrackId == item.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .background(if (isCurrent) SonoraTableActive else Color.Transparent)
                            .combinedClickable(
                                onClick = { onItemClick(index) },
                                onLongClick = onItemMenuClick?.let { fn -> { fn(index) } },
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AlbumArt(
                            uri = item.artworkUri,
                            modifier = Modifier.size(44.dp),
                            cornerRadius = 6.dp,
                            iconSize = 18.dp,
                            isActive = isCurrent,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.title,
                                fontSize = 14.sp,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.subtitle,
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isResolving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.5.dp,
                                color = SonoraPrimary,
                            )
                        } else if (isCurrent && isPlaying) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SonoraPrimary),
                            )
                        }
                        if (onItemMenuClick != null) {
                            IconButton(
                                onClick = { onItemMenuClick(index) },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_ellipsis),
                                    contentDescription = strings.trackActionsTitle,
                                    tint = SonoraTextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    if (index < visibleItems.lastIndex) {
                        HorizontalDivider(
                            color = SonoraRowDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalAlbumsShelf(
    albums: List<LibraryAlbum>,
    onAlbumClick: (LibraryAlbum) -> Unit,
    onSeeAllClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionHeader(
            title = strings.albumsTitle,
            actionLabel = strings.seeAllAction,
            onActionClick = onSeeAllClick,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.key }, contentType = { "shelf_card" }) { album ->
                ShelfSquareCard(
                    title = album.title,
                    subtitle = album.artist,
                    artworkUri = album.artworkUri,
                    onClick = { onAlbumClick(album) },
                )
            }
        }
    }
}

@Composable
private fun FavoriteRemoteAlbumsShelf(
    albums: List<RemoteAlbum>,
    onAlbumClick: (RemoteAlbum) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionHeader(title = strings.favoriteAlbumsTitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { "${it.provider}:${it.id}" }, contentType = { "shelf_card" }) { album ->
                ShelfSquareCard(
                    title = album.title,
                    subtitle = album.artist,
                    artworkUri = album.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                    onClick = { onAlbumClick(album) },
                )
            }
        }
    }
}

@Composable
private fun RemoteAlbumsShelf(
    albums: List<RemoteAlbumShelfItem>,
    onAlbumClick: (RemoteAlbumShelfItem) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeSectionHeader(title = strings.albumsTitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.key }, contentType = { "shelf_card" }) { album ->
                ShelfSquareCard(
                    title = album.title,
                    subtitle = album.artist,
                    artworkUri = album.artworkUri,
                    onClick = { onAlbumClick(album) },
                )
            }
        }
    }
}


@Composable
private fun RadioStationsShelf(
    title: String,
    manageLabel: String,
    liveBadge: String,
    stations: List<RadioStationItem>,
    nowPlayingId: String?,
    onPlayStation: (RadioStationItem) -> Unit,
    onManage: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeSectionHeader(
            title = title,
            actionLabel = manageLabel,
            onActionClick = onManage,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(stations, key = { "${it.isServerStation}:${it.id}" }) { station ->
                val isCurrent = nowPlayingId == "radio:${station.id}"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCurrent) SonoraTableActive else SonoraSurface,
                    border = BorderStroke(1.dp, if (isCurrent) SonoraPrimary else SonoraBorder),
                    modifier = Modifier
                        .width(156.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPlayStation(station) },
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_music_note),
                                contentDescription = null,
                                tint = if (isCurrent) SonoraPrimary else SonoraTextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = liveBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCurrent) SonoraPrimary else SonoraTextMuted,
                            )
                        }
                        Text(
                            text = station.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteHomeSectionShelf(
    section: RemoteGenreSection,
    nowPlayingId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    onPlayTracks: (List<RemoteTrack>, Int) -> Unit,
    onTrackMenu: (RemoteTrack) -> Unit,
    onPlaylistClick: (RemotePlaylist) -> Unit,
    onAlbumClick: (RemoteAlbum) -> Unit,
    onArtistClick: (RemoteArtist) -> Unit,
) {
    val strings = LocalAppStrings.current
    val hasCards = section.playlists.isNotEmpty() || section.albums.isNotEmpty() || section.artists.isNotEmpty()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (section.tracks.isNotEmpty() && !hasCards) {
            val pickItems = remember(section.tracks) {
                section.tracks.map { tr ->
                    HomePickItem(
                        id = tr.id,
                        title = tr.title,
                        subtitle = if (tr.album.isNotBlank()) "${tr.artist} · ${tr.album}" else tr.artist,
                        artworkUri = tr.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                    )
                }
            }
            QuickPicksSection(
                title = section.title.ifBlank { strings.quickPicksTitle },
                items = pickItems,
                nowPlayingId = nowPlayingId,
                isPlaying = isPlaying,
                resolvingTrackId = resolvingTrackId,
                onShuffleClick = null,
                onSeeAllClick = null,
                onItemClick = { idx -> onPlayTracks(section.tracks, idx) },
                onItemMenuClick = { idx -> section.tracks.getOrNull(idx)?.let(onTrackMenu) },
            )
            return@Column
        }

        if (section.title.isNotBlank()) {
            HomeSectionHeader(title = section.title)
        }

        if (hasCards) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(section.playlists, key = { "pl:${it.provider}:${it.id}" }, contentType = { "shelf_card" }) { playlist ->
                    val artworkUri = remember(playlist.artworkUrl) {
                        playlist.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                    }
                    ShelfSquareCard(
                        title = playlist.title,
                        subtitle = playlist.subtitle.ifBlank { strings.playlistDetailTitle },
                        artworkUri = artworkUri,
                        onClick = { onPlaylistClick(playlist) },
                    )
                }
                items(section.albums, key = { "al:${it.provider}:${it.id}" }, contentType = { "shelf_card" }) { album ->
                    val artworkUri = remember(album.artworkUrl) {
                        album.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                    }
                    ShelfSquareCard(
                        title = album.title,
                        subtitle = album.artist.ifBlank { strings.albumDetailTitle },
                        artworkUri = artworkUri,
                        onClick = { onAlbumClick(album) },
                    )
                }
                items(section.artists, key = { "ar:${it.provider}:${it.id}" }, contentType = { "shelf_card" }) { artist ->
                    val artworkUri = remember(artist.artworkUrl) {
                        artist.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                    }
                    ShelfSquareCard(
                        title = artist.name,
                        subtitle = artist.subtitle,
                        artworkUri = artworkUri,
                        onClick = { onArtistClick(artist) },
                    )
                }
            }
        }

        if (section.tracks.isNotEmpty()) {
            val pickItems = remember(section.tracks) {
                section.tracks.map { tr ->
                    HomePickItem(
                        id = tr.id,
                        title = tr.title,
                        subtitle = if (tr.album.isNotBlank()) "${tr.artist} · ${tr.album}" else tr.artist,
                        artworkUri = tr.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                    )
                }
            }
            QuickPicksSection(
                title = "",
                items = pickItems,
                nowPlayingId = nowPlayingId,
                isPlaying = isPlaying,
                resolvingTrackId = resolvingTrackId,
                onShuffleClick = null,
                onSeeAllClick = null,
                onItemClick = { idx -> onPlayTracks(section.tracks, idx) },
                onItemMenuClick = { idx -> section.tracks.getOrNull(idx)?.let(onTrackMenu) },
            )
        }
    }
}

@Composable
internal fun GenresAndMoodsShelf(
    title: String,
    genres: List<RemoteGenre>,
    onOpenGenre: (RemoteGenre) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeSectionHeader(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(genres, key = { "${it.provider}:${it.id}" }) { genre ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenGenre(genre) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val artUri = remember(genre.artworkUrl) {
                            genre.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                        }
                        if (artUri != null) {
                            AlbumArt(
                                uri = artUri,
                                modifier = Modifier.size(28.dp),
                                cornerRadius = 6.dp,
                                iconSize = 14.dp,
                                isActive = false,
                            )
                        }
                        Text(
                            text = genre.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSmartPlaylistsShelf(
    title: String,
    playlists: List<ServerSmartPlaylist>,
    readonlyBadge: String,
    onOpen: (ServerSmartPlaylist) -> Unit,
    onCreate: () -> Unit,
    onEdit: (ServerSmartPlaylist) -> Unit,
    onDelete: (ServerSmartPlaylist) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeSectionHeader(
            title = title,
            trailingControl = {
                IconButton(
                    onClick = onCreate,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_plus),
                        contentDescription = null,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            },
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(playlists, key = { it.id }) { pl ->
                val editable = pl.owned && !pl.synced
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .width(178.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpen(pl) },
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = pl.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (pl.synced) {
                                Text(
                                    text = readonlyBadge,
                                    fontSize = 10.sp,
                                    color = SonoraTextMuted,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            } else if (editable) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .clickable { onEdit(pl) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_sonora_edit),
                                            contentDescription = null,
                                            tint = SonoraTextSecondary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .clickable { onDelete(pl) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_sonora_trash),
                                            contentDescription = null,
                                            tint = SonoraTextMuted,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = strings.formatTracksCount(pl.songCount.toInt()),
                            fontSize = 11.sp,
                            color = SonoraTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
