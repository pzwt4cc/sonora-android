package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.data.SmartPlaylist
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage2StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import io.github.pzwt4cc.sonora_android.i18n.AppStrings
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemoteArtist
import uniffi.sonora_ffi.RemoteArtistDetail
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.fetchProviderAlbumTracks
import uniffi.sonora_ffi.fetchProviderArtistDetail
import uniffi.sonora_ffi.fetchProviderPlaylistTracks

internal enum class LibraryTab {
    Tracks,
    Albums,
    Artists,
    Playlists,
}

internal fun LibraryTab.title(strings: AppStrings): String = when (this) {
    LibraryTab.Tracks -> strings.libraryTabTracks
    LibraryTab.Albums -> strings.libraryTabAlbums
    LibraryTab.Artists -> strings.libraryTabArtists
    LibraryTab.Playlists -> strings.libraryTabPlaylists
}

internal fun LibraryTab.iconRes(): Int = when (this) {
    LibraryTab.Tracks -> R.drawable.ic_sonora_music_note
    LibraryTab.Albums -> R.drawable.ic_sonora_albums
    LibraryTab.Artists -> R.drawable.ic_sonora_artists
    LibraryTab.Playlists -> R.drawable.ic_sonora_playlists
}

internal sealed interface LibraryDetail {
    data class Album(val key: String) : LibraryDetail
    data class Artist(val key: String) : LibraryDetail
    data class Playlist(val id: String) : LibraryDetail
    data class SmartPlaylist(val id: String) : LibraryDetail
    data class RemotePlaylist(val playlist: uniffi.sonora_ffi.RemotePlaylist) : LibraryDetail
    data class RemoteAlbum(val album: uniffi.sonora_ffi.RemoteAlbum) : LibraryDetail
    data class RemoteArtist(val artist: uniffi.sonora_ffi.RemoteArtist) : LibraryDetail
    data class RemoteGenre(val genre: uniffi.sonora_ffi.RemoteGenre) : LibraryDetail
    data class LocalSong(val track: LocalTrack) : LibraryDetail
    data class RemoteSong(val track: RemoteTrack) : LibraryDetail
}

internal data class LibraryAlbum(
    val key: String,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
    val tracks: List<LocalTrack>,
)

internal data class LibraryArtist(
    val key: String,
    val name: String,
    val albumCount: Int,
    val tracks: List<LocalTrack>,
)

private val FILENAME_NUMBER_SEPS = arrayOf(".", " - ", " – ", " — ", " － ")

private fun trackNumberFromFilename(filePath: String): Int {
    if (filePath.isBlank()) return 0
    val name = filePath.substringAfterLast('/').substringAfterLast('\\')
    val stem = name.substringBeforeLast('.').trim()
    for (sep in FILENAME_NUMBER_SEPS) {
        val idx = stem.indexOf(sep)
        if (idx in 1..3) {
            val digits = stem.substring(0, idx)
            val rest = stem.substring(idx + sep.length).trim()
            if (digits.all { it.isDigit() } && rest.isNotEmpty()) {
                return digits.toIntOrNull() ?: 0
            }
        }
    }
    return 0
}

internal fun buildAlbums(tracks: List<LocalTrack>): List<LibraryAlbum> =
    tracks
        .groupBy { it.albumKey }
        .map { (key, group) ->
            val first = group.first()
            val primaryArtist = group
                .groupingBy { it.artist }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
                ?: first.artist
            val orderedTracks = group.sortedWith(
                compareBy<LocalTrack>(
                    { tr ->
                        val n = if (tr.trackNumber > 0) tr.trackNumber else trackNumberFromFilename(tr.filePath)
                        if (n > 0) n else Int.MAX_VALUE
                    },
                    { it.title.lowercase() },
                ),
            )
            LibraryAlbum(
                key = key,
                title = first.album,
                artist = primaryArtist,
                artworkUri = if (first.hasNamedAlbum) first.albumArtUri else null,
                tracks = orderedTracks,
            )
        }
        .sortedBy { it.title.lowercase() }

internal fun buildArtists(tracks: List<LocalTrack>): List<LibraryArtist> =
    tracks
        .groupBy { it.artist.trim().lowercase() }
        .map { (key, group) ->
            LibraryArtist(
                key = key,
                name = group.first().artist,
                albumCount = group.mapTo(HashSet()) { it.albumKey }.size,
                tracks = group,
            )
        }
        .sortedBy { it.name.lowercase() }

internal fun resolvePlaylistTracks(
    playlist: PlaylistRecord,
    trackByUri: Map<String, LocalTrack>,
    trackById: Map<String, LocalTrack>,
): List<LocalTrack> = playlist.trackIds.mapNotNull { tid ->
    trackByUri[tid] ?: trackById[tid]
}



@Composable
internal fun LibraryTabStrip(
    selectedTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier,
    pageProgressProvider: (() -> Float)? = null,
) {
    val strings = LocalAppStrings.current
    val fallbackIndexState = animateFloatAsState(
        targetValue = selectedTab.ordinal.toFloat(),
        animationSpec = SonoraTabSpring,
        label = "library_tab_indicator",
    )
    val latestPageProvider by rememberUpdatedState(pageProgressProvider)
    val currentProgress: () -> Float = remember {
        { latestPageProvider?.invoke() ?: fallbackIndexState.value }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .slidingTabIndicator(
                    tabCount = LibraryTab.entries.size,
                    progressProvider = { currentProgress() },
                ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LibraryTab.entries.forEach { tab ->
                val activeFraction by remember(tab.ordinal) {
                    derivedStateOf {
                        (1f - abs(currentProgress() - tab.ordinal.toFloat())).coerceIn(0f, 1f)
                    }
                }
                val itemColor = lerp(SonoraTextSecondary, SonoraOnPrimary, activeFraction)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes()),
                            contentDescription = null,
                            tint = itemColor,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = tab.title(strings),
                            fontSize = 11.sp,
                            fontWeight = if (activeFraction >= 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                            color = itemColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LibrarySourceSwitch(
    providerLabel: String,
    onDeviceLabel: String,
    showLocal: Boolean,
    onSelectLocal: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedIndex by animateFloatAsState(
        targetValue = if (showLocal) 1f else 0f,
        animationSpec = SonoraTabSpring,
        label = "library_source_indicator",
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .slidingTabIndicator(
                    tabCount = 2,
                    progressProvider = { animatedIndex },
                ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(providerLabel to false, onDeviceLabel to true).forEachIndexed { idx, (label, isLocal) ->
                val activeFraction = (1f - abs(animatedIndex - idx.toFloat())).coerceIn(0f, 1f)
                val itemColor = lerp(SonoraTextSecondary, SonoraOnPrimary, activeFraction)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectLocal(isLocal) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (activeFraction >= 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                        color = itemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AlbumsGrid(
    albums: List<LibraryAlbum>,
    bottomPadding: Dp,
    onAlbumClick: (LibraryAlbum) -> Unit,
    topPadding: Dp = 0.dp,
    header: (@Composable () -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    if (albums.isEmpty()) {
        if (header != null) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.padding(top = topPadding, start = 14.dp, end = 14.dp)) {
                    header()
                }
                EmptyLibraryMessage(strings.noAlbumsFound, bottomPadding)
            }
        } else {
            EmptyLibraryMessage(strings.noAlbumsFound, bottomPadding, topPadding = topPadding)
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = topPadding + if (header != null) 0.dp else 14.dp,
            bottom = bottomPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (header != null) {
            item(key = "sort_header", span = { GridItemSpan(maxLineSpan) }) {
                header()
            }
        }
        items(albums, key = { it.key }, contentType = { "album_grid_card" }) { album ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAlbumClick(album) },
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
                        uri = album.artworkUri,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 8.dp,
                        iconSize = 36.dp,
                        isActive = false,
                        imageSizePx = 512,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = album.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = album.artist,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ArtistsList(
    artists: List<LibraryArtist>,
    bottomPadding: Dp,
    onArtistClick: (LibraryArtist) -> Unit,
    topPadding: Dp = 0.dp,
    header: (@Composable () -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    if (artists.isEmpty()) {
        if (header != null) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.padding(top = topPadding)) {
                    header()
                }
                EmptyLibraryMessage(strings.noArtistsFound, bottomPadding)
            }
        } else {
            EmptyLibraryMessage(strings.noArtistsFound, bottomPadding, topPadding = topPadding)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
    ) {
        if (header != null) {
            item(key = "sort_header") {
                header()
            }
        }
        itemsIndexed(artists, key = { _, artist -> artist.key }, contentType = { _, _ -> "artist_row" }) { index, artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onArtistClick(artist) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SonoraSurface)
                        .border(1.dp, SonoraBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = artist.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextPrimary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = artist.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val albumsLabel = strings.formatAlbumsCount(artist.albumCount)
                    val tracksLabel = strings.formatTracksCount(artist.tracks.size)
                    Text(
                        text = "$albumsLabel · $tracksLabel",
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
            if (index < artists.lastIndex) {
                HorizontalDivider(
                    color = SonoraRowDivider,
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
    }
}

@Composable
internal fun PlaylistsTab(
    playlists: List<PlaylistRecord>,
    trackByUri: Map<String, LocalTrack>,
    trackById: Map<String, LocalTrack>,
    bottomPadding: Dp,
    onCreateClick: () -> Unit,
    onPlaylistClick: (PlaylistRecord) -> Unit,
    onDeleteClick: (PlaylistRecord) -> Unit,
    smartPlaylists: List<SmartPlaylist> = emptyList(),
    allTracks: List<LocalTrack> = emptyList(),
    playCounts: Map<String, Int> = emptyMap(),
    onCreateSmartClick: () -> Unit = {},
    onSmartPlaylistClick: (SmartPlaylist) -> Unit = {},
    onEditSmartClick: (SmartPlaylist) -> Unit = {},
    onDeleteSmartClick: (SmartPlaylist) -> Unit = {},
    onImportPlaylistClick: (() -> Unit)? = null,
    topPadding: Dp = 0.dp,
    header: (@Composable () -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val smartEvaluated = remember(smartPlaylists, allTracks, playCounts) {
        smartPlaylists.associate { it.id to SmartPlaylistsStore.evaluate(it, allTracks, playCounts) }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding + if (header != null) 0.dp else 12.dp, bottom = bottomPadding),
    ) {
        if (header != null) {
            item(key = "sort_header") {
                Column(modifier = Modifier.padding(bottom = 12.dp)) {
                    header()
                }
            }
        }
        item(key = "create_playlist_btn") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraPopover,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCreateClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_plus),
                            contentDescription = null,
                            tint = SonoraTextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = strings.newPlaylist,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraPopover,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCreateSmartClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_playlists),
                            contentDescription = null,
                            tint = SonoraTextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = s4.smartCreateTitle,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (onImportPlaylistClick != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onImportPlaylistClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_download),
                            contentDescription = null,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = s5.importPlaylist,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            }
        }

        if (smartPlaylists.isNotEmpty()) {
            itemsIndexed(smartPlaylists, key = { _, item -> "smart_${item.id}" }, contentType = { _, _ -> "smart_playlist_row" }) { index, smart ->
                val resolved = smartEvaluated[smart.id].orEmpty()
                val coverUri = resolved.firstOrNull()?.albumArtUri
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSmartPlaylistClick(smart) }
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, SonoraBorder, RoundedCornerShape(6.dp)),
                    ) {
                        AlbumArt(
                            uri = coverUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 6.dp,
                            iconSize = 18.dp,
                            isActive = false,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = smart.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${s4.smartEditTitle} · ${strings.formatTracksCount(resolved.size)}",
                            fontSize = 12.sp,
                            color = SonoraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { onEditSmartClick(smart) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_edit),
                            contentDescription = s4.smartEditTitle,
                            tint = SonoraTextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    IconButton(
                        onClick = { onDeleteSmartClick(smart) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_trash),
                            contentDescription = strings.deletePlaylistDesc,
                            tint = SonoraTextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (index < smartPlaylists.lastIndex || playlists.isNotEmpty()) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }
            }
        }

        if (playlists.isEmpty() && smartPlaylists.isEmpty()) {
            item(key = "empty_playlists") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.noPlaylistsYet,
                        fontSize = 14.sp,
                        color = SonoraTextSecondary,
                    )
                }
            }
        } else {
            itemsIndexed(playlists, key = { _, item -> item.id }) { index, playlist ->
                val resolved = remember(playlist.id, playlist.trackIds, trackByUri, trackById) {
                    resolvePlaylistTracks(playlist, trackByUri, trackById)
                }
                val coverUri = remember(playlist.coverPath, resolved) {
                    playlistCoverFile(playlist.coverPath)?.let(Uri::fromFile) ?: resolved.firstOrNull()?.albumArtUri
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlaylistClick(playlist) }
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, SonoraBorder, RoundedCornerShape(6.dp)),
                    ) {
                        AlbumArt(
                            uri = coverUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 6.dp,
                            iconSize = 18.dp,
                            isActive = false,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = playlist.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = if (playlist.description.isNotBlank()) {
                            "${strings.formatTracksCount(resolved.size)} · ${playlist.description}"
                        } else {
                            strings.formatTracksCount(resolved.size)
                        }
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = SonoraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { onDeleteClick(playlist) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_trash),
                            contentDescription = strings.deletePlaylistDesc,
                            tint = SonoraTextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (index < playlists.lastIndex) {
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

@Composable
internal fun AlbumDetailView(
    album: LibraryAlbum,
    isPinned: Boolean = false,
    nowPlayingId: String?,
    isPlaying: Boolean,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onPlayAll: () -> Unit,
    onShuffleAll: (() -> Unit)? = null,
    onTrackClick: (Int) -> Unit,
    onTrackMenuClick: (LocalTrack) -> Unit,
    onArtistClick: ((String) -> Unit)? = null,
    onCoverClick: ((Any) -> Unit)? = null,
    selectedTrackIds: Set<Long> = emptySet(),
    onToggleSelectTrack: ((LocalTrack) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(
            title = strings.albumDetailTitle,
            onBack = onBack,
            trailingAction = onTogglePin?.let { toggle ->
                {
                    IconButton(
                        onClick = toggle,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_pin),
                            contentDescription = if (isPinned) strings.unpinAction else strings.pinAction,
                            tint = if (isPinned) SonoraTextPrimary else SonoraTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "album_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                            .then(
                                if (album.artworkUri != null && onCoverClick != null) {
                                    Modifier.coverViewerClickable(cornerDp = 8.dp) { onCoverClick(album.artworkUri) }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        AlbumArt(
                            uri = album.artworkUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 8.dp,
                            iconSize = 36.dp,
                            isActive = false,
                            imageSizePx = 512,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = album.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(4.dp))
                                    .then(
                                        if (onArtistClick != null && album.artist.isNotBlank()) {
                                            Modifier.clickable { onArtistClick(album.artist) }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = album.artist,
                                    fontSize = 13.sp,
                                    color = if (onArtistClick != null) SonoraTextPrimary.copy(alpha = 0.85f) else SonoraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (onArtistClick != null && album.artist.isNotBlank()) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_chevron_right),
                                        contentDescription = strings.goToArtistAction,
                                        tint = SonoraTextMuted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Text(
                                text = " · ${strings.formatTracksCount(album.tracks.size)}",
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        PlayAllButton(onClick = onPlayAll, onShuffleClick = onShuffleAll)
                    }
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
            }

            itemsIndexed(album.tracks, key = { _, track -> track.id }, contentType = { _, _ -> "track_row" }) { index, track ->
                val isCurrent = nowPlayingId == track.id.toString()
                TrackRow(
                    index = index + 1,
                    track = track,
                    showIndex = showTrackNumbers,
                    compact = compactRows,
                    showCover = showCovers,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isPlaying,
                    selected = track.id in selectedTrackIds,
                    onClick = {
                        if (selectedTrackIds.isNotEmpty() && onToggleSelectTrack != null) {
                            onToggleSelectTrack(track)
                        } else {
                            onTrackClick(index)
                        }
                    },
                    onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                    onMenuClick = { onTrackMenuClick(track) },
                )
                if (index < album.tracks.lastIndex) {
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

@Composable
internal fun ArtistDetailView(
    artist: LibraryArtist,
    nowPlayingId: String?,
    isPlaying: Boolean,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMenuClick: (LocalTrack) -> Unit,
    selectedTrackIds: Set<Long> = emptySet(),
    onToggleSelectTrack: ((LocalTrack) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(title = strings.artistDetailTitle, onBack = onBack)
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "artist_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = artist.name,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val albumsLabel = strings.formatAlbumsCount(artist.albumCount)
                    val tracksLabel = strings.formatTracksCount(artist.tracks.size)
                    Text(
                        text = "$albumsLabel · $tracksLabel",
                        fontSize = 13.sp,
                        color = SonoraTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    PlayAllButton(onClick = onPlayAll)
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
            }

            itemsIndexed(artist.tracks, key = { _, track -> track.id }) { index, track ->
                val isCurrent = nowPlayingId == track.id.toString()
                TrackRow(
                    index = index + 1,
                    track = track,
                    subtitle = track.album,
                    showIndex = showTrackNumbers,
                    compact = compactRows,
                    showCover = showCovers,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isPlaying,
                    selected = track.id in selectedTrackIds,
                    onClick = {
                        if (selectedTrackIds.isNotEmpty() && onToggleSelectTrack != null) {
                            onToggleSelectTrack(track)
                        } else {
                            onTrackClick(index)
                        }
                    },
                    onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                    onMenuClick = { onTrackMenuClick(track) },
                )
                if (index < artist.tracks.lastIndex) {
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

@Composable
internal fun PlaylistDetailView(
    playlist: PlaylistRecord,
    tracks: List<LocalTrack>,
    isPinned: Boolean = false,
    nowPlayingId: String?,
    isPlaying: Boolean,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onDeletePlaylist: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onRemoveTrack: (LocalTrack) -> Unit,
    onEditPlaylist: (() -> Unit)? = null,
    onExportPlaylist: (() -> Unit)? = null,
    onCoverClick: ((Any) -> Unit)? = null,
    selectedTrackIds: Set<Long> = emptySet(),
    onToggleSelectTrack: ((LocalTrack) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val coverUri = remember(playlist.coverPath, tracks) {
        playlistCoverFile(playlist.coverPath)?.let(Uri::fromFile) ?: tracks.firstOrNull()?.albumArtUri
    }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(
            title = strings.playlistDetailTitle,
            onBack = onBack,
            trailingAction = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (onEditPlaylist != null) {
                        IconButton(
                            onClick = onEditPlaylist,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_edit),
                                contentDescription = s5.editPlaylist,
                                tint = SonoraTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (onExportPlaylist != null && tracks.isNotEmpty()) {
                        IconButton(
                            onClick = onExportPlaylist,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_download),
                                contentDescription = s5.exportPlaylist,
                                tint = SonoraTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (onTogglePin != null) {
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_pin),
                                contentDescription = if (isPinned) strings.unpinAction else strings.pinAction,
                                tint = if (isPinned) SonoraTextPrimary else SonoraTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onDeletePlaylist,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_trash),
                            contentDescription = strings.deletePlaylistDesc,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "playlist_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                            .then(
                                if (coverUri != null && onCoverClick != null) {
                                    Modifier.coverViewerClickable(cornerDp = 8.dp) { onCoverClick(coverUri) }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        AlbumArt(
                            uri = coverUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 8.dp,
                            iconSize = 30.dp,
                            isActive = false,
                            imageSizePx = 512,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = playlist.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (playlist.description.isNotBlank()) {
                            Text(
                                text = playlist.description,
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = strings.formatTracksCount(tracks.size),
                            fontSize = 13.sp,
                            color = SonoraTextSecondary,
                        )
                        if (tracks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            PlayAllButton(onClick = onPlayAll, onShuffleClick = onShuffleAll)
                        }
                    }
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
            }

            if (tracks.isEmpty()) {
                item(key = "playlist_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.emptyPlaylistHint,
                            fontSize = 13.sp,
                            color = SonoraTextSecondary,
                        )
                    }
                }
            } else {
                itemsIndexed(tracks, key = { idx, track -> "${track.id}_$idx" }, contentType = { _, _ -> "track_row" }) { index, track ->
                    val isCurrent = nowPlayingId == track.id.toString()
                    TrackRow(
                        index = index + 1,
                        track = track,
                        showIndex = showTrackNumbers,
                        compact = compactRows,
                        showCover = showCovers,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        selected = track.id in selectedTrackIds,
                        onClick = {
                            if (selectedTrackIds.isNotEmpty() && onToggleSelectTrack != null) {
                                onToggleSelectTrack(track)
                            } else {
                                onTrackClick(index)
                            }
                        },
                        onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                        trailingIconRes = R.drawable.ic_sonora_close,
                        trailingContentDescription = strings.removeFromPlaylistDesc,
                        onMenuClick = { onRemoveTrack(track) },
                    )
                    if (index < tracks.lastIndex) {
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

@Composable
internal fun RemotePlaylistDetailView(
    dataDir: String,
    playlist: RemotePlaylist,
    isPinned: Boolean = false,
    downloadedKeys: Set<String> = emptySet(),
    downloadingKeys: Set<String> = emptySet(),
    favoriteKeys: Set<String> = emptySet(),
    favoritesLoaded: Boolean = false,
    hiddenTrackKeys: Set<String> = emptySet(),
    onToggleFavoriteTrack: ((RemoteTrack) -> Unit)? = null,
    nowPlayingId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onDownloadAll: ((List<RemoteTrack>) -> Unit)? = null,
    onPlayTrack: (List<RemoteTrack>, Int) -> Unit,
    onShufflePlay: ((List<RemoteTrack>) -> Unit)? = null,
    onStartRadio: ((RemoteTrack) -> Unit)? = null,
    onPlayNext: ((List<RemoteTrack>) -> Unit)? = null,
    onAddToQueue: ((List<RemoteTrack>) -> Unit)? = null,
    onTrackMenuClick: ((RemoteTrack) -> Unit)? = null,
    onCoverClick: ((Any) -> Unit)? = null,
    selectedTrackKeys: Set<String> = emptySet(),
    onToggleSelectTrack: ((RemoteTrack) -> Unit)? = null,
    onTracksLoaded: ((List<RemoteTrack>) -> Unit)? = null,
    isPublic: Boolean? = null,
    onLoadVisibility: (() -> Unit)? = null,
    onTogglePublic: (() -> Unit)? = null,
    onEditPlaylist: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    onCopyLink: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    var tracks by remember(playlist.id) { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var loading by remember(playlist.id) { mutableStateOf(true) }
    var errorMessage by remember(playlist.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(playlist.id) { mutableIntStateOf(0) }
    var favoritesOnly by remember(playlist.id) { mutableStateOf(false) }
    var showCollectionMenu by remember(playlist.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val showCompactHeader by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }

    LaunchedEffect(dataDir, playlist.provider, playlist.id, reloadNonce) {
        loading = true
        errorMessage = null
        val res = withContext(Dispatchers.IO) {
            runCatching { fetchProviderPlaylistTracks(dataDir, playlist.provider, playlist.id) }
        }
        res.onSuccess { fetched ->
            tracks = fetched
        }.onFailure { err ->
            errorMessage = formatSonoraError(err, strings)
        }
        loading = false
    }

    val isLikedPlaylist = playlist.provider == "youtube" && (playlist.id == "LM" || playlist.id == "VLLM")
    val displayedTracks = remember(tracks, favoritesOnly, favoriteKeys, favoritesLoaded, hiddenTrackKeys, playlist.id, isLikedPlaylist) {
        val visible = tracks.filterNot { "${playlist.id}:${it.id}" in hiddenTrackKeys }
        if (favoritesOnly || (isLikedPlaylist && favoritesLoaded)) {
            visible.filter { "${it.provider}:${it.id}" in favoriteKeys }
        } else {
            visible
        }
    }
    LaunchedEffect(displayedTracks) {
        onTracksLoaded?.invoke(displayedTracks)
    }
    val coverUri = remember(playlist.artworkUrl, tracks) {
        playlist.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
            ?: tracks.firstOrNull()?.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    val hasPlaylistBulkDownload = onDownloadAll != null && tracks.isNotEmpty()
    val allPlaylistDownloaded = tracks.isNotEmpty() && tracks.all { "${it.provider}:${it.id}" in downloadedKeys }
    val anyPlaylistDownloading = tracks.any { "${it.provider}:${it.id}" in downloadingKeys }
    val playlistMeta = run {
        val count = if (tracks.isNotEmpty()) tracks.size else playlist.trackCount.toInt()
        when {
            count > 0 -> strings.formatTracksCount(count)
            playlist.subtitle.isNotBlank() -> playlist.subtitle
            else -> ""
        }
    }
    val hasPlaylistMenu = onTogglePin != null || hasPlaylistBulkDownload || displayedTracks.isNotEmpty() ||
        onTogglePublic != null || onEditPlaylist != null || onDeletePlaylist != null || onCopyLink != null
    LaunchedEffect(showCollectionMenu, playlist.provider, playlist.id) {
        if (showCollectionMenu) onLoadVisibility?.invoke()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(
            title = strings.playlistDetailTitle,
            onBack = onBack,
            compact = showCompactHeader,
            compactContent = {
                CompactCollectionTopBarContent(
                    coverUri = coverUri,
                    title = playlist.title,
                    allDownloaded = allPlaylistDownloaded,
                    anyDownloading = anyPlaylistDownloading,
                    menuActive = favoritesOnly,
                    onMenuClick = if (hasPlaylistMenu) {
                        { showCollectionMenu = true }
                    } else {
                        null
                    },
                    onDownloadClick = if (hasPlaylistBulkDownload) {
                        { if (!allPlaylistDownloaded && !anyPlaylistDownloading) onDownloadAll?.invoke(tracks) }
                    } else {
                        null
                    },
                    onShuffleClick = if (displayedTracks.isNotEmpty()) {
                        onShufflePlay?.let { fn -> { fn(displayedTracks) } }
                    } else {
                        null
                    },
                    onPlayClick = if (displayedTracks.isNotEmpty()) {
                        { onPlayTrack(displayedTracks, 0) }
                    } else {
                        null
                    },
                )
            },
        )
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "remote_playlist_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                            .then(
                                if (coverUri != null && onCoverClick != null) {
                                    Modifier.coverViewerClickable(cornerDp = 8.dp) { onCoverClick(coverUri) }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        AlbumArt(
                            uri = coverUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 8.dp,
                            iconSize = 30.dp,
                            isActive = false,
                            imageSizePx = 512,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = playlist.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val count = if (tracks.isNotEmpty()) tracks.size else playlist.trackCount.toInt()
                        val meta = when {
                            count > 0 -> strings.formatTracksCount(count)
                            playlist.subtitle.isNotBlank() -> playlist.subtitle
                            else -> ""
                        }
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (displayedTracks.isNotEmpty() || hasPlaylistMenu) {
                    CollectionActionRow(
                        onPlayClick = if (displayedTracks.isNotEmpty()) {
                            { onPlayTrack(displayedTracks, 0) }
                        } else {
                            null
                        },
                        onShuffleClick = if (displayedTracks.isNotEmpty()) {
                            onShufflePlay?.let { fn -> { fn(displayedTracks) } }
                        } else {
                            null
                        },
                        allDownloaded = allPlaylistDownloaded,
                        anyDownloading = anyPlaylistDownloading,
                        onDownloadClick = if (hasPlaylistBulkDownload) {
                            { if (!allPlaylistDownloaded && !anyPlaylistDownloading) onDownloadAll?.invoke(tracks) }
                        } else {
                            null
                        },
                        menuActive = favoritesOnly,
                        onMenuClick = if (hasPlaylistMenu) {
                            { showCollectionMenu = true }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    )
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
            }

            when {
                loading && tracks.isEmpty() -> {
                    item(key = "remote_playlist_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = SonoraTextPrimary,
                            )
                        }
                    }
                }

                errorMessage != null && tracks.isEmpty() -> {
                    item(key = "remote_playlist_error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                            OutlinedButton(
                                shape = SonoraButtonShape,
                                onClick = { reloadNonce++ },
                                border = BorderStroke(1.dp, SonoraBorder),
                            ) {
                                Text(strings.retryAction, color = SonoraTextPrimary)
                            }
                        }
                    }
                }

                tracks.isEmpty() -> {
                    item(key = "remote_playlist_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.providerEmptyPlaylist,
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                            )
                        }
                    }
                }

                displayedTracks.isEmpty() -> {
                    item(key = "remote_playlist_fav_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.noMatchingTracks,
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                            )
                        }
                    }
                }

                else -> {
                    itemsIndexed(displayedTracks, key = { idx, tr -> "${tr.id}_$idx" }, contentType = { _, _ -> "remote_track_row" }) { index, track ->
                        val isCurrent = nowPlayingId == track.id
                        val trackKey = "${track.provider}:${track.id}"
                        RemoteTrackRow(
                            index = index + 1,
                            track = track,
                            showIndex = showTrackNumbers,
                            compact = compactRows,
                            showCover = showCovers,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isResolving = resolvingTrackId == track.id,
                            isDownloaded = trackKey in downloadedKeys,
                            isDownloading = trackKey in downloadingKeys,
                            isFavorite = trackKey in favoriteKeys,
                            selected = trackKey in selectedTrackKeys,
                            onClick = {
                                if (selectedTrackKeys.isNotEmpty() && onToggleSelectTrack != null) {
                                    onToggleSelectTrack(track)
                                } else {
                                    onPlayTrack(displayedTracks, index)
                                }
                            },
                            onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                            onToggleFavorite = if (onToggleFavoriteTrack != null && track.provider in FAVORITE_PROVIDERS) {
                                { onToggleFavoriteTrack(track) }
                            } else {
                                null
                            },
                            onMenuClick = onTrackMenuClick?.let { handler -> { handler(track) } },
                        )
                        if (index < displayedTracks.lastIndex) {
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
    if (showCollectionMenu) {
        val firstTrack = displayedTracks.firstOrNull()
        RemoteCollectionActionsDialog(
            title = playlist.title,
            subtitle = playlistMeta,
            playLabel = strings.playAll,
            isPinned = isPinned,
            allDownloaded = allPlaylistDownloaded,
            anyDownloading = anyPlaylistDownloading,
            onDismiss = { showCollectionMenu = false },
            onDownloadAll = null,
            onTogglePin = onTogglePin?.let { toggle ->
                {
                    showCollectionMenu = false
                    toggle()
                }
            },
            onPlay = if (displayedTracks.isNotEmpty()) {
                {
                    showCollectionMenu = false
                    onPlayTrack(displayedTracks, 0)
                }
            } else {
                null
            },
            onStartRadio = if (firstTrack != null && playlist.provider in RADIO_PROVIDERS && onStartRadio != null) {
                {
                    showCollectionMenu = false
                    onStartRadio(firstTrack)
                }
            } else {
                null
            },
            onPlayNext = if (displayedTracks.isNotEmpty() && onPlayNext != null) {
                {
                    showCollectionMenu = false
                    onPlayNext(displayedTracks)
                }
            } else {
                null
            },
            onAddToQueue = if (displayedTracks.isNotEmpty() && onAddToQueue != null) {
                {
                    showCollectionMenu = false
                    onAddToQueue(displayedTracks)
                }
            } else {
                null
            },
            favoritesOnly = favoritesOnly,
            onToggleFavoritesOnly = if (!isLikedPlaylist && tracks.isNotEmpty() && playlist.provider in FAVORITE_PROVIDERS &&
                (onToggleFavoriteTrack != null || tracks.any { "${it.provider}:${it.id}" in favoriteKeys })
            ) {
                {
                    showCollectionMenu = false
                    favoritesOnly = !favoritesOnly
                }
            } else {
                null
            },
            isPublic = isPublic,
            onTogglePublic = onTogglePublic?.let { fn ->
                {
                    showCollectionMenu = false
                    fn()
                }
            },
            onEditPlaylist = onEditPlaylist?.let { fn ->
                {
                    showCollectionMenu = false
                    fn()
                }
            },
            onDeletePlaylist = onDeletePlaylist?.let { fn ->
                {
                    showCollectionMenu = false
                    fn()
                }
            },
            onCopyLink = onCopyLink?.let { fn ->
                {
                    showCollectionMenu = false
                    fn()
                }
            },
        )
    }
}

@Composable
internal fun RemoteAlbumDetailView(
    dataDir: String,
    album: RemoteAlbum,
    isPinned: Boolean = false,
    downloadedKeys: Set<String> = emptySet(),
    downloadingKeys: Set<String> = emptySet(),
    favoriteKeys: Set<String> = emptySet(),
    onToggleFavoriteTrack: ((RemoteTrack) -> Unit)? = null,
    nowPlayingId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onDownloadAll: ((List<RemoteTrack>) -> Unit)? = null,
    onPlayTrack: (List<RemoteTrack>, Int) -> Unit,
    onShufflePlay: ((List<RemoteTrack>) -> Unit)? = null,
    onStartRadio: ((RemoteTrack) -> Unit)? = null,
    onPlayNext: ((List<RemoteTrack>) -> Unit)? = null,
    onAddToQueue: ((List<RemoteTrack>) -> Unit)? = null,
    onArtistClick: ((String) -> Unit)? = null,
    onTrackMenuClick: ((RemoteTrack) -> Unit)? = null,
    onCoverClick: ((Any) -> Unit)? = null,
    selectedTrackKeys: Set<String> = emptySet(),
    onToggleSelectTrack: ((RemoteTrack) -> Unit)? = null,
    onTracksLoaded: ((List<RemoteTrack>) -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavoriteAlbum: (() -> Unit)? = null,
    onAddAlbumToPlaylist: ((List<RemoteTrack>) -> Unit)? = null,
    onCopyLink: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    var tracks by remember(album.id) { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var loading by remember(album.id) { mutableStateOf(true) }
    var errorMessage by remember(album.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(album.id) { mutableIntStateOf(0) }
    var favoritesOnly by remember(album.id) { mutableStateOf(false) }
    var showCollectionMenu by remember(album.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val showCompactHeader by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }

    LaunchedEffect(dataDir, album.provider, album.id, reloadNonce) {
        loading = true
        errorMessage = null
        val res = withContext(Dispatchers.IO) {
            runCatching { fetchProviderAlbumTracks(dataDir, album.provider, album.id) }
        }
        res.onSuccess { fetched ->
            tracks = fetched
        }.onFailure { err ->
            errorMessage = formatSonoraError(err, strings)
        }
        loading = false
    }

    val displayedTracks = remember(tracks, favoritesOnly, favoriteKeys) {
        if (favoritesOnly) tracks.filter { "${it.provider}:${it.id}" in favoriteKeys } else tracks
    }
    LaunchedEffect(displayedTracks) {
        onTracksLoaded?.invoke(displayedTracks)
    }
    val coverUri = remember(album.artworkUrl, tracks) {
        album.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
            ?: tracks.firstOrNull()?.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    val hasAlbumBulkDownload = onDownloadAll != null && tracks.isNotEmpty()
    val allAlbumDownloaded = tracks.isNotEmpty() && tracks.all { "${it.provider}:${it.id}" in downloadedKeys }
    val anyAlbumDownloading = tracks.any { "${it.provider}:${it.id}" in downloadingKeys }
    val albumMenuSubtitle = buildString {
        if (album.artist.isNotBlank()) append(album.artist)
        album.year?.let { y ->
            if (isNotEmpty()) append(" · ")
            append(y)
        }
        if (tracks.isNotEmpty()) {
            if (isNotEmpty()) append(" · ")
            append(strings.formatTracksCount(tracks.size))
        }
    }
    val hasAlbumMenu = onTogglePin != null || hasAlbumBulkDownload || displayedTracks.isNotEmpty() ||
        onToggleFavoriteAlbum != null || onCopyLink != null

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(
            title = strings.albumDetailTitle,
            onBack = onBack,
            compact = showCompactHeader,
            compactContent = {
                CompactCollectionTopBarContent(
                    coverUri = coverUri,
                    title = album.title,
                    allDownloaded = allAlbumDownloaded,
                    anyDownloading = anyAlbumDownloading,
                    menuActive = favoritesOnly,
                    onMenuClick = if (hasAlbumMenu) {
                        { showCollectionMenu = true }
                    } else {
                        null
                    },
                    onDownloadClick = if (hasAlbumBulkDownload) {
                        { if (!allAlbumDownloaded && !anyAlbumDownloading) onDownloadAll?.invoke(tracks) }
                    } else {
                        null
                    },
                    onShuffleClick = if (displayedTracks.isNotEmpty()) {
                        onShufflePlay?.let { fn -> { fn(displayedTracks) } }
                    } else {
                        null
                    },
                    onPlayClick = if (displayedTracks.isNotEmpty()) {
                        { onPlayTrack(displayedTracks, 0) }
                    } else {
                        null
                    },
                )
            },
        )
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "remote_album_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                            .then(
                                if (coverUri != null && onCoverClick != null) {
                                    Modifier.coverViewerClickable(cornerDp = 8.dp) { onCoverClick(coverUri) }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        AlbumArt(
                            uri = coverUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 8.dp,
                            iconSize = 36.dp,
                            isActive = false,
                            imageSizePx = 512,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = album.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val tailMeta = buildString {
                            album.year?.let { y -> append(y) }
                            if (tracks.isNotEmpty()) {
                                if (isNotEmpty()) append(" · ")
                                append(strings.formatTracksCount(tracks.size))
                            }
                        }
                        if (album.artist.isNotBlank() || tailMeta.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (album.artist.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .clip(RoundedCornerShape(4.dp))
                                            .then(
                                                if (onArtistClick != null) {
                                                    Modifier.clickable { onArtistClick(album.artist) }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = album.artist,
                                            fontSize = 13.sp,
                                            color = if (onArtistClick != null) SonoraTextPrimary.copy(alpha = 0.85f) else SonoraTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (onArtistClick != null) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_sonora_chevron_right),
                                                contentDescription = strings.goToArtistAction,
                                                tint = SonoraTextMuted,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                }
                                if (tailMeta.isNotEmpty()) {
                                    Text(
                                        text = if (album.artist.isNotBlank()) " · $tailMeta" else tailMeta,
                                        fontSize = 13.sp,
                                        color = SonoraTextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                if (displayedTracks.isNotEmpty() || hasAlbumMenu) {
                    CollectionActionRow(
                        onPlayClick = if (displayedTracks.isNotEmpty()) {
                            { onPlayTrack(displayedTracks, 0) }
                        } else {
                            null
                        },
                        onShuffleClick = if (displayedTracks.isNotEmpty()) {
                            onShufflePlay?.let { fn -> { fn(displayedTracks) } }
                        } else {
                            null
                        },
                        isFavorite = isFavorite,
                        onFavoriteClick = onToggleFavoriteAlbum,
                        allDownloaded = allAlbumDownloaded,
                        anyDownloading = anyAlbumDownloading,
                        onDownloadClick = if (hasAlbumBulkDownload) {
                            { if (!allAlbumDownloaded && !anyAlbumDownloading) onDownloadAll?.invoke(tracks) }
                        } else {
                            null
                        },
                        menuActive = favoritesOnly,
                        onMenuClick = if (hasAlbumMenu) {
                            { showCollectionMenu = true }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    )
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
            }

            when {
                loading && tracks.isEmpty() -> {
                    item(key = "remote_album_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = SonoraTextPrimary,
                            )
                        }
                    }
                }

                errorMessage != null && tracks.isEmpty() -> {
                    item(key = "remote_album_error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                            OutlinedButton(
                                shape = SonoraButtonShape,
                                onClick = { reloadNonce++ },
                                border = BorderStroke(1.dp, SonoraBorder),
                            ) {
                                Text(strings.retryAction, color = SonoraTextPrimary)
                            }
                        }
                    }
                }

                tracks.isEmpty() -> {
                    item(key = "remote_album_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.remoteEmptyLibrary,
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                            )
                        }
                    }
                }

                displayedTracks.isEmpty() -> {
                    item(key = "remote_album_fav_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.noMatchingTracks,
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                            )
                        }
                    }
                }

                else -> {
                    itemsIndexed(displayedTracks, key = { idx, tr -> "${tr.id}_$idx" }, contentType = { _, _ -> "remote_track_row" }) { index, track ->
                        val isCurrent = nowPlayingId == track.id
                        val trackKey = "${track.provider}:${track.id}"
                        RemoteTrackRow(
                            index = index + 1,
                            track = track,
                            showIndex = showTrackNumbers,
                            compact = compactRows,
                            showCover = showCovers,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isResolving = resolvingTrackId == track.id,
                            isDownloaded = trackKey in downloadedKeys,
                            isDownloading = trackKey in downloadingKeys,
                            isFavorite = trackKey in favoriteKeys,
                            selected = trackKey in selectedTrackKeys,
                            onClick = {
                                if (selectedTrackKeys.isNotEmpty() && onToggleSelectTrack != null) {
                                    onToggleSelectTrack(track)
                                } else {
                                    onPlayTrack(displayedTracks, index)
                                }
                            },
                            onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                            onToggleFavorite = if (onToggleFavoriteTrack != null && track.provider in FAVORITE_PROVIDERS) {
                                { onToggleFavoriteTrack(track) }
                            } else {
                                null
                            },
                            onMenuClick = onTrackMenuClick?.let { handler -> { handler(track) } },
                        )
                        if (index < displayedTracks.lastIndex) {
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
    if (showCollectionMenu) {
        val firstTrack = displayedTracks.firstOrNull()
        RemoteCollectionActionsDialog(
            title = album.title,
            subtitle = albumMenuSubtitle,
            playLabel = strings.playAll,
            isPinned = isPinned,
            allDownloaded = allAlbumDownloaded,
            anyDownloading = anyAlbumDownloading,
            onDismiss = { showCollectionMenu = false },
            onDownloadAll = null,
            onTogglePin = onTogglePin?.let { toggle ->
                {
                    showCollectionMenu = false
                    toggle()
                }
            },
            onPlay = if (displayedTracks.isNotEmpty()) {
                {
                    showCollectionMenu = false
                    onPlayTrack(displayedTracks, 0)
                }
            } else {
                null
            },
            onStartRadio = if (firstTrack != null && album.provider in RADIO_PROVIDERS && onStartRadio != null) {
                {
                    showCollectionMenu = false
                    onStartRadio(firstTrack)
                }
            } else {
                null
            },
            onPlayNext = if (displayedTracks.isNotEmpty() && onPlayNext != null) {
                {
                    showCollectionMenu = false
                    onPlayNext(displayedTracks)
                }
            } else {
                null
            },
            onAddToQueue = if (displayedTracks.isNotEmpty() && onAddToQueue != null) {
                {
                    showCollectionMenu = false
                    onAddToQueue(displayedTracks)
                }
            } else {
                null
            },
            favoritesOnly = favoritesOnly,
            onToggleFavoritesOnly = if (tracks.isNotEmpty() && album.provider in FAVORITE_PROVIDERS &&
                (onToggleFavoriteTrack != null || tracks.any { "${it.provider}:${it.id}" in favoriteKeys })
            ) {
                {
                    showCollectionMenu = false
                    favoritesOnly = !favoritesOnly
                }
            } else {
                null
            },
            isFavorite = false,
            onToggleFavorite = null,
            onAddToPlaylist = if (tracks.isNotEmpty() && onAddAlbumToPlaylist != null) {
                {
                    showCollectionMenu = false
                    onAddAlbumToPlaylist(tracks)
                }
            } else {
                null
            },
            onCopyLink = onCopyLink?.let { fn ->
                {
                    showCollectionMenu = false
                    fn()
                }
            },
        )
    }
}

@Composable
internal fun RemoteArtistDetailView(
    dataDir: String,
    artist: RemoteArtist,
    downloadedKeys: Set<String> = emptySet(),
    downloadingKeys: Set<String> = emptySet(),
    favoriteKeys: Set<String> = emptySet(),
    onToggleFavoriteTrack: ((RemoteTrack) -> Unit)? = null,
    nowPlayingId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayTrack: (List<RemoteTrack>, Int) -> Unit,
    onAlbumClick: (RemoteAlbum) -> Unit,
    onTrackMenuClick: ((RemoteTrack) -> Unit)? = null,
    onCoverClick: ((Any) -> Unit)? = null,
    selectedTrackKeys: Set<String> = emptySet(),
    onToggleSelectTrack: ((RemoteTrack) -> Unit)? = null,
    onTracksLoaded: ((List<RemoteTrack>) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    var detail by remember(artist.id) { mutableStateOf<RemoteArtistDetail?>(null) }
    var loading by remember(artist.id) { mutableStateOf(true) }
    var errorMessage by remember(artist.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(artist.id) { mutableIntStateOf(0) }
    var showFullBio by remember(artist.id) { mutableStateOf(false) }
    var releaseFilter by remember(artist.id) { mutableStateOf("all") }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    LaunchedEffect(dataDir, artist.provider, artist.id, reloadNonce) {
        loading = true
        errorMessage = null
        val res = withContext(Dispatchers.IO) {
            runCatching { fetchProviderArtistDetail(dataDir, artist.provider, artist.id) }
        }
        res.onSuccess { fetched ->
            detail = fetched
        }.onFailure { err ->
            errorMessage = formatSonoraError(err, strings)
        }
        loading = false
    }

    val resolvedArtist = detail?.artist ?: artist
    val topTracks = detail?.topTracks.orEmpty()
    val albums = detail?.albums.orEmpty()
    val appearsOn = detail?.appearsOn.orEmpty()
    val biography = detail?.biography?.trim()?.takeIf { it.isNotEmpty() }
    LaunchedEffect(topTracks) {
        onTracksLoaded?.invoke(topTracks)
    }
    val artworkUri = remember(resolvedArtist.artworkUrl, artist.artworkUrl) {
        (resolvedArtist.artworkUrl ?: artist.artworkUrl)?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(title = strings.artistDetailTitle, onBack = onBack)
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "remote_artist_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .then(
                                if (artworkUri != null && onCoverClick != null) {
                                    Modifier.coverViewerClickable(cornerDp = 38.dp) { onCoverClick(artworkUri) }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        RemoteArtistAvatar(
                            name = resolvedArtist.name,
                            artworkUri = artworkUri,
                            size = 76.dp,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = resolvedArtist.name,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = resolvedArtist.subtitle.ifBlank { artist.subtitle }
                        val meta = buildString {
                            if (sub.isNotBlank()) append(sub)
                            if (albums.isNotEmpty()) {
                                if (isNotEmpty()) append(" · ")
                                append(strings.formatAlbumsCount(albums.size))
                            }
                        }
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (topTracks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            PlayAllButton(onClick = { onPlayTrack(topTracks, 0) })
                        }
                    }
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
            }

            when {
                loading && detail == null -> {
                    item(key = "remote_artist_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = SonoraTextPrimary,
                            )
                        }
                    }
                }

                errorMessage != null && detail == null -> {
                    item(key = "remote_artist_error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                            OutlinedButton(
                                shape = SonoraButtonShape,
                                onClick = { reloadNonce++ },
                                border = BorderStroke(1.dp, SonoraBorder),
                            ) {
                                Text(strings.retryAction, color = SonoraTextPrimary)
                            }
                        }
                    }
                }

                topTracks.isEmpty() && albums.isEmpty() && appearsOn.isEmpty() -> {
                    item(key = "remote_artist_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.remoteEmptyLibrary,
                                fontSize = 13.sp,
                                color = SonoraTextSecondary,
                            )
                        }
                    }
                }

                else -> {
                    if (biography != null) {
                        item(key = "artist_bio") {
                            AboutArtistCard(
                                biography = biography,
                                onOpenFull = { showFullBio = true },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                    if (topTracks.isNotEmpty()) {
                        item(key = "artist_tracks_header") {
                            Text(
                                text = strings.libraryTabTracks,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SonoraTextPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                        itemsIndexed(topTracks, key = { idx, tr -> "ar_tr_${tr.id}_$idx" }) { index, track ->
                            val isCurrent = nowPlayingId == track.id
                            val trackKey = "${track.provider}:${track.id}"
                            RemoteTrackRow(
                                index = index + 1,
                                track = track,
                                showIndex = showTrackNumbers,
                                compact = compactRows,
                                showCover = showCovers,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                isResolving = resolvingTrackId == track.id,
                                isDownloaded = trackKey in downloadedKeys,
                                isDownloading = trackKey in downloadingKeys,
                                isFavorite = trackKey in favoriteKeys,
                                selected = trackKey in selectedTrackKeys,
                                onClick = {
                                    if (selectedTrackKeys.isNotEmpty() && onToggleSelectTrack != null) {
                                        onToggleSelectTrack(track)
                                    } else {
                                        onPlayTrack(topTracks, index)
                                    }
                                },
                                onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                                onToggleFavorite = if (onToggleFavoriteTrack != null && track.provider in FAVORITE_PROVIDERS) {
                                    { onToggleFavoriteTrack(track) }
                                } else {
                                    null
                                },
                                onMenuClick = onTrackMenuClick?.let { handler -> { handler(track) } },
                            )
                            if (index < topTracks.lastIndex) {
                                HorizontalDivider(
                                    color = SonoraRowDivider,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                )
                            }
                        }
                    }

                    if (albums.isNotEmpty()) {
                        val releaseKinds = albums.map { it.releaseType.lowercase().ifBlank { "album" } }.distinct()
                        val filteredAlbums = if (releaseFilter == "all" || releaseKinds.size <= 1) {
                            albums
                        } else {
                            albums.filter { it.releaseType.lowercase().ifBlank { "album" } == releaseFilter }
                        }
                        item(key = "artist_albums_header") {
                            Column(
                                modifier = Modifier.padding(top = 18.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = strings.libraryTabAlbums,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                )
                                if (releaseKinds.size > 1) {
                                    val filterOptions = buildList {
                                        add("all" to s5.releaseFilterAll)
                                        if ("album" in releaseKinds) add("album" to s5.releaseFilterAlbums)
                                        if ("single" in releaseKinds) add("single" to s5.releaseFilterSingles)
                                        if ("ep" in releaseKinds) add("ep" to s5.releaseFilterEps)
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        lazyRowItems(filterOptions, key = { it.first }) { (key, label) ->
                                            val active = releaseFilter == key
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (active) SonoraPrimary else SonoraSurface,
                                                border = BorderStroke(1.dp, if (active) SonoraPrimary else SonoraBorder),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { releaseFilter = key },
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (active) SonoraOnPrimary else SonoraTextSecondary,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val rows = filteredAlbums.chunked(2)
                        itemsIndexed(rows, key = { idx, _ -> "ar_alb_row_${releaseFilter}_$idx" }) { _, rowAlbums ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .padding(bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rowAlbums.forEach { album ->
                                    RemoteAlbumGridCard(
                                        album = album,
                                        onClick = { onAlbumClick(album) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowAlbums.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (appearsOn.isNotEmpty()) {
                        item(key = "artist_appears_header") {
                            Text(
                                text = strings.artistAppearsOnTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SonoraTextPrimary,
                                modifier = Modifier.padding(
                                    start = 14.dp,
                                    end = 14.dp,
                                    top = 18.dp,
                                    bottom = 10.dp,
                                ),
                            )
                        }
                        val appearsRows = appearsOn.chunked(2)
                        itemsIndexed(appearsRows, key = { idx, _ -> "ar_app_row_$idx" }) { _, rowAlbums ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .padding(bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rowAlbums.forEach { album ->
                                    RemoteAlbumGridCard(
                                        album = album,
                                        onClick = { onAlbumClick(album) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowAlbums.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showFullBio && biography != null) {
        AboutArtistDialog(
            artistName = resolvedArtist.name,
            artworkUrl = resolvedArtist.artworkUrl ?: artist.artworkUrl,
            biography = biography,
            onDismiss = { showFullBio = false },
        )
    }
}

@Composable
internal fun DetailTopBar(
    title: String,
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
    compactContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 6.dp,
                end = 10.dp,
                top = if (compactContent != null) 10.dp else 8.dp,
                bottom = if (compactContent != null) 10.dp else 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sonora_chevron_left),
                contentDescription = LocalAppStrings.current.back,
                tint = SonoraTextPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        if (compactContent != null) {
            AnimatedContent(
                targetState = compact,
                modifier = Modifier
                    .weight(1f)
                    .clipToBounds(),
                transitionSpec = {
                    val enterOffset: (Int) -> Int = { fullHeight ->
                        if (targetState) fullHeight / 2 else -fullHeight / 2
                    }
                    val exitOffset: (Int) -> Int = { fullHeight ->
                        if (targetState) -fullHeight / 2 else fullHeight / 2
                    }
                    (slideInVertically(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        initialOffsetY = enterOffset,
                    ) + fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))) togetherWith
                        (slideOutVertically(
                            animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
                            targetOffsetY = exitOffset,
                        ) + fadeOut(animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)))
                },
                label = "detail_topbar_compact",
            ) { isCompact ->
                if (isCompact) {
                    compactContent()
                } else {
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
                modifier = Modifier.weight(1f),
            )
            trailingAction?.invoke()
        }
    }
}

@Composable
private fun CompactCollectionTopBarContent(
    coverUri: Uri?,
    title: String,
    allDownloaded: Boolean = false,
    anyDownloading: Boolean = false,
    menuActive: Boolean = false,
    onMenuClick: (() -> Unit)? = null,
    onDownloadClick: (() -> Unit)? = null,
    onShuffleClick: (() -> Unit)? = null,
    onPlayClick: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AlbumArt(
            uri = coverUri,
            modifier = Modifier.size(38.dp),
            cornerRadius = 6.dp,
            iconSize = 16.dp,
            isActive = false,
            imageSizePx = 160,
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = SonoraTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // Desktop compact header order: ..., Download, Shuffle, Play.
        if (onMenuClick != null) {
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_ellipsis),
                    contentDescription = null,
                    tint = if (menuActive) SonoraPrimary else SonoraTextSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        if (onDownloadClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !allDownloaded && !anyDownloading, onClick = onDownloadClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (anyDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.6.dp,
                            color = SonoraTextPrimary,
                        )
                    } else {
                        Icon(
                            painter = painterResource(
                                if (allDownloaded) R.drawable.ic_sonora_check else R.drawable.ic_sonora_download,
                            ),
                            contentDescription = s2.menuDownload,
                            tint = if (allDownloaded) SonoraPrimary else SonoraTextPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
        if (onShuffleClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onShuffleClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_shuffle),
                        contentDescription = strings.shuffleMixDesc,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        if (onPlayClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraPrimary,
                modifier = Modifier
                    .size(width = 38.dp, height = 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onPlayClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_play),
                        contentDescription = strings.playAction,
                        tint = SonoraOnPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CollectionActionRow(
    onPlayClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onShuffleClick: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onFavoriteClick: (() -> Unit)? = null,
    allDownloaded: Boolean = false,
    anyDownloading: Boolean = false,
    onDownloadClick: (() -> Unit)? = null,
    menuActive: Boolean = false,
    onMenuClick: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onPlayClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraPrimary,
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onPlayClick),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_play),
                        contentDescription = null,
                        tint = SonoraOnPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = strings.playAction,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraOnPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (onShuffleClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .size(width = 38.dp, height = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onShuffleClick),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_shuffle),
                        contentDescription = strings.shuffleMixDesc,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (onFavoriteClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isFavorite) SonoraPrimary.copy(alpha = 0.14f) else SonoraSurface,
                border = BorderStroke(1.dp, if (isFavorite) SonoraPrimary.copy(alpha = 0.45f) else SonoraBorder),
                modifier = Modifier
                    .size(width = 38.dp, height = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onFavoriteClick),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(
                            if (isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                        ),
                        contentDescription = if (isFavorite) {
                            strings.removeFromFavoritesAction
                        } else {
                            strings.addToFavoritesAction
                        },
                        tint = if (isFavorite) SonoraPrimary else SonoraTextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (onDownloadClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .size(width = 38.dp, height = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !allDownloaded && !anyDownloading, onClick = onDownloadClick),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (anyDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 1.6.dp,
                            color = SonoraTextPrimary,
                        )
                    } else {
                        Icon(
                            painter = painterResource(
                                if (allDownloaded) R.drawable.ic_sonora_check else R.drawable.ic_sonora_download,
                            ),
                            contentDescription = s2.menuDownload,
                            tint = if (allDownloaded) SonoraPrimary else SonoraTextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        if (onMenuClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (menuActive) SonoraPrimary.copy(alpha = 0.14f) else SonoraSurface,
                border = BorderStroke(1.dp, if (menuActive) SonoraPrimary.copy(alpha = 0.45f) else SonoraBorder),
                modifier = Modifier
                    .size(width = 38.dp, height = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onMenuClick),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_ellipsis),
                        contentDescription = null,
                        tint = if (menuActive) SonoraPrimary else SonoraTextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayAllButton(
    onClick: () -> Unit,
    onShuffleClick: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = SonoraPrimary,
            modifier = Modifier
                .weight(1f, fill = false)
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_play),
                    contentDescription = null,
                    tint = SonoraOnPrimary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = strings.playAll,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraOnPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onShuffleClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .size(width = 38.dp, height = 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onShuffleClick),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_shuffle),
                        contentDescription = strings.shuffleMixDesc,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryMessage(text: String, bottomPadding: Dp, topPadding: Dp = 0.dp) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPadding, bottom = bottomPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            color = SonoraTextSecondary,
        )
    }
}

@Composable
internal fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Boolean) -> Unit,
    providerLabel: String? = null,
    defaultToRemote: Boolean = false,
    onImportPlaylist: (() -> Unit)? = null,
    onImportFolder: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var useRemote by remember(providerLabel, defaultToRemote) {
        mutableStateOf(providerLabel != null && defaultToRemote)
    }
    val valid = name.trim().isNotEmpty()

    SonoraModalDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = strings.createPlaylistTitle,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (providerLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(true to providerLabel, false to strings.localFilesLabel).forEach { (remoteOpt, label) ->
                                val active = useRemote == remoteOpt
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) SonoraTableActive else Color.Transparent)
                                        .clickable { useRemote = remoteOpt }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (active) SonoraTextPrimary else SonoraTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (name.isEmpty()) {
                            Text(
                                text = strings.playlistNameHint,
                                fontSize = 14.sp,
                                color = SonoraTextMuted,
                            )
                        }
                        BasicTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = SonoraTextPrimary,
                                fontSize = 14.sp,
                            ),
                            cursorBrush = SolidColor(SonoraTextPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (!useRemote && (onImportPlaylist != null || onImportFolder != null)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (onImportPlaylist != null) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable {
                                        onDismiss()
                                        onImportPlaylist()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_playlists),
                                        contentDescription = null,
                                        tint = SonoraTextSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = strings.importPlaylistButton,
                                        fontSize = 12.sp,
                                        color = SonoraTextPrimary,
                                    )
                                }
                            }
                        }
                        if (onImportFolder != null) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable {
                                        onDismiss()
                                        onImportFolder()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_folder),
                                        contentDescription = null,
                                        tint = SonoraTextSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = strings.playlistFromFolderButton,
                                        fontSize = 12.sp,
                                        color = SonoraTextPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            SonoraDialogButtonRow(
                dismissLabel = strings.cancelAction,
                onDismiss = onDismiss,
                confirmLabel = strings.saveAction,
                confirmEnabled = valid,
                confirmFilled = true,
                onConfirm = { onCreate(name.trim(), useRemote) },
            )
        },
    )
}

@Composable
internal fun AddToPlaylistDialog(
    track: LocalTrack,
    playlists: List<PlaylistRecord>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (PlaylistRecord) -> Unit,
    onCreateNewClick: () -> Unit,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    onEditTags: (() -> Unit)? = null,
    onViewDetails: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val trackUri = track.contentUri.toString()
    val trackIdStr = track.id.toString()

    SonoraModalDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = strings.addToPlaylistTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${track.title} — ${track.artist}",
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val hasQueueActions = onPlayNext != null || onAddToQueue != null
                val hasNavActions = onGoToAlbum != null || onGoToArtist != null
                val hasMetaActions = onViewDetails != null || onEditTags != null
                if (onPlayNext != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_queue,
                        label = strings.playNextAction,
                        onClick = onPlayNext,
                    )
                }
                if (onAddToQueue != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_plus,
                        label = strings.addToQueueAction,
                        onClick = onAddToQueue,
                    )
                }
                if (hasNavActions) {
                    if (hasQueueActions) {
                        HorizontalDivider(
                            color = SonoraRowDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                    if (onGoToAlbum != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_albums,
                            label = strings.goToAlbumAction,
                            onClick = onGoToAlbum,
                        )
                    }
                    if (onGoToArtist != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_artists,
                            label = strings.goToArtistAction,
                            onClick = onGoToArtist,
                        )
                    }
                }
                if (hasMetaActions) {
                    if (hasQueueActions || hasNavActions) {
                        HorizontalDivider(
                            color = SonoraRowDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                    if (onViewDetails != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_info,
                            label = s5.trackDetails,
                            onClick = onViewDetails,
                        )
                    }
                    if (onEditTags != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_edit,
                            label = s4.tagsEditTitle,
                            onClick = onEditTags,
                        )
                    }
                }
                if (hasQueueActions || hasNavActions || hasMetaActions) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCreateNewClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_plus),
                            contentDescription = null,
                            tint = SonoraTextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = strings.createNewPlaylistAction,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                        )
                    }
                }

                if (playlists.isEmpty()) {
                    Text(
                        text = strings.noPlaylistsYet,
                        fontSize = 13.sp,
                        color = SonoraTextMuted,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else {
                    playlists.forEach { playlist ->
                        val alreadyAdded = playlist.trackIds.any { it == trackUri || it == trackIdStr }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SonoraBg,
                            border = BorderStroke(1.dp, SonoraBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectPlaylist(playlist) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = playlist.name,
                                    fontSize = 14.sp,
                                    color = SonoraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (alreadyAdded) {
                                        strings.addedLabel
                                    } else {
                                        strings.formatTracksCount(playlist.trackIds.size)
                                    },
                                    fontSize = 12.sp,
                                    color = if (alreadyAdded) SonoraTextPrimary else SonoraTextMuted,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                    Text(strings.closeAction, color = SonoraTextSecondary)
                }
            }
        },
    )
}
