package io.github.pzwt4cc.sonora_android.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.data.PlayHistoryEntry
import io.github.pzwt4cc.sonora_android.data.SmartPlaylist
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistRule
import io.github.pzwt4cc.sonora_android.data.SmartRuleField
import io.github.pzwt4cc.sonora_android.data.SmartRuleOp
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.Stage4Strings
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.AudioTags
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.readAudioTagsFd

internal enum class TrackSortOption(val id: String) {
    TitleAsc("title_asc"),
    TitleDesc("title_desc"),
    ArtistAsc("artist_asc"),
    AlbumAsc("album_asc"),
    DurationDesc("duration_desc"),
    DurationAsc("duration_asc"),
    DateAddedDesc("date_desc"),
    YearDesc("year_desc");

    fun label(s4: Stage4Strings): String = when (this) {
        TitleAsc -> "${s4.columnTitle} ↑"
        TitleDesc -> "${s4.columnTitle} ↓"
        ArtistAsc -> "${s4.columnArtist} ↑"
        AlbumAsc -> "${s4.columnAlbum} ↑"
        DurationDesc -> "${s4.columnLength} ↓"
        DurationAsc -> "${s4.columnLength} ↑"
        DateAddedDesc -> "${s4.columnDateAdded} ↓"
        YearDesc -> "${s4.columnYear} ↓"
    }

    companion object {
        fun fromId(id: String?): TrackSortOption =
            entries.firstOrNull { it.id == id } ?: TitleAsc
    }
}

internal enum class AlbumSortOption(val id: String) {
    TitleAsc("title_asc"),
    TitleDesc("title_desc"),
    ArtistAsc("artist_asc"),
    TrackCountDesc("tracks_desc");

    fun label(s4: Stage4Strings): String = when (this) {
        TitleAsc -> "${s4.columnTitle} ↑"
        TitleDesc -> "${s4.columnTitle} ↓"
        ArtistAsc -> "${s4.columnArtist} ↑"
        TrackCountDesc -> "${s4.columnTracks} ↓"
    }

    companion object {
        fun fromId(id: String?): AlbumSortOption =
            entries.firstOrNull { it.id == id } ?: TitleAsc
    }
}

internal enum class ArtistSortOption(val id: String) {
    NameAsc("name_asc"),
    NameDesc("name_desc"),
    TrackCountDesc("tracks_desc");

    fun label(s4: Stage4Strings): String = when (this) {
        NameAsc -> "${s4.columnName} ↑"
        NameDesc -> "${s4.columnName} ↓"
        TrackCountDesc -> "${s4.columnTracks} ↓"
    }

    companion object {
        fun fromId(id: String?): ArtistSortOption =
            entries.firstOrNull { it.id == id } ?: NameAsc
    }
}

internal enum class PlaylistSortOption(val id: String) {
    NameAsc("name_asc"),
    NameDesc("name_desc"),
    TrackCountDesc("tracks_desc");

    fun label(s4: Stage4Strings): String = when (this) {
        NameAsc -> "${s4.columnName} ↑"
        NameDesc -> "${s4.columnName} ↓"
        TrackCountDesc -> "${s4.columnTracks} ↓"
    }

    companion object {
        fun fromId(id: String?): PlaylistSortOption =
            entries.firstOrNull { it.id == id } ?: NameAsc
    }
}

internal enum class RemoteSortOption(val id: String) {
    Default("default"),
    TitleAsc("title_asc"),
    TitleDesc("title_desc"),
    ArtistAsc("artist_asc"),
    AlbumAsc("album_asc"),
    DurationDesc("duration_desc");

    fun label(s4: Stage4Strings): String = when (this) {
        Default -> s4.toolSort
        TitleAsc -> "${s4.columnTitle} ↑"
        TitleDesc -> "${s4.columnTitle} ↓"
        ArtistAsc -> "${s4.columnArtist} ↑"
        AlbumAsc -> "${s4.columnAlbum} ↑"
        DurationDesc -> "${s4.columnLength} ↓"
    }

    companion object {
        fun fromId(id: String?): RemoteSortOption =
            entries.firstOrNull { it.id == id } ?: Default
    }
}

internal fun sortLocalTracks(tracks: List<LocalTrack>, option: TrackSortOption): List<LocalTrack> = when (option) {
    TrackSortOption.TitleAsc -> tracks.sortedBy { it.title.lowercase() }
    TrackSortOption.TitleDesc -> tracks.sortedByDescending { it.title.lowercase() }
    TrackSortOption.ArtistAsc -> tracks.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    TrackSortOption.AlbumAsc -> tracks.sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber }, { it.title.lowercase() }))
    TrackSortOption.DurationDesc -> tracks.sortedByDescending { it.durationMs }
    TrackSortOption.DurationAsc -> tracks.sortedBy { it.durationMs }
    TrackSortOption.DateAddedDesc -> tracks.sortedByDescending { it.dateAddedSec }
    TrackSortOption.YearDesc -> tracks.sortedWith(compareByDescending<LocalTrack> { it.year }.thenBy { it.title.lowercase() })
}

internal fun sortLocalAlbums(albums: List<LibraryAlbum>, option: AlbumSortOption): List<LibraryAlbum> = when (option) {
    AlbumSortOption.TitleAsc -> albums.sortedBy { it.title.lowercase() }
    AlbumSortOption.TitleDesc -> albums.sortedByDescending { it.title.lowercase() }
    AlbumSortOption.ArtistAsc -> albums.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    AlbumSortOption.TrackCountDesc -> albums.sortedByDescending { it.tracks.size }
}

internal fun sortLocalArtists(artists: List<LibraryArtist>, option: ArtistSortOption): List<LibraryArtist> = when (option) {
    ArtistSortOption.NameAsc -> artists.sortedBy { it.name.lowercase() }
    ArtistSortOption.NameDesc -> artists.sortedByDescending { it.name.lowercase() }
    ArtistSortOption.TrackCountDesc -> artists.sortedByDescending { it.tracks.size }
}

internal fun sortLocalPlaylists(playlists: List<PlaylistRecord>, option: PlaylistSortOption): List<PlaylistRecord> = when (option) {
    PlaylistSortOption.NameAsc -> playlists.sortedBy { it.name.lowercase() }
    PlaylistSortOption.NameDesc -> playlists.sortedByDescending { it.name.lowercase() }
    PlaylistSortOption.TrackCountDesc -> playlists.sortedByDescending { it.trackIds.size }
}

internal fun sortRemoteTracks(tracks: List<RemoteTrack>, option: RemoteSortOption): List<RemoteTrack> = when (option) {
    RemoteSortOption.Default -> tracks
    RemoteSortOption.TitleAsc -> tracks.sortedBy { it.title.lowercase() }
    RemoteSortOption.TitleDesc -> tracks.sortedByDescending { it.title.lowercase() }
    RemoteSortOption.ArtistAsc -> tracks.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    RemoteSortOption.AlbumAsc -> tracks.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
    RemoteSortOption.DurationDesc -> tracks.sortedByDescending { it.durationMs }
}

@Composable
internal fun LibrarySortRow(
    countText: String,
    sortLabel: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelectSort: (String) -> Unit,
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null,
    horizontalPadding: Dp = 14.dp,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = countText,
            fontSize = 12.sp,
            color = SonoraTextMuted,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (extraActionLabel != null && onExtraAction != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onExtraAction),
                ) {
                    Text(
                        text = extraActionLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Box {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .widthIn(min = 122.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { expanded = true },
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(min = 122.dp)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = sortLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_chevron_down_sm),
                            contentDescription = null,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    containerColor = SonoraPopover,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SonoraPopupBorderColor),
                ) {
                    options.forEach { (id, label) ->
                        val active = id == selectedId
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) SonoraTextPrimary else SonoraTextSecondary,
                                )
                            },
                            onClick = {
                                expanded = false
                                onSelectSort(id)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayHistoryScreen(
    entries: List<PlayHistoryEntry>,
    trackByUri: Map<String, LocalTrack>,
    trackById: Map<String, LocalTrack>,
    nowPlayingId: String?,
    isPlaying: Boolean,
    onPlayLocal: (List<LocalTrack>, Int) -> Unit,
    onPlayRemote: (List<RemoteTrack>, Int) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    val filtered = remember(entries, query, trackByUri, trackById) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            entries
        } else {
            entries.filter { e ->
                val local = trackByUri[e.uri] ?: trackById[e.id]
                val title = (local?.title ?: e.title).lowercase()
                val artist = (local?.artist ?: e.artist).lowercase()
                val album = (local?.album ?: e.album).lowercase()
                needle in title || needle in artist || needle in album
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg)
            .clickable(enabled = false, onClick = {}),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            DetailTopBar(
                title = s4.historyTitle,
                onBack = onBack,
                trailingAction = {
                    if (entries.isNotEmpty()) {
                        IconButton(
                            onClick = { confirmClear = true },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_trash),
                                contentDescription = s4.historyClear,
                                tint = SonoraTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
            )
            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .height(38.dp),
                shape = RoundedCornerShape(6.dp),
                color = SonoraPopover,
                border = BorderStroke(1.dp, SonoraBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_search),
                        contentDescription = null,
                        tint = SonoraTextMuted,
                        modifier = Modifier.size(15.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = s4.filterHistoryHint,
                                fontSize = 13.sp,
                                color = SonoraTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = SonoraTextPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(SonoraTextPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = s4.historyEmpty,
                        fontSize = 14.sp,
                        color = SonoraTextSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(filtered, key = { idx, e -> "${e.provider}:${e.id}:${e.uri}:$idx" }) { index, entry ->
                        val local = trackByUri[entry.uri] ?: trackById[entry.id]
                        if (local != null) {
                            val isCurrent = nowPlayingId == local.id.toString()
                            TrackRow(
                                index = index + 1,
                                track = local,
                                showIndex = true,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                onClick = {
                                    val localList = filtered.mapNotNull { trackByUri[it.uri] ?: trackById[it.id] }
                                    val localIdx = localList.indexOfFirst { it.id == local.id }.coerceAtLeast(0)
                                    onPlayLocal(localList, localIdx)
                                },
                            )
                        } else {
                            val remote = RemoteTrack(
                                id = entry.id,
                                title = entry.title.ifBlank { entry.id },
                                artist = entry.artist,
                                album = entry.album,
                                durationMs = entry.durationMs.coerceAtLeast(0L).toULong(),
                                artworkUrl = entry.artworkUri.takeIf { it.isNotBlank() },
                                provider = entry.provider,
                            )
                            val isCurrent = nowPlayingId == remote.id
                            RemoteTrackRow(
                                index = index + 1,
                                track = remote,
                                showIndex = true,
                                compact = false,
                                showCover = true,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                isResolving = false,
                                onClick = {
                                    val remotes = filtered.mapNotNull { e ->
                                        if (trackByUri[e.uri] != null || trackById[e.id] != null || e.provider == "local") {
                                            null
                                        } else {
                                            RemoteTrack(
                                                id = e.id,
                                                title = e.title.ifBlank { e.id },
                                                artist = e.artist,
                                                album = e.album,
                                                durationMs = e.durationMs.coerceAtLeast(0L).toULong(),
                                                artworkUrl = e.artworkUri.takeIf { it.isNotBlank() },
                                                provider = e.provider,
                                            )
                                        }
                                    }
                                    val rIdx = remotes.indexOfFirst { it.id == remote.id && it.provider == remote.provider }.coerceAtLeast(0)
                                    onPlayRemote(remotes, rIdx)
                                },
                            )
                        }
                        if (index < filtered.lastIndex) {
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

    if (confirmClear) {
        AlertDialog(
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
            onDismissRequest = { confirmClear = false },
            containerColor = SonoraPopover,
            title = {
                Text(
                    text = s4.historyClearTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                )
            },
            text = {
                Text(
                    text = s4.historyClearConfirm,
                    fontSize = 13.sp,
                    color = SonoraTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    shape = SonoraButtonShape,
                    onClick = {
                        confirmClear = false
                        onClearHistory()
                    },
                ) {
                    Text(s4.clearAction, color = SonoraDanger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(shape = SonoraButtonShape, onClick = { confirmClear = false }) {
                    Text(strings.cancelAction, color = SonoraTextSecondary)
                }
            },
        )
    }
}

@Composable
internal fun AudioTagEditorDialog(
    track: LocalTrack,
    onDismiss: () -> Unit,
    onSave: (LocalTrack, AudioTags) -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }

    var loaded by remember(track.id) { mutableStateOf<AudioTags?>(null) }
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artists by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var albumArtists by remember(track.id) { mutableStateOf("") }
    var trackNumber by remember(track.id) { mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "") }
    var discNumber by remember(track.id) { mutableStateOf("") }
    var year by remember(track.id) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }
    var genre by remember(track.id) { mutableStateOf("") }
    var comment by remember(track.id) { mutableStateOf("") }
    var isLoading by remember(track.id) { mutableStateOf(true) }

    LaunchedEffect(track.id) {
        val tags = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openFileDescriptor(track.contentUri, "r")?.use { pfd ->
                    readAudioTagsFd(pfd.detachFd())
                }
            }.getOrNull()
        }
        if (tags != null) {
            loaded = tags
            title = tags.title.ifBlank { track.title }
            artists = tags.artists.joinToString(", ").ifBlank { track.artist }
            album = tags.album.ifBlank { track.album }
            albumArtists = tags.albumArtists.joinToString(", ")
            trackNumber = tags.trackNumber
            discNumber = tags.discNumber
            year = tags.year
            genre = tags.genre
            comment = tags.comment
        }
        isLoading = false
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = SonoraSurface,
        unfocusedContainerColor = SonoraSurface,
        focusedBorderColor = SonoraTextPrimary,
        unfocusedBorderColor = SonoraBorder,
        focusedTextColor = SonoraTextPrimary,
        unfocusedTextColor = SonoraTextPrimary,
        cursorColor = SonoraTextPrimary,
        focusedLabelColor = SonoraTextSecondary,
        unfocusedLabelColor = SonoraTextMuted,
    )

    AlertDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = s4.tagsEditTitle,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = SonoraTextPrimary,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(s4.tagsTitle) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = artists,
                        onValueChange = { artists = it },
                        label = { Text(s4.tagsArtist) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        label = { Text(s4.tagsAlbum) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = albumArtists,
                        onValueChange = { albumArtists = it },
                        label = { Text(s4.tagsAlbumArtist) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = trackNumber,
                            onValueChange = { trackNumber = it },
                            label = { Text(s4.tagsTrackNumber) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = discNumber,
                            onValueChange = { discNumber = it },
                            label = { Text(s4.tagsDiscNumber) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = year,
                            onValueChange = { year = it },
                            label = { Text(s4.tagsYear) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = genre,
                            onValueChange = { genre = it },
                            label = { Text(s4.tagsGenre) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text(s4.tagsComment) },
                        singleLine = false,
                        maxLines = 3,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                shape = SonoraButtonShape,
                enabled = !isLoading,
                onClick = {
                    val base = loaded ?: AudioTags(
                        title = "",
                        artists = emptyList(),
                        album = "",
                        albumArtists = emptyList(),
                        trackNumber = "",
                        trackTotal = "",
                        discNumber = "",
                        discTotal = "",
                        year = "",
                        genre = "",
                        composer = "",
                        publisher = "",
                        isrc = "",
                        comment = "",
                        lyrics = "",
                    )
                    val updated = base.copy(
                        title = title.trim(),
                        artists = artists.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        album = album.trim(),
                        albumArtists = albumArtists.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        trackNumber = trackNumber.trim(),
                        discNumber = discNumber.trim(),
                        year = year.trim(),
                        genre = genre.trim(),
                        comment = comment.trim(),
                    )
                    onSave(track, updated)
                },
            ) {
                Text(s4.saveAction, color = SonoraTextPrimary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                Text(strings.cancelAction, color = SonoraTextSecondary)
            }
        },
    )
}

@Composable
internal fun SmartPlaylistEditorDialog(
    initial: SmartPlaylist?,
    onDismiss: () -> Unit,
    onSave: (SmartPlaylist) -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var matchAll by remember(initial?.id) { mutableStateOf(initial?.matchAll ?: true) }
    var limitText by remember(initial?.id) {
        mutableStateOf(if ((initial?.limit ?: 0) > 0) initial?.limit.toString() else "")
    }
    var rules by remember(initial?.id) {
        mutableStateOf(
            initial?.rules?.takeIf { it.isNotEmpty() }
                ?: listOf(SmartPlaylistRule(SmartRuleField.Artist, SmartRuleOp.Contains, "")),
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = SonoraSurface,
        unfocusedContainerColor = SonoraSurface,
        focusedBorderColor = SonoraTextPrimary,
        unfocusedBorderColor = SonoraBorder,
        focusedTextColor = SonoraTextPrimary,
        unfocusedTextColor = SonoraTextPrimary,
        cursorColor = SonoraTextPrimary,
        focusedLabelColor = SonoraTextSecondary,
        unfocusedLabelColor = SonoraTextMuted,
    )

    val valid = name.trim().isNotEmpty()

    AlertDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = if (initial == null) s4.smartCreateTitle else s4.smartEditTitle,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.playlistNameHint) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(true to s4.smartMatchAll, false to s4.smartMatchAny).forEach { (isAll, label) ->
                        val active = matchAll == isAll
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) SonoraPrimary else SonoraSurface,
                            border = BorderStroke(1.dp, if (active) SonoraPrimary else SonoraBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { matchAll = isAll },
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (active) SonoraOnPrimary else SonoraTextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                rules.forEachIndexed { idx, rule ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SonoraBg,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = SonoraSurface,
                                    border = BorderStroke(1.dp, SonoraBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(5.dp))
                                        .clickable {
                                            val fields = SmartRuleField.entries
                                            val nextField = fields[(rule.field.ordinal + 1) % fields.size]
                                            rules = rules.toMutableList().also {
                                                it[idx] = rule.copy(field = nextField)
                                            }
                                        },
                                ) {
                                    Text(
                                        text = rule.field.label(s4),
                                        fontSize = 12.sp,
                                        color = SonoraTextPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = SonoraSurface,
                                    border = BorderStroke(1.dp, SonoraBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .clickable {
                                            val ops = SmartRuleOp.entries
                                            val nextOp = ops[(rule.op.ordinal + 1) % ops.size]
                                            rules = rules.toMutableList().also {
                                                it[idx] = rule.copy(op = nextOp)
                                            }
                                        },
                                ) {
                                    Text(
                                        text = rule.op.symbol,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SonoraTextPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                                if (rules.size > 1) {
                                    IconButton(
                                        onClick = {
                                            rules = rules.toMutableList().also { it.removeAt(idx) }
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_sonora_close),
                                            contentDescription = s4.smartRemoveCondition,
                                            tint = SonoraTextMuted,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = rule.value,
                                onValueChange = { v ->
                                    rules = rules.toMutableList().also {
                                        it[idx] = rule.copy(value = v)
                                    }
                                },
                                placeholder = { Text(s4.smartValuePlaceholder, color = SonoraTextMuted) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (rule.field.isNumeric) KeyboardType.Number else KeyboardType.Text,
                                ),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .clickable {
                            rules = rules + SmartPlaylistRule(SmartRuleField.Title, SmartRuleOp.Contains, "")
                        },
                ) {
                    Text(
                        text = "+ ${s4.smartAddCondition}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }

                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter(Char::isDigit) },
                    label = { Text(s4.smartLimitLabel) },
                    placeholder = { Text(s4.smartLimitPlaceholder, color = SonoraTextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                shape = SonoraButtonShape,
                enabled = valid,
                onClick = {
                    val saved = SmartPlaylist(
                        id = initial?.id.orEmpty(),
                        name = name.trim(),
                        matchAll = matchAll,
                        rules = rules,
                        limit = limitText.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                    )
                    onSave(saved)
                },
            ) {
                Text(
                    text = s4.saveAction,
                    color = if (valid) SonoraTextPrimary else SonoraTextMuted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                Text(strings.cancelAction, color = SonoraTextSecondary)
            }
        },
    )
}

@Composable
internal fun SmartPlaylistDetailView(
    playlist: SmartPlaylist,
    tracks: List<LocalTrack>,
    nowPlayingId: String?,
    isPlaying: Boolean,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onEditRules: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMenuClick: (LocalTrack) -> Unit,
    selectedTrackIds: Set<Long> = emptySet(),
    onToggleSelectTrack: ((LocalTrack) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(
            title = strings.playlistDetailTitle,
            onBack = onBack,
            trailingAction = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onEditRules,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_edit),
                            contentDescription = s4.smartEditTitle,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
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
            item(key = "smart_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = playlist.name,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextPrimary,
                    )
                    Text(
                        text = "${s4.smartEditTitle} · ${strings.formatTracksCount(tracks.size)}",
                        fontSize = 13.sp,
                        color = SonoraTextSecondary,
                    )
                    if (tracks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        PlayAllButton(onClick = onPlayAll, onShuffleClick = onShuffleAll)
                    }
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
            }

            if (tracks.isEmpty()) {
                item(key = "smart_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.noMatchingTracks,
                            fontSize = 14.sp,
                            color = SonoraTextSecondary,
                        )
                    }
                }
            } else {
                itemsIndexed(tracks, key = { idx, tr -> "smart_${playlist.id}_${tr.id}_$idx" }) { index, track ->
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
