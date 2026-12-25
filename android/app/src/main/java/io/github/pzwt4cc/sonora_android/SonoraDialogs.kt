package io.github.pzwt4cc.sonora_android

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.data.PinnedPlaylistsStore
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import io.github.pzwt4cc.sonora_android.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.addTrackToPlaylist
import uniffi.sonora_ffi.addTracksToPlaylist
import uniffi.sonora_ffi.createPlaylist
import uniffi.sonora_ffi.deletePlaylist
import uniffi.sonora_ffi.fetchProviderShareUrl
import uniffi.sonora_ffi.resolveUniversalLink
import uniffi.sonora_ffi.saveYoutubeGuestSession
import uniffi.sonora_ffi.setPlaylistCover
import uniffi.sonora_ffi.updatePlaylistDetails
import java.io.File

@Composable
internal fun BoxScope.SonoraDialogs(state: SonoraAppState) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir
    val strings = state.strings

    if (state.showYoutubeGuestLibraryModal) {
        AlertDialog(
            onDismissRequest = { state.showYoutubeGuestLibraryModal = false },
            containerColor = SonoraPopover,
            titleContentColor = SonoraTextPrimary,
            textContentColor = SonoraTextSecondary,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
            title = {
                Text(
                    text = MusicProviderOption.YouTubeMusic.label(strings),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    text = state.s5.youtubeGuestLibraryNotice,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(shape = SonoraButtonShape, onClick = { state.showYoutubeGuestLibraryModal = false }) {
                    Text(state.s5.closeAction, color = SonoraPrimary)
                }
            },
        )
    }

    if (state.showSleepTimerDialog) {
        SleepTimerDialog(
            mode = state.sleepTimerMode,
            onDismiss = { state.showSleepTimerDialog = false },
            onSelectMinutes = { mins -> PlaybackService.startSleepCountdown(mins) },
            onSelectEndOfTrack = { PlaybackService.startSleepEndOfTrack() },
            onCancelTimer = { PlaybackService.cancelSleepTimer() },
        )
    }

    if (state.showYoutubeSignInChoice) {
        YoutubeSignInChoiceDialog(
            onSignIn = {
                state.showYoutubeSignInChoice = false
                state.authTargetProvider = MusicProviderOption.YouTubeMusic
            },
            onUseGuest = {
                state.showYoutubeSignInChoice = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) { saveYoutubeGuestSession(dataDir) }
                    if (result.ok) {
                        SonoraPrefs.setYoutubeGuestModalShown(context, false)
                        state.youtubeGuestLibraryNoticeShown = false
                        state.showYoutubeGuestLibraryModal = false
                        state.selectMusicProvider(MusicProviderOption.YouTubeMusic)
                        state.refreshSignedInProviders()
                        state.accountsRefreshNonce++
                        state.remoteRefreshNonce++
                    } else {
                        Toast.makeText(
                            context,
                            result.error ?: state.s5.youtubeGuestOption,
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
            onDismiss = { state.showYoutubeSignInChoice = false },
        )
    }

    if (state.showOutputPicker) {
        AudioOutputDialog(
            devices = state.audioConnectedDevices,
            currentDevice = state.audioCurrentDevice,
            preferredDeviceId = state.audioPreferredDeviceId,
            onSelectDevice = { id -> PlaybackService.setPreferredOutputDevice(id) },
            onDismiss = { state.showOutputPicker = false },
        )
    }

    val remoteMenuTrack = state.remoteTrackForMenu
    if (remoteMenuTrack != null) {
        val menuKey = OfflineDownloadsStore.trackKey(remoteMenuTrack.provider, remoteMenuTrack.id)
        val canEditRemotePlaylist = state.canUseNetwork &&
            remoteMenuTrack.provider in FAVORITE_PROVIDERS &&
            !(remoteMenuTrack.provider == "youtube" && state.providerSessions["youtube"]?.isGuest == true)
        val openPlaylist = (state.activeDetail as? LibraryDetail.RemotePlaylist)?.playlist
            ?.takeIf { it.provider == remoteMenuTrack.provider && it.id != "VLLM" && it.id != "LM" && it.id != "FEmusic_liked_videos" }
        RemoteTrackActionsDialog(
            track = remoteMenuTrack,
            isDownloaded = menuKey in state.downloadedEntries,
            isDownloading = menuKey in state.downloadingKeys,
            isFavorite = favoriteTrackKey(remoteMenuTrack.provider, remoteMenuTrack.id) in state.favoriteTrackKeys,
            onDismiss = { state.remoteTrackForMenu = null },
            onToggleFavorite = if (canEditRemotePlaylist) {
                {
                    val target = remoteMenuTrack
                    state.remoteTrackForMenu = null
                    state.toggleRemoteFavorite(target)
                }
            } else {
                null
            },
            onAddToPlaylist = if (canEditRemotePlaylist) {
                {
                    val target = remoteMenuTrack
                    state.remoteTrackForMenu = null
                    state.remotePlaylistAddTarget = RemotePlaylistAddTarget(
                        provider = target.provider,
                        subtitle = "${target.title} — ${target.artist}",
                        trackIds = listOf(target.id),
                    )
                }
            } else {
                null
            },
            onRemoveFromPlaylist = if (canEditRemotePlaylist && openPlaylist != null) {
                {
                    val target = remoteMenuTrack
                    state.remoteTrackForMenu = null
                    state.removeRemoteTrackFromPlaylist(openPlaylist, target)
                }
            } else {
                null
            },
            onPlayNext = {
                state.remoteTrackForMenu = null
                state.playNextRemote(remoteMenuTrack)
            },
            onAddToQueue = {
                state.remoteTrackForMenu = null
                state.addToQueueRemote(remoteMenuTrack)
            },
            onDownload = if (state.canUseNetwork) {
                {
                    state.remoteTrackForMenu = null
                    state.downloadRemoteTrack(remoteMenuTrack)
                }
            } else {
                null
            },
            onRemoveDownload = {
                state.remoteTrackForMenu = null
                scope.launch(Dispatchers.IO) {
                    OfflineDownloadsStore.removeDownload(context, remoteMenuTrack.provider, remoteMenuTrack.id)
                }
            },
            onStartRadio = if (remoteMenuTrack.provider in RADIO_PROVIDERS) {
                {
                    state.remoteTrackForMenu = null
                    state.startRadioFromRemote(remoteMenuTrack)
                }
            } else {
                null
            },
            onGoToArtist = if (remoteMenuTrack.artist.isNotBlank()) {
                {
                    state.remoteTrackForMenu = null
                    state.openRemoteArtist(remoteMenuTrack.artist, remoteMenuTrack.provider)
                }
            } else {
                null
            },
            onGoToAlbum = if (remoteMenuTrack.album.isNotBlank()) {
                {
                    state.remoteTrackForMenu = null
                    state.openRemoteAlbum(
                        remoteMenuTrack.album,
                        remoteMenuTrack.artist,
                        remoteMenuTrack.provider,
                    )
                }
            } else {
                null
            },
            onViewDetails = {
                state.remoteTrackForMenu = null
                state.detailStack = state.detailStack + LibraryDetail.RemoteSong(remoteMenuTrack)
            },
            onCopyLink = {
                val target = remoteMenuTrack
                state.remoteTrackForMenu = null
                state.copyLinkTarget = CopyLinkTarget(
                    provider = target.provider,
                    kind = "track",
                    id = target.id,
                    title = target.title,
                    artist = target.artist,
                )
            },
        )
    }

    val remoteAddTarget = state.remotePlaylistAddTarget
    if (remoteAddTarget != null) {
        AddRemoteTrackToPlaylistDialog(
            subtitle = remoteAddTarget.subtitle,
            playlists = state.remotePlaylists.filter { it.provider == remoteAddTarget.provider },
            onSelect = { playlist ->
                state.remotePlaylistAddTarget = null
                state.addRemoteTracksToPlaylist(playlist, remoteAddTarget.trackIds)
            },
            onCreateNew = {
                state.pendingRemoteTrackIdsForNewPlaylist = remoteAddTarget.provider to remoteAddTarget.trackIds
                state.remotePlaylistAddTarget = null
                state.showCreateRemotePlaylistDialog = true
            },
            onDismiss = { state.remotePlaylistAddTarget = null },
        )
    }

    if (state.showCreateRemotePlaylistDialog) {
        val pendingRemote = state.pendingRemoteTrackIdsForNewPlaylist
        val targetProvider = pendingRemote?.first ?: state.activeProvider.slug
        val allowToggle = pendingRemote == null &&
            state.canUseNetwork &&
            !state.isYoutubeGuest &&
            targetProvider in FAVORITE_PROVIDERS
        CreatePlaylistDialog(
            providerLabel = if (allowToggle) MusicProviderOption.fromSlug(targetProvider).label(strings) else null,
            defaultToRemote = true,
            onImportPlaylist = if (allowToggle) state.onLaunchImportPlaylist else null,
            onImportFolder = if (allowToggle) state.onLaunchPlaylistFromFolder else null,
            onDismiss = {
                state.showCreateRemotePlaylistDialog = false
                state.pendingRemoteTrackIdsForNewPlaylist = null
            },
            onCreate = { name, useRemote ->
                val ids = pendingRemote?.second.orEmpty()
                state.showCreateRemotePlaylistDialog = false
                state.pendingRemoteTrackIdsForNewPlaylist = null
                if (useRemote || pendingRemote != null) {
                    state.createRemotePlaylistAction(targetProvider, name, ids)
                } else {
                    scope.launch {
                        val created = withContext(Dispatchers.IO) { createPlaylist(dataDir, name) }
                        state.refreshPlaylists()
                        if (created != null) {
                            state.showInfoToast(strings.playlistCreatedToast)
                        }
                    }
                }
            },
        )
    }

    val editingRemotePl = state.editingRemotePlaylist
    if (editingRemotePl != null) {
        var newName by remember(editingRemotePl.id) { mutableStateOf(editingRemotePl.title) }
        val valid = newName.trim().isNotEmpty()
        AlertDialog(
            modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
            onDismissRequest = { state.editingRemotePlaylist = null },
            containerColor = SonoraPopover,
            titleContentColor = SonoraTextPrimary,
            textContentColor = SonoraTextSecondary,
            shape = RoundedCornerShape(12.dp),
            title = {
                Text(
                    text = strings.editPlaylistAction,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    placeholder = { Text(strings.playlistNameHint, color = SonoraTextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SonoraTextPrimary,
                        unfocusedTextColor = SonoraTextPrimary,
                        focusedBorderColor = SonoraPrimary,
                        unfocusedBorderColor = SonoraBorder,
                        cursorColor = SonoraPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        shape = SonoraButtonShape,
                        onClick = { state.editingRemotePlaylist = null },
                        modifier = Modifier.height(38.dp),
                    ) {
                        Text(strings.cancelAction, color = SonoraTextSecondary, fontSize = 13.sp)
                    }
                    TextButton(
                        shape = SonoraButtonShape,
                        enabled = valid,
                        modifier = Modifier.height(38.dp),
                        onClick = {
                            val target = editingRemotePl
                            val trimmed = newName.trim()
                            state.editingRemotePlaylist = null
                            state.renameRemotePlaylistAction(target, trimmed)
                        },
                    ) {
                        Text(
                            text = strings.saveAction,
                            fontSize = 13.sp,
                            color = if (valid) SonoraPrimary else SonoraTextMuted,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
        )
    }

    val copyTarget = state.copyLinkTarget
    if (copyTarget != null) {
        val supportsUniversal = copyTarget.kind in UNIVERSAL_LINK_KINDS
        val supportsProviderUrl = copyTarget.provider in SHARE_LINK_PROVIDERS
        var providerUrl by remember(copyTarget) { mutableStateOf<String?>(null) }
        var universalUrl by remember(copyTarget) { mutableStateOf<String?>(null) }
        var loadingLinks by remember(copyTarget) { mutableStateOf(true) }

        LaunchedEffect(copyTarget) {
            loadingLinks = true
            val pUrl = if (supportsProviderUrl) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        fetchProviderShareUrl(dataDir, copyTarget.provider, copyTarget.kind, copyTarget.id)
                    }.getOrNull()
                }
            } else {
                null
            }
            providerUrl = pUrl
            if (supportsUniversal) {
                val uUrl = withContext(Dispatchers.IO) {
                    runCatching {
                        resolveUniversalLink(copyTarget.kind, copyTarget.title, copyTarget.artist, pUrl)
                    }.getOrNull()
                }
                universalUrl = uUrl
            }
            loadingLinks = false
        }

        val providerLabel = MusicProviderOption.fromSlug(copyTarget.provider).label(strings)
        val uUrl = universalUrl
        val pUrl = providerUrl

        AlertDialog(
            modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
            onDismissRequest = { state.copyLinkTarget = null },
            containerColor = SonoraPopover,
            titleContentColor = SonoraTextPrimary,
            textContentColor = SonoraTextSecondary,
            shape = RoundedCornerShape(12.dp),
            title = {
                Text(
                    text = strings.copyLinkAction,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (supportsUniversal) {
                        if (!uUrl.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    DialogActionRow(
                                        iconRes = R.drawable.ic_sonora_globe,
                                        label = strings.universalLinkLabel,
                                        onClick = {
                                            state.copyLinkTarget = null
                                            state.copyTextToClipboard(uUrl)
                                        },
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        state.copyLinkTarget = null
                                        state.shareUrlViaSheet(uUrl)
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_share),
                                        contentDescription = "${strings.shareAction} — ${strings.universalLinkLabel}",
                                        tint = SonoraPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else if (loadingLinks) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 1.8.dp,
                                    color = SonoraPrimary,
                                )
                                Text(strings.resolvingSonoraLink, fontSize = 13.sp, color = SonoraTextSecondary)
                            }
                        } else {
                            Text(
                                text = strings.sonoraLinkUnavailable,
                                fontSize = 12.sp,
                                color = SonoraTextMuted,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (!pUrl.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                DialogActionRow(
                                    iconRes = R.drawable.ic_sonora_external_link,
                                    label = providerLabel,
                                    onClick = {
                                        state.copyLinkTarget = null
                                        state.copyTextToClipboard(pUrl)
                                    },
                                )
                            }
                            IconButton(
                                onClick = {
                                    state.copyLinkTarget = null
                                    state.shareUrlViaSheet(pUrl)
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_share),
                                    contentDescription = "${strings.shareAction} — $providerLabel",
                                    tint = SonoraTextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (!loadingLinks && uUrl.isNullOrBlank() && pUrl.isNullOrBlank()) {
                        Text(
                            text = strings.linkResolveFailed,
                            fontSize = 13.sp,
                            color = SonoraTextSecondary,
                        )
                    }
                    if (!uUrl.isNullOrBlank()) {
                        HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_share,
                            label = "${strings.shareAction} (${strings.universalLinkLabel})",
                            onClick = {
                                state.copyLinkTarget = null
                                state.shareUrlViaSheet(uUrl)
                            },
                        )
                    }
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(shape = SonoraButtonShape, onClick = { state.copyLinkTarget = null }) {
                        Text(strings.closeAction, color = SonoraTextSecondary)
                    }
                }
            },
        )
    }

    val addTrack = state.trackForPlaylistDialog
    if (addTrack != null) {
        AddToPlaylistDialog(
            track = addTrack,
            playlists = state.playlists,
            onDismiss = { state.trackForPlaylistDialog = null },
            onPlayNext = {
                state.trackForPlaylistDialog = null
                state.playNextLocal(addTrack)
            },
            onAddToQueue = {
                state.trackForPlaylistDialog = null
                state.addToQueueLocal(addTrack)
            },
            onGoToArtist = if (addTrack.artist.isNotBlank()) {
                {
                    state.trackForPlaylistDialog = null
                    state.openLocalArtist(addTrack.artist)
                }
            } else {
                null
            },
            onGoToAlbum = if (addTrack.album.isNotBlank()) {
                {
                    state.trackForPlaylistDialog = null
                    state.openLocalAlbum(
                        addTrack.album,
                        addTrack.artist,
                        addTrack.albumArtUri.toString(),
                    )
                }
            } else {
                null
            },
            onSelectPlaylist = { pl ->
                state.trackForPlaylistDialog = null
                scope.launch {
                    val added = withContext(Dispatchers.IO) {
                        addTrackToPlaylist(dataDir, pl.id, addTrack.contentUri.toString())
                    }
                    state.refreshPlaylists()
                    Toast.makeText(
                        context,
                        if (added) strings.addedToToast(pl.name) else strings.alreadyInToast(pl.name),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onEditTags = {
                state.trackForPlaylistDialog = null
                state.trackForTagEditor = addTrack
            },
            onViewDetails = {
                state.trackForPlaylistDialog = null
                state.detailStack = state.detailStack + LibraryDetail.LocalSong(addTrack)
            },
            onCreateNewClick = {
                state.pendingTrackForNewPlaylist = addTrack
                state.pendingTracksForNewPlaylist = null
                state.trackForPlaylistDialog = null
                state.showCreatePlaylistDialog = true
            },
        )
    }

    val batchTracks = state.batchAddToPlaylistTracks
    if (batchTracks != null) {
        BatchAddToPlaylistDialog(
            playlists = state.playlists,
            selectedCount = batchTracks.size,
            onDismiss = { state.batchAddToPlaylistTracks = null },
            onSelectPlaylist = { pl ->
                state.batchAddToPlaylistTracks = null
                scope.launch {
                    val added = withContext(Dispatchers.IO) {
                        addTracksToPlaylist(
                            dataDir,
                            pl.id,
                            batchTracks.map { it.contentUri.toString() },
                        )
                    }
                    state.refreshPlaylists()
                    state.clearTrackSelection()
                    Toast.makeText(
                        context,
                        state.s5.addedCountToPlaylist(added.toInt(), pl.name),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onCreateNewClick = {
                state.pendingTracksForNewPlaylist = batchTracks
                state.pendingTrackForNewPlaylist = null
                state.batchAddToPlaylistTracks = null
                state.showCreatePlaylistDialog = true
            },
        )
    }

    val editPlaylist = state.editingPlaylist
    if (editPlaylist != null) {
        PlaylistEditorDialog(
            playlist = editPlaylist,
            onDismiss = { state.editingPlaylist = null },
            onSave = { name, description, coverPath ->
                state.editingPlaylist = null
                scope.launch {
                    withContext(Dispatchers.IO) {
                        updatePlaylistDetails(dataDir, editPlaylist.id, name, description)
                        if (coverPath != editPlaylist.coverPath) {
                            setPlaylistCover(dataDir, editPlaylist.id, coverPath)
                            val oldPath = editPlaylist.coverPath
                            if (!oldPath.isNullOrBlank() && oldPath != coverPath) {
                                val coversDir = File(context.filesDir, "playlist_covers")
                                val oldFile = File(oldPath)
                                if (oldFile.parentFile?.canonicalPath == coversDir.canonicalPath) {
                                    runCatching { oldFile.delete() }
                                }
                            }
                        }
                    }
                    state.refreshPlaylists()
                }
            },
        )
    }

    val pendingDelete = state.pendingPlaylistDelete
    if (pendingDelete != null) {
        AlertDialog(
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
            onDismissRequest = { state.pendingPlaylistDelete = null },
            containerColor = SonoraPopover,
            title = {
                Text(
                    text = strings.deletePlaylistDesc,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                )
            },
            text = {
                Text(
                    text = state.s5.deletePlaylistConfirm(pendingDelete.name),
                    fontSize = 13.sp,
                    color = SonoraTextSecondary,
                )
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        shape = SonoraButtonShape,
                        onClick = { state.pendingPlaylistDelete = null },
                        modifier = Modifier.height(38.dp),
                    ) {
                        Text(
                            text = strings.cancelAction,
                            color = SonoraTextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                    TextButton(
                        shape = SonoraButtonShape,
                        modifier = Modifier.height(38.dp),
                        onClick = {
                            state.pendingPlaylistDelete = null
                            when (pendingDelete) {
                                is PendingPlaylistDelete.Local -> {
                                    val pl = pendingDelete.playlist
                                    scope.launch {
                                        val (ok, updatedPins) = withContext(Dispatchers.IO) {
                                            val deleted = deletePlaylist(dataDir, pl.id)
                                            val pins = if (deleted) {
                                                PinnedPlaylistsStore.removeLocal(context, pl.id)
                                            } else {
                                                null
                                            }
                                            deleted to pins
                                        }
                                        if (ok && updatedPins != null) {
                                            state.pinnedLocalIds = updatedPins
                                            state.detailStack = state.detailStack.filterNot {
                                                it is LibraryDetail.Playlist && it.id == pl.id
                                            }
                                        }
                                        state.refreshPlaylists()
                                    }
                                }
                                is PendingPlaylistDelete.Smart -> {
                                    val sm = pendingDelete.playlist
                                    state.detailStack = state.detailStack.filterNot {
                                        it is LibraryDetail.SmartPlaylist && it.id == sm.id
                                    }
                                    scope.launch {
                                        state.smartPlaylists = withContext(Dispatchers.IO) {
                                            SmartPlaylistsStore.delete(context, sm.id)
                                        }
                                    }
                                }
                                is PendingPlaylistDelete.ServerSmart -> {
                                    state.deleteServerSmartPlaylistAction(pendingDelete.playlist)
                                }
                                is PendingPlaylistDelete.Remote -> {
                                    state.deleteRemotePlaylistAction(pendingDelete.playlist)
                                }
                            }
                        },
                    ) {
                        Text(
                            text = state.s5.deleteAction,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraDanger,
                            fontSize = 13.sp,
                        )
                    }
                }
            },
        )
    }

    val editTagTrack = state.trackForTagEditor
    if (editTagTrack != null) {
        AudioTagEditorDialog(
            track = editTagTrack,
            onDismiss = { state.trackForTagEditor = null },
            onSave = { track, tags -> state.persistEditedTags(track, tags, true) },
        )
    }

    if (state.showSmartPlaylistEditor) {
        SmartPlaylistEditorDialog(
            initial = state.editingSmartPlaylist,
            onDismiss = {
                state.showSmartPlaylistEditor = false
                state.editingSmartPlaylist = null
            },
            onSave = { saved ->
                state.showSmartPlaylistEditor = false
                state.editingSmartPlaylist = null
                scope.launch {
                    state.smartPlaylists = withContext(Dispatchers.IO) {
                        SmartPlaylistsStore.upsert(context, saved)
                    }
                }
            },
        )
    }

    if (state.showServerSmartEditor) {
        val editingServer = state.editingServerSmartPlaylist
        val initialMapped = remember(editingServer) {
            editingServer?.let { SmartPlaylistsStore.fromNavidrome(it) }
        }
        SmartPlaylistEditorDialog(
            initial = initialMapped,
            onDismiss = {
                state.showServerSmartEditor = false
                state.editingServerSmartPlaylist = null
            },
            onSave = { saved ->
                state.showServerSmartEditor = false
                state.editingServerSmartPlaylist = null
                state.saveServerSmartPlaylistAction(editingServer, saved)
            },
        )
    }

    if (state.showLogsDialog) {
        AppLogsDialog(
            appVersion = state.appVersion,
            onDismiss = { state.showLogsDialog = false },
        )
    }

    if (state.showSubsonicFoldersDialog) {
        SubsonicMusicFoldersDialog(
            dataDir = dataDir,
            onSaved = { state.remoteRefreshNonce++ },
            onDismiss = { state.showSubsonicFoldersDialog = false },
        )
    }

    if (state.showCreatePlaylistDialog) {
        val noPendingLocal = state.pendingTrackForNewPlaylist == null && state.pendingTracksForNewPlaylist == null
        val canAlsoCreateRemote = noPendingLocal &&
            state.canUseNetwork &&
            !state.isYoutubeGuest &&
            state.activeProvider.slug in FAVORITE_PROVIDERS
        CreatePlaylistDialog(
            providerLabel = if (canAlsoCreateRemote) state.activeProvider.label(strings) else null,
            defaultToRemote = false,
            onImportPlaylist = if (noPendingLocal) state.onLaunchImportPlaylist else null,
            onImportFolder = if (noPendingLocal) state.onLaunchPlaylistFromFolder else null,
            onDismiss = {
                state.showCreatePlaylistDialog = false
                state.pendingTrackForNewPlaylist = null
                state.pendingTracksForNewPlaylist = null
            },
            onCreate = { name, useRemote ->
                val trackToAttach = state.pendingTrackForNewPlaylist
                val batchToAttach = state.pendingTracksForNewPlaylist
                state.showCreatePlaylistDialog = false
                state.pendingTrackForNewPlaylist = null
                state.pendingTracksForNewPlaylist = null
                if (useRemote && noPendingLocal) {
                    state.createRemotePlaylistAction(state.activeProvider.slug, name, emptyList())
                    return@CreatePlaylistDialog
                }
                scope.launch {
                    val (created, addedCount) = withContext(Dispatchers.IO) {
                        val pl = createPlaylist(dataDir, name)
                        var added = 0
                        if (pl != null) {
                            if (!batchToAttach.isNullOrEmpty()) {
                                added = addTracksToPlaylist(
                                    dataDir,
                                    pl.id,
                                    batchToAttach.map { it.contentUri.toString() },
                                ).toInt()
                            } else if (trackToAttach != null) {
                                if (addTrackToPlaylist(dataDir, pl.id, trackToAttach.contentUri.toString())) {
                                    added = 1
                                }
                            }
                        }
                        pl to added
                    }
                    state.refreshPlaylists()
                    if (created != null) {
                        if (!batchToAttach.isNullOrEmpty()) {
                            state.clearTrackSelection()
                            Toast.makeText(
                                context,
                                state.s5.addedCountToPlaylist(addedCount, created.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else if (trackToAttach != null) {
                            Toast.makeText(
                                context,
                                strings.createdAndAddedToast(created.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            },
        )
    }

    var lastToastTitle by remember { mutableStateOf("") }
    state.pendingFavoriteRemoval?.track?.title?.let { lastToastTitle = it }
    var lastInfoMessage by remember { mutableStateOf("") }
    state.infoToast?.let { lastInfoMessage = it.message }
    val toastDensity = LocalDensity.current
    val toastNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val toastStatusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val toastBottomPad = if (state.bottomChromeHeightPx > 0) {
        with(toastDensity) { state.bottomChromeHeightPx.toDp() } + 10.dp
    } else {
        toastNavInset + when {
            state.activeDetail == null && state.nowPlaying != null -> 124.dp
            state.activeDetail == null -> 60.dp
            state.nowPlaying != null -> 78.dp
            else -> 16.dp
        }
    }
    val toastAtTop = state.showNowPlaying
    val toastSlideSign = if (toastAtTop) -1 else 1
    val toastModifier = Modifier
        .align(if (toastAtTop) Alignment.TopCenter else Alignment.BottomCenter)
        .padding(
            start = 14.dp,
            end = 14.dp,
            top = if (toastAtTop) toastStatusInset + 58.dp else 0.dp,
            bottom = if (toastAtTop) 0.dp else toastBottomPad,
        )
        .widthIn(max = 520.dp)
    AnimatedVisibility(
        visible = state.pendingFavoriteRemoval != null,
        enter = slideInVertically(initialOffsetY = { it * toastSlideSign }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it * toastSlideSign }) + fadeOut(),
        modifier = toastModifier,
    ) {
        FavoriteUndoToast(
            trackTitle = lastToastTitle,
            onUndo = state::undoPendingFavoriteRemoval,
        )
    }
    AnimatedVisibility(
        visible = state.pendingFavoriteRemoval == null && state.infoToast != null,
        enter = slideInVertically(initialOffsetY = { it * toastSlideSign }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it * toastSlideSign }) + fadeOut(),
        modifier = toastModifier,
    ) {
        SonoraInfoToast(
            message = lastInfoMessage,
            onDismiss = { state.infoToast = null },
        )
    }
}
