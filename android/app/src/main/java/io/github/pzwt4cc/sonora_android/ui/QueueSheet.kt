package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage2StringsFor
import io.github.pzwt4cc.sonora_android.player.SleepTimerMode
import android.os.SystemClock
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import uniffi.sonora_ffi.RemoteTrack

internal data class QueueTrackItem(
    val queueIndex: Int,
    val id: String,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
)

@Composable
internal fun QueueOverlay(
    currentTrack: NowPlayingState?,
    upcomingItems: List<QueueTrackItem>,
    showSimilarSection: Boolean,
    upNextTracks: List<RemoteTrack>,
    upNextLoading: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onDismiss: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onClearUpcoming: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onPlaySimilarTrack: (List<RemoteTrack>, Int) -> Unit,
    onAppendSimilarTrack: (RemoteTrack) -> Unit,
) {
    val strings = LocalAppStrings.current
    BackHandler(onBack = onDismiss)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_chevron_down),
                    contentDescription = strings.closeAction,
                    tint = SonoraTextSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = strings.queueTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_shuffle),
                    contentDescription = "Shuffle",
                    tint = if (shuffleEnabled) SonoraTextPrimary else SonoraTextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (repeatMode == Player.REPEAT_MODE_ONE) {
                            R.drawable.ic_sonora_repeat_one
                        } else {
                            R.drawable.ic_sonora_repeat
                        },
                    ),
                    contentDescription = "Repeat",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) SonoraTextPrimary else SonoraTextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (upcomingItems.isNotEmpty()) {
                Text(
                    text = strings.clearQueueAction,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onClearUpcoming)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }

        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (currentTrack != null) {
                item(key = "queue_now_label") {
                    Text(
                        text = strings.nowPlayingLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }
                item(key = "queue_now_card") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AlbumArt(
                                uri = currentTrack.artworkUri,
                                modifier = Modifier.size(44.dp),
                                cornerRadius = 6.dp,
                                iconSize = 18.dp,
                                isActive = true,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = currentTrack.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = currentTrack.artist,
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

            item(key = "queue_next_label") {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.nextInQueueTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextSecondary,
                    )
                    if (upcomingItems.isNotEmpty()) {
                        Text(
                            text = strings.formatTracksCount(upcomingItems.size),
                            fontSize = 12.sp,
                            color = SonoraTextMuted,
                        )
                    }
                }
            }

            if (upcomingItems.isEmpty()) {
                item(key = "queue_next_empty") {
                    Text(
                        text = strings.queueEmptyNext,
                        fontSize = 13.sp,
                        color = SonoraTextMuted,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            } else {
                itemsIndexed(
                    upcomingItems,
                    key = { idx, item -> "upcoming_${item.queueIndex}_${item.id}_$idx" },
                ) { idx, item ->
                    val canMoveUp = idx > 0
                    val canMoveDown = idx < upcomingItems.lastIndex
                    val prevIndex = if (canMoveUp) upcomingItems[idx - 1].queueIndex else item.queueIndex
                    val nextIndex = if (canMoveDown) upcomingItems[idx + 1].queueIndex else item.queueIndex

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectQueueIndex(item.queueIndex) }
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AlbumArt(
                            uri = item.artworkUri,
                            modifier = Modifier.size(40.dp),
                            cornerRadius = 6.dp,
                            iconSize = 16.dp,
                            isActive = false,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.artist,
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (canMoveUp) {
                            IconButton(
                                onClick = { onMoveQueueItem(item.queueIndex, prevIndex) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_chevron_up),
                                    contentDescription = strings.moveUpDesc,
                                    tint = SonoraTextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (canMoveDown) {
                            IconButton(
                                onClick = { onMoveQueueItem(item.queueIndex, nextIndex) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_chevron_down_sm),
                                    contentDescription = strings.moveDownDesc,
                                    tint = SonoraTextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = { onRemoveQueueItem(item.queueIndex) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_close),
                                contentDescription = strings.removeFromQueueDesc,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            if (showSimilarSection) {
                item(key = "queue_similar_header") {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.similarTracksTitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraTextSecondary,
                        )
                        if (upNextLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.5.dp,
                                color = SonoraTextSecondary,
                            )
                        }
                    }
                }

                when {
                    upNextLoading && upNextTracks.isEmpty() -> {
                        item(key = "queue_similar_loading") {
                            Text(
                                text = strings.upNextLoading,
                                fontSize = 13.sp,
                                color = SonoraTextMuted,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }

                    upNextTracks.isEmpty() -> {
                        item(key = "queue_similar_empty") {
                            Text(
                                text = strings.upNextEmpty,
                                fontSize = 13.sp,
                                color = SonoraTextMuted,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }

                    else -> {
                        itemsIndexed(
                            upNextTracks,
                            key = { idx, tr -> "similar_${tr.provider}_${tr.id}_$idx" },
                        ) { idx, track ->
                            val artworkUri = remember(track.artworkUrl) {
                                track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlaySimilarTrack(upNextTracks, idx) }
                                    .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AlbumArt(
                                    uri = artworkUri,
                                    modifier = Modifier.size(40.dp),
                                    cornerRadius = 6.dp,
                                    iconSize = 16.dp,
                                    isActive = false,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = track.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SonoraTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = if (track.album.isNotBlank()) {
                                        "${track.artist} · ${track.album}"
                                    } else {
                                        track.artist
                                    }
                                    Text(
                                        text = sub,
                                        fontSize = 12.sp,
                                        color = SonoraTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onAppendSimilarTrack(track) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_plus),
                                        contentDescription = strings.addToQueueAction,
                                        tint = SonoraTextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RemoteTrackActionsDialog(
    track: RemoteTrack,
    isFavorite: Boolean = false,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onDismiss: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)?,
    onGoToArtist: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = strings.trackActionsTitle,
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
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DialogActionRow(
                    iconRes = R.drawable.ic_sonora_queue,
                    label = strings.playNextAction,
                    onClick = onPlayNext,
                )
                DialogActionRow(
                    iconRes = R.drawable.ic_sonora_plus,
                    label = strings.addToQueueAction,
                    onClick = onAddToQueue,
                )
                if (onToggleFavorite != null) {
                    DialogActionRow(
                        iconRes = if (isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                        label = if (isFavorite) strings.removeFromFavoritesAction else strings.addToFavoritesAction,
                        onClick = onToggleFavorite,
                    )
                }
                if (isDownloading) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_download,
                        label = s2.downloadingLabel,
                        onClick = {},
                    )
                } else if (isDownloaded && onRemoveDownload != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_trash,
                        label = s2.menuRemoveDownload,
                        onClick = onRemoveDownload,
                    )
                } else if (onDownload != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_download,
                        label = s2.menuDownload,
                        onClick = onDownload,
                    )
                }
                if (onStartRadio != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_shuffle,
                        label = strings.startRadioAction,
                        onClick = onStartRadio,
                    )
                }
                if (onGoToArtist != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_artists,
                        label = strings.goToArtistAction,
                        onClick = onGoToArtist,
                    )
                }
                if (onGoToAlbum != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_albums,
                        label = strings.goToAlbumAction,
                        onClick = onGoToAlbum,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.closeAction, color = SonoraTextSecondary)
            }
        },
    )
}

@Composable
internal fun DialogActionRow(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SonoraSurface,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = SonoraTextPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
        }
    }
}

@Composable
internal fun SleepTimerDialog(
    mode: SleepTimerMode,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var nowElapsed by remember(mode) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(mode) {
        if (mode is SleepTimerMode.Countdown) {
            while (true) {
                nowElapsed = SystemClock.elapsedRealtime()
                if (nowElapsed >= mode.endElapsedMs) break
                delay(500L)
            }
        }
    }
    val statusText = when (mode) {
        SleepTimerMode.Off -> null
        SleepTimerMode.EndOfTrack -> strings.sleepTimerEndOfTrack
        is SleepTimerMode.Countdown -> {
            val remSecs = ((mode.endElapsedMs - nowElapsed).coerceAtLeast(0L) + 999L) / 1000L
            val mins = remSecs / 60L
            val secs = remSecs % 60L
            "%d:%02d".format(mins, secs)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = strings.sleepTimerTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (statusText != null) {
                    Text(
                        text = statusText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraProgressBar,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(15, 30, 45, 60).forEach { mins ->
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_sleep,
                        label = strings.sleepTimerMinutes(mins),
                        onClick = {
                            onSelectMinutes(mins)
                            onDismiss()
                        },
                    )
                }
                DialogActionRow(
                    iconRes = R.drawable.ic_sonora_music_note,
                    label = strings.sleepTimerEndOfTrack,
                    onClick = {
                        onSelectEndOfTrack()
                        onDismiss()
                    },
                )
                if (mode != SleepTimerMode.Off) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_close,
                        label = strings.sleepTimerCancel,
                        onClick = {
                            onCancelTimer()
                            onDismiss()
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.closeAction, color = SonoraTextSecondary)
            }
        },
    )
}
