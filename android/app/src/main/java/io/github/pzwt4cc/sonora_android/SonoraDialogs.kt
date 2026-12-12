package io.github.pzwt4cc.sonora_android

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.data.SmartPlaylistsStore
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import io.github.pzwt4cc.sonora_android.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.addTrackToPlaylist
import uniffi.sonora_ffi.createPlaylist

@Composable
internal fun BoxScope.SonoraDialogs(state: SonoraAppState) {
    val context = state.context
    val scope = state.scope
    val dataDir = state.dataDir
    val strings = state.strings

    if (state.showSleepTimerDialog) {
        SleepTimerDialog(
            mode = state.sleepTimerMode,
            onDismiss = { state.showSleepTimerDialog = false },
            onSelectMinutes = { mins -> PlaybackService.startSleepCountdown(mins) },
            onSelectEndOfTrack = { PlaybackService.startSleepEndOfTrack() },
            onCancelTimer = { PlaybackService.cancelSleepTimer() },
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
        RemoteTrackActionsDialog(
            track = remoteMenuTrack,
            isDownloaded = menuKey in state.downloadedEntries,
            isDownloading = menuKey in state.downloadingKeys,
            isFavorite = favoriteTrackKey(remoteMenuTrack.provider, remoteMenuTrack.id) in state.favoriteTrackKeys,
            onDismiss = { state.remoteTrackForMenu = null },
            onToggleFavorite = if (state.canUseNetwork && remoteMenuTrack.provider in FAVORITE_PROVIDERS) {
                {
                    val target = remoteMenuTrack
                    state.remoteTrackForMenu = null
                    state.toggleRemoteFavorite(target)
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
            onStartRadio = if (remoteMenuTrack.provider == "youtube") {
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
            onCreateNewClick = {
                state.pendingTrackForNewPlaylist = addTrack
                state.trackForPlaylistDialog = null
                state.showCreatePlaylistDialog = true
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

    if (state.showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = {
                state.showCreatePlaylistDialog = false
                state.pendingTrackForNewPlaylist = null
            },
            onCreate = { name ->
                val trackToAttach = state.pendingTrackForNewPlaylist
                state.showCreatePlaylistDialog = false
                state.pendingTrackForNewPlaylist = null
                scope.launch {
                    val created = withContext(Dispatchers.IO) {
                        val pl = createPlaylist(dataDir, name)
                        if (pl != null && trackToAttach != null) {
                            addTrackToPlaylist(dataDir, pl.id, trackToAttach.contentUri.toString())
                        }
                        pl
                    }
                    state.refreshPlaylists()
                    if (created != null && trackToAttach != null) {
                        Toast.makeText(
                            context,
                            strings.createdAndAddedToast(created.name),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }

    var lastToastTitle by remember { mutableStateOf("") }
    state.pendingFavoriteRemoval?.track?.title?.let { lastToastTitle = it }
    var lastLikeDestName by remember { mutableStateOf("") }
    var lastLikeAlreadyPresent by remember { mutableStateOf(false) }
    state.likeToast?.let {
        lastLikeDestName = it.destinationName
        lastLikeAlreadyPresent = it.alreadyPresent
    }
    val toastNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val toastBottomPad = toastNavInset + when {
        state.showQueue || state.showNowPlaying -> 16.dp
        state.activeDetail == null && state.nowPlaying != null -> 112.dp
        state.activeDetail == null -> 56.dp
        state.nowPlaying != null -> 76.dp
        else -> 16.dp
    }
    AnimatedVisibility(
        visible = state.pendingFavoriteRemoval != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 14.dp, end = 14.dp, bottom = toastBottomPad)
            .widthIn(max = 520.dp),
    ) {
        FavoriteUndoToast(
            trackTitle = lastToastTitle,
            onUndo = state::undoPendingFavoriteRemoval,
        )
    }
    AnimatedVisibility(
        visible = state.pendingFavoriteRemoval == null && state.likeToast != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 14.dp, end = 14.dp, bottom = toastBottomPad)
            .widthIn(max = 520.dp),
    ) {
        LikeAddedToast(
            destinationName = lastLikeDestName,
            alreadyPresent = lastLikeAlreadyPresent,
            onChangeDestination = {
                state.likeToast?.let { current ->
                    state.likeDestDialogTrack = current.track to current.addedToStandardLikes
                    state.likeToast = null
                }
            },
        )
    }
    val destDialogPair = state.likeDestDialogTrack
    if (destDialogPair != null) {
        LikeDestinationDialog(
            playlists = state.remotePlaylists,
            selectedPlaylistId = state.defaultLikePlaylist?.first,
            onSelect = { chosen ->
                state.applyDefaultLikeDestination(destDialogPair.first, destDialogPair.second, chosen)
            },
            onDismiss = { state.likeDestDialogTrack = null },
        )
    }
}
