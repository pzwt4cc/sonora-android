package io.github.pzwt4cc.sonora_android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.AppLogger
import io.github.pzwt4cc.sonora_android.data.RadioStationItem
import io.github.pzwt4cc.sonora_android.data.remoteAlbumPinKey
import io.github.pzwt4cc.sonora_android.data.remotePlaylistPinKey
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemoteArtist
import uniffi.sonora_ffi.RemoteGenre
import uniffi.sonora_ffi.RemoteGenreDetail
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.SubsonicMusicFolder
import uniffi.sonora_ffi.fetchProviderGenreDetail
import uniffi.sonora_ffi.fetchSubsonicMusicFolders
import uniffi.sonora_ffi.getSubsonicMusicFolders
import uniffi.sonora_ffi.setSubsonicMusicFolders

@Composable
internal fun RadioStationsOverlay(
    stations: List<RadioStationItem>,
    currentMediaId: String?,
    isPlaying: Boolean,
    subsonicSignedIn: Boolean,
    onPlayStation: (RadioStationItem) -> Unit,
    onSaveStation: (existing: RadioStationItem?, name: String, streamUrl: String, homepageUrl: String?, saveToServer: Boolean) -> Unit,
    onDeleteStation: (RadioStationItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    var editingStation by remember { mutableStateOf<RadioStationItem?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    BackHandler(onBack = onDismiss)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        DetailTopBar(
            title = s5.internetRadioTitle,
            onBack = onDismiss,
            trailingAction = {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            editingStation = null
                            showEditor = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_plus),
                            contentDescription = s5.addRadioStation,
                            tint = SonoraOnPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = s5.addRadioStation,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraOnPrimary,
                        )
                    }
                }
            },
        )
        HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)

        if (stations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_music_note),
                        contentDescription = null,
                        tint = SonoraTextMuted,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = s5.radioEmptyHint,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = SonoraTextSecondary,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(stations, key = { "${it.isServerStation}:${it.id}" }) { station ->
                    val isCurrent = currentMediaId == "radio:${station.id}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) SonoraTableActive else Color.Transparent)
                            .clickable { onPlayStation(station) }
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCurrent) SonoraPrimary.copy(alpha = 0.16f) else SonoraSurface)
                                .border(1.dp, if (isCurrent) SonoraPrimary else SonoraBorder, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(if (isCurrent && isPlaying) R.drawable.ic_sonora_music_note else R.drawable.ic_sonora_play),
                                contentDescription = null,
                                tint = if (isCurrent) SonoraPrimary else SonoraTextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = station.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isCurrent) SonoraPrimary else SonoraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (station.isServerStation) {
                                    Surface(
                                        shape = RoundedCornerShape(5.dp),
                                        color = SonoraSurface,
                                        border = BorderStroke(1.dp, SonoraBorder),
                                    ) {
                                        Text(
                                            text = s5.radioServerBadge,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = SonoraTextSecondary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = station.streamUrl,
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                editingStation = station
                                showEditor = true
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_edit),
                                contentDescription = s5.editRadioStation,
                                tint = SonoraTextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = { onDeleteStation(station) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_trash),
                                contentDescription = s5.deleteAction,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    if (showEditor) {
        RadioStationEditorDialog(
            initial = editingStation,
            canSaveToServer = subsonicSignedIn && editingStation == null,
            onSave = { name, streamUrl, homepageUrl, saveToServer ->
                onSaveStation(editingStation, name, streamUrl, homepageUrl, saveToServer)
                showEditor = false
                editingStation = null
            },
            onDismiss = {
                showEditor = false
                editingStation = null
            },
        )
    }
}

@Composable
private fun RadioStationEditorDialog(
    initial: RadioStationItem?,
    canSaveToServer: Boolean,
    onSave: (name: String, streamUrl: String, homepageUrl: String?, saveToServer: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var streamUrl by remember(initial) { mutableStateOf(initial?.streamUrl.orEmpty()) }
    var homepageUrl by remember(initial) { mutableStateOf(initial?.homepageUrl.orEmpty()) }
    var saveToServer by remember(initial) { mutableStateOf(initial?.isServerStation ?: false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SonoraPrimary,
        unfocusedBorderColor = SonoraBorder,
        focusedTextColor = SonoraTextPrimary,
        unfocusedTextColor = SonoraTextPrimary,
        focusedLabelColor = SonoraPrimary,
        unfocusedLabelColor = SonoraTextSecondary,
        cursorColor = SonoraPrimary,
    )

    val validUrl = streamUrl.trim().let {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    }

    AlertDialog(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        title = {
            Text(
                text = if (initial == null) s5.addRadioStation else s5.editRadioStation,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s5.radioNameLabel, fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text(s5.radioStreamUrlLabel, fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = homepageUrl,
                    onValueChange = { homepageUrl = it },
                    label = { Text(s5.radioHomepageLabel, fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canSaveToServer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = s5.radioSaveToServer,
                            fontSize = 13.sp,
                            color = SonoraTextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = saveToServer,
                            onCheckedChange = { saveToServer = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SonoraOnPrimary,
                                checkedTrackColor = SonoraPrimary,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            SonoraDialogButtonRow(
                dismissLabel = strings.cancelAction,
                onDismiss = onDismiss,
                confirmLabel = s4.saveAction,
                confirmEnabled = name.isNotBlank() && validUrl,
                onConfirm = {
                    onSave(
                        name.trim(),
                        streamUrl.trim(),
                        homepageUrl.trim().ifEmpty { null },
                        saveToServer,
                    )
                },
            )
        },
    )
}

@Composable
internal fun SubsonicMusicFoldersDialog(
    dataDir: String,
    onSaved: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var folders by remember { mutableStateOf<List<SubsonicMusicFolder>>(emptyList()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(dataDir) {
        loading = true
        error = null
        val saved = withContext(Dispatchers.IO) {
            runCatching { getSubsonicMusicFolders(dataDir).toSet() }.getOrDefault(emptySet())
        }
        selectedIds = saved
        val res = withContext(Dispatchers.IO) {
            runCatching { fetchSubsonicMusicFolders(dataDir) }
        }
        res.onSuccess { list ->
            folders = list
        }.onFailure { err ->
            error = formatSonoraError(err, strings)
        }
        loading = false
    }

    val supportsMulti = folders.any { it.supportsMulti }

    AlertDialog(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        title = {
            Text(
                text = s5.subsonicFoldersTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            when {
                loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = SonoraPrimary,
                        )
                    }
                }
                error != null -> {
                    Text(
                        text = error.orEmpty(),
                        fontSize = 13.sp,
                        color = SonoraTextSecondary,
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val allActive = selectedIds.isEmpty()
                        FolderSelectRow(
                            label = s5.subsonicFoldersAll,
                            selected = allActive,
                            onClick = { selectedIds = emptySet() },
                        )
                        folders.forEach { folder ->
                            val isSelected = folder.id in selectedIds
                            FolderSelectRow(
                                label = folder.name,
                                selected = isSelected,
                                onClick = {
                                    selectedIds = if (supportsMulti) {
                                        if (isSelected) selectedIds - folder.id else selectedIds + folder.id
                                    } else {
                                        if (isSelected) emptySet() else setOf(folder.id)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            SonoraDialogButtonRow(
                dismissLabel = strings.cancelAction,
                onDismiss = onDismiss,
                confirmLabel = s4.saveAction,
                confirmEnabled = !loading && !saving && error == null,
                onConfirm = {
                    saving = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            setSubsonicMusicFolders(dataDir, selectedIds.toList())
                        }
                        saving = false
                        onSaved()
                        onDismiss()
                    }
                },
            )
        },
    )
}

@Composable
private fun FolderSelectRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) SonoraPrimary.copy(alpha = 0.14f) else SonoraSurface,
        border = BorderStroke(1.dp, if (selected) SonoraPrimary else SonoraBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) SonoraPrimary else SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_check),
                    contentDescription = null,
                    tint = SonoraPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun RemoteGenreDetailView(
    dataDir: String,
    genre: RemoteGenre,
    currentTrackKey: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    compactRows: Boolean,
    showCovers: Boolean,
    favoriteTrackIds: Set<String>,
    pinnedPlaylistIds: Set<String>,
    pinnedAlbumIds: Set<String>,
    onBack: () -> Unit,
    onPlayTrack: (RemoteTrack, List<RemoteTrack>) -> Unit,
    onOpenAlbum: (RemoteAlbum) -> Unit,
    onOpenPlaylist: (RemotePlaylist) -> Unit,
    onOpenArtist: (RemoteArtist) -> Unit,
    onOpenGenre: (RemoteGenre) -> Unit,
    onToggleFavorite: ((RemoteTrack) -> Unit)?,
    onTogglePinPlaylist: (RemotePlaylist) -> Unit,
    onTogglePinAlbum: (RemoteAlbum) -> Unit,
    onTrackMenu: (RemoteTrack) -> Unit,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
) {
    val strings = LocalAppStrings.current
    var loading by remember(genre.provider, genre.id) { mutableStateOf(true) }
    var detail by remember(genre.provider, genre.id) { mutableStateOf<RemoteGenreDetail?>(null) }
    var error by remember(genre.provider, genre.id) { mutableStateOf<String?>(null) }
    var retryNonce by remember(genre.provider, genre.id) { mutableIntStateOf(0) }

    LaunchedEffect(dataDir, genre.provider, genre.id, retryNonce) {
        loading = true
        error = null
        val res = withContext(Dispatchers.IO) {
            runCatching { fetchProviderGenreDetail(dataDir, genre.provider, genre.id) }
        }
        res.onSuccess {
            detail = it
        }.onFailure { err ->
            error = formatSonoraError(err, strings)
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPadding),
    ) {
        DetailTopBar(
            title = detail?.name?.takeIf { it.isNotBlank() } ?: genre.name,
            onBack = onBack,
        )
        HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)

        when {
            loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = SonoraPrimary,
                    )
                }
            }
            error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = error.orEmpty(),
                            fontSize = 13.sp,
                            color = SonoraTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        OutlinedButton(
                            shape = SonoraButtonShape,
                            border = BorderStroke(1.dp, SonoraBorder),
                            onClick = { retryNonce++ },
                        ) {
                            Text(strings.retryAction, color = SonoraTextPrimary)
                        }
                    }
                }
            }
            else -> {
                val sections = detail?.sections.orEmpty()
                val supportsFav = genre.provider in FAVORITE_PROVIDERS
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    sections.forEachIndexed { secIdx, section ->
                        if (section.title.isNotBlank()) {
                            item(key = "sec_hdr_${secIdx}_${section.title}") {
                                Text(
                                    text = section.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                                )
                            }
                        }

                        if (section.genres.isNotEmpty()) {
                            item(key = "sec_genres_$secIdx") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(section.genres, key = { "${it.provider}:${it.id}" }) { subGenre ->
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = SonoraSurface,
                                            border = BorderStroke(1.dp, SonoraBorder),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(9.dp))
                                                .clickable { onOpenGenre(subGenre) },
                                        ) {
                                            Text(
                                                text = subGenre.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = SonoraTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (section.tracks.isNotEmpty()) {
                            itemsIndexed(
                                section.tracks,
                                key = { idx, t -> "sec_tr_${secIdx}_${idx}_${t.id}" },
                            ) { idx, track ->
                                val key = "${track.provider}:${track.id}"
                                val isCurrent = currentTrackKey == track.id || currentTrackKey == key
                                RemoteTrackRow(
                                    index = idx + 1,
                                    track = track,
                                    showIndex = false,
                                    compact = compactRows,
                                    showCover = showCovers,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && isPlaying,
                                    isResolving = resolvingTrackId == track.id,
                                    isFavorite = favoriteTrackKey(track.provider, track.id) in favoriteTrackIds,
                                    onClick = { onPlayTrack(track, section.tracks) },
                                    onToggleFavorite = if (supportsFav && onToggleFavorite != null) {
                                        { onToggleFavorite(track) }
                                    } else {
                                        null
                                    },
                                    onMenuClick = { onTrackMenu(track) },
                                )
                            }
                        }

                        if (section.albums.isNotEmpty()) {
                            item(key = "sec_albums_$secIdx") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(section.albums, key = { "${it.provider}:${it.id}" }) { album ->
                                        RemoteAlbumGridCard(
                                            album = album,
                                            onClick = { onOpenAlbum(album) },
                                            isPinned = remoteAlbumPinKey(album) in pinnedAlbumIds,
                                            onTogglePin = { onTogglePinAlbum(album) },
                                            modifier = Modifier.width(138.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (section.playlists.isNotEmpty()) {
                            items(
                                section.playlists,
                                key = { pl -> "sec_pl_${secIdx}_${pl.id}" },
                            ) { playlist ->
                                RemotePlaylistRow(
                                    playlist = playlist,
                                    isPinned = remotePlaylistPinKey(playlist) in pinnedPlaylistIds,
                                    onClick = { onOpenPlaylist(playlist) },
                                    onTogglePin = { onTogglePinPlaylist(playlist) },
                                )
                            }
                        }

                        if (section.artists.isNotEmpty()) {
                            items(
                                section.artists,
                                key = { ar -> "sec_ar_${secIdx}_${ar.id}" },
                            ) { artist ->
                                RemoteArtistRow(
                                    artist = artist,
                                    onClick = { onOpenArtist(artist) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppLogsDialog(
    appVersion: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val scope = rememberCoroutineScope()
    var reportText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        reportText = withContext(Dispatchers.IO) {
            AppLogger.collectBugReport(context, appVersion)
        }
    }

    AlertDialog(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        title = {
            Text(
                text = s5.logsTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            val text = reportText
            if (text == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = SonoraPrimary,
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraBg,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 380.dp),
                ) {
                    Text(
                        text = text,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        color = SonoraTextSecondary,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        shape = SonoraButtonShape,
                        enabled = reportText != null,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val content = reportText ?: return@TextButton
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Sonora Logs", content))
                            Toast.makeText(context, s5.logsCopied, Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Text(
                            text = s5.copyLogsAction,
                            color = if (reportText != null) SonoraPrimary else SonoraTextMuted,
                            maxLines = 1,
                        )
                    }
                    TextButton(
                        shape = SonoraButtonShape,
                        enabled = reportText != null,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                AppLogger.shareBugReport(context, appVersion)
                            }
                        },
                    ) {
                        Text(
                            text = s5.exportLogsAction,
                            color = if (reportText != null) SonoraPrimary else SonoraTextMuted,
                            maxLines = 1,
                        )
                    }
                }
                TextButton(
                    shape = SonoraButtonShape,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDismiss,
                ) {
                    Text(s5.closeAction, color = SonoraTextSecondary, maxLines = 1)
                }
            }
        },
    )
}
