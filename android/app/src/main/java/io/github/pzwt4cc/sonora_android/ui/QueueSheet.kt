package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.ActiveDownloadItem
import io.github.pzwt4cc.sonora_android.data.DownloadedTrackEntry
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage2StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import io.github.pzwt4cc.sonora_android.player.AudioRouteDevice
import io.github.pzwt4cc.sonora_android.player.AudioRouteMonitor
import io.github.pzwt4cc.sonora_android.player.SleepTimerMode
import io.github.pzwt4cc.sonora_android.player.SonoraMediaCache
import android.media.AudioDeviceInfo
import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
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
internal fun QueueDeck(
    upcomingItems: List<QueueTrackItem>,
    showSimilarSection: Boolean,
    upNextTracks: List<RemoteTrack>,
    upNextLoading: Boolean,
    onClearUpcoming: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onPlaySimilarTrack: (List<RemoteTrack>, Int) -> Unit,
    onAppendSimilarTrack: (RemoteTrack) -> Unit,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val density = LocalDensity.current
    val rowStepPx = remember(density) { with(density) { 56.dp.toPx() } }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestMove by rememberUpdatedState(onMoveQueueItem)
    val keyedItems = remember(upcomingItems) {
        val counts = HashMap<String, Int>()
        upcomingItems.map { item ->
            val occ = (counts[item.id] ?: 0)
            counts[item.id] = occ + 1
            "upcoming_${item.id}_$occ" to item
        }
    }
    val latestKeyedItems by rememberUpdatedState(keyedItems)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = strings.nextInQueueTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                )
                if (upcomingItems.isNotEmpty()) {
                    Text(
                        text = strings.formatTracksCount(upcomingItems.size),
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                    )
                }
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
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.04f to Color.Black,
                            0.92f to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (upcomingItems.isEmpty()) {
                item(key = "queue_next_empty") {
                    Text(
                        text = strings.queueEmptyNext,
                        fontSize = 13.sp,
                        color = SonoraTextMuted,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                }
            } else {
                itemsIndexed(
                    keyedItems,
                    key = { _, pair -> pair.first },
                    contentType = { _, _ -> "queue_upcoming_row" },
                ) { idx, (rowKey, item) ->
                    val canMoveUp = idx > 0
                    val canMoveDown = idx < upcomingItems.lastIndex
                    val prevIndex = if (canMoveUp) upcomingItems[idx - 1].queueIndex else item.queueIndex
                    val nextIndex = if (canMoveDown) upcomingItems[idx + 1].queueIndex else item.queueIndex
                    val isDragging = draggingKey == rowKey

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                    alpha = 0.94f
                                }
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDragging) SonoraSurface else Color.Transparent)
                            .clickable { onSelectQueueIndex(item.queueIndex) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (upcomingItems.size > 1) {
                            Box(
                                modifier = Modifier
                                    .size(width = 24.dp, height = 38.dp)
                                    .semantics { contentDescription = s5.dragToReorderDesc }
                                    .pointerInput(rowKey) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingKey = rowKey
                                                dragOffsetY = 0f
                                            },
                                            onDragEnd = {
                                                draggingKey = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggingKey = null
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val list = latestKeyedItems
                                                val curIdx = list.indexOfFirst { it.first == rowKey }
                                                if (curIdx >= 0) {
                                                    if (dragOffsetY > rowStepPx * 0.6f && curIdx < list.lastIndex) {
                                                        latestMove(list[curIdx].second.queueIndex, list[curIdx + 1].second.queueIndex)
                                                        dragOffsetY -= rowStepPx
                                                    } else if (dragOffsetY < -rowStepPx * 0.6f && curIdx > 0) {
                                                        latestMove(list[curIdx].second.queueIndex, list[curIdx - 1].second.queueIndex)
                                                        dragOffsetY += rowStepPx
                                                    }
                                                }
                                            },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val dotColor = if (isDragging) SonoraPrimary else SonoraTextMuted
                                Canvas(modifier = Modifier.size(width = 10.dp, height = 16.dp)) {
                                    val r = 1.4.dp.toPx()
                                    val xs = floatArrayOf(size.width * 0.28f, size.width * 0.72f)
                                    val ys = floatArrayOf(size.height * 0.2f, size.height * 0.5f, size.height * 0.8f)
                                    for (y in ys) {
                                        for (x in xs) {
                                            drawCircle(color = dotColor, radius = r, center = Offset(x, y))
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }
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
                                    painter = painterResource(R.drawable.ic_sonora_chevron_down),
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
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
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
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }

                    upNextTracks.isEmpty() -> {
                        item(key = "queue_similar_empty") {
                            Text(
                                text = strings.upNextEmpty,
                                fontSize = 13.sp,
                                color = SonoraTextMuted,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }

                    else -> {
                        itemsIndexed(
                            upNextTracks,
                            key = { idx, tr -> "similar_${tr.provider}_${tr.id}_$idx" },
                            contentType = { _, _ -> "queue_similar_row" },
                        ) { idx, track ->
                            val artworkUri = remember(track.artworkUrl) {
                                track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onPlaySimilarTrack(upNextTracks, idx) }
                                    .padding(vertical = 6.dp),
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
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)?,
    onGoToArtist: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    onViewDetails: (() -> Unit)? = null,
    onCopyLink: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val showDownloadIcon = isDownloading || (isDownloaded && onRemoveDownload != null) || onDownload != null
    val hasPlaylistSection = onAddToPlaylist != null || onRemoveFromPlaylist != null
    val hasNavSection = onGoToAlbum != null || onGoToArtist != null || onStartRadio != null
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
                    text = track.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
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
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onToggleFavorite != null || showDownloadIcon) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (onToggleFavorite != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onToggleFavorite),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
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
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (showDownloadIcon) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isDownloading) {
                                        if (isDownloaded && onRemoveDownload != null) {
                                            onRemoveDownload()
                                        } else {
                                            onDownload?.invoke()
                                        }
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isDownloading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 1.8.dp,
                                            color = SonoraTextPrimary,
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(
                                                if (isDownloaded) R.drawable.ic_sonora_trash else R.drawable.ic_sonora_download,
                                            ),
                                            contentDescription = if (isDownloaded) s2.menuRemoveDownload else s2.menuDownload,
                                            tint = SonoraTextPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (hasPlaylistSection) {
                    if (onAddToPlaylist != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_playlists,
                            label = strings.addToPlaylistTitle,
                            trailingChevron = true,
                            onClick = onAddToPlaylist,
                        )
                    }
                    if (onRemoveFromPlaylist != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_close,
                            label = strings.removeFromPlaylistDesc,
                            onClick = onRemoveFromPlaylist,
                        )
                    }
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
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
                if (hasNavSection) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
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
                            trailingChevron = true,
                            onClick = onGoToArtist,
                        )
                    }
                    if (onStartRadio != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_shuffle,
                            label = strings.startRadioAction,
                            onClick = onStartRadio,
                        )
                    }
                }
                if (onCopyLink != null || onViewDetails != null) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    if (onViewDetails != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_info,
                            label = s5.trackDetails,
                            onClick = onViewDetails,
                        )
                    }
                    if (onCopyLink != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_link,
                            label = strings.copyLinkAction,
                            trailingChevron = true,
                            onClick = onCopyLink,
                        )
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

@Composable
internal fun RemoteCollectionActionsDialog(
    title: String,
    subtitle: String,
    playLabel: String,
    isPinned: Boolean,
    allDownloaded: Boolean,
    anyDownloading: Boolean,
    onDismiss: () -> Unit,
    onDownloadAll: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    favoritesOnly: Boolean = false,
    onToggleFavoritesOnly: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    isPublic: Boolean? = null,
    onTogglePublic: (() -> Unit)? = null,
    onEditPlaylist: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    onCopyLink: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val hasQueueSection = onStartRadio != null || onPlayNext != null || onAddToQueue != null
    SonoraModalDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onToggleFavorite != null || onDownloadAll != null || onTogglePin != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (onToggleFavorite != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isFavorite) SonoraPrimary.copy(alpha = 0.14f) else SonoraSurface,
                                border = BorderStroke(1.dp, if (isFavorite) SonoraPrimary.copy(alpha = 0.45f) else SonoraBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onToggleFavorite),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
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
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (onDownloadAll != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !allDownloaded && !anyDownloading) {
                                        onDownloadAll()
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (anyDownloading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 1.8.dp,
                                            color = SonoraTextPrimary,
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(
                                                if (allDownloaded) R.drawable.ic_sonora_check else R.drawable.ic_sonora_download,
                                            ),
                                            contentDescription = s2.menuDownload,
                                            tint = SonoraTextPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (onTogglePin != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isPinned) SonoraPrimary.copy(alpha = 0.14f) else SonoraSurface,
                                border = BorderStroke(1.dp, if (isPinned) SonoraPrimary.copy(alpha = 0.45f) else SonoraBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onTogglePin),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_pin),
                                        contentDescription = if (isPinned) strings.unpinAction else strings.pinAction,
                                        tint = if (isPinned) SonoraPrimary else SonoraTextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (onPlay != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_play,
                        label = playLabel,
                        onClick = onPlay,
                    )
                }
                if (onAddToPlaylist != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_playlists,
                        label = strings.addToPlaylistTitle,
                        trailingChevron = true,
                        onClick = onAddToPlaylist,
                    )
                }
                if (onPlay != null && hasQueueSection) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                if (onStartRadio != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_shuffle,
                        label = strings.startRadioAction,
                        onClick = onStartRadio,
                    )
                }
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
                if (onToggleFavoritesOnly != null) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (favoritesOnly) SonoraPrimary.copy(alpha = 0.14f) else SonoraSurface,
                        border = BorderStroke(1.dp, if (favoritesOnly) SonoraPrimary.copy(alpha = 0.45f) else SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleFavoritesOnly),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (favoritesOnly) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                                ),
                                contentDescription = null,
                                tint = if (favoritesOnly) SonoraPrimary else SonoraTextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = s5.favoritesOnly,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (favoritesOnly) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_check),
                                    contentDescription = null,
                                    tint = SonoraPrimary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
                if (onCopyLink != null) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_link,
                        label = strings.copyLinkAction,
                        trailingChevron = true,
                        onClick = onCopyLink,
                    )
                }
                if (onTogglePublic != null || onEditPlaylist != null || onDeletePlaylist != null) {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    if (onTogglePublic != null) {
                        val currentlyPublic = isPublic == true
                        DialogActionRow(
                            iconRes = if (currentlyPublic) R.drawable.ic_sonora_lock else R.drawable.ic_sonora_globe,
                            label = if (currentlyPublic) strings.makePrivateAction else strings.makePublicAction,
                            onClick = onTogglePublic,
                        )
                    }
                    if (onEditPlaylist != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_edit,
                            label = strings.editPlaylistAction,
                            onClick = onEditPlaylist,
                        )
                    }
                    if (onDeletePlaylist != null) {
                        DialogActionRow(
                            iconRes = R.drawable.ic_sonora_trash,
                            label = strings.deletePlaylistDesc,
                            tint = SonoraDanger,
                            onClick = onDeletePlaylist,
                        )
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

@Composable
internal fun DialogActionRow(
    iconRes: Int,
    label: String,
    trailingChevron: Boolean = false,
    tint: Color = SonoraTextPrimary,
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailingChevron) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_chevron_right),
                    contentDescription = null,
                    tint = SonoraTextMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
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
    SonoraModalDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            val isCountdown = mode is SleepTimerMode.Countdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = strings.sleepTimerTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (statusText != null) {
                    Text(
                        text = statusText,
                        style = TextStyle(
                            fontSize = if (isCountdown) 15.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = SonoraProgressBar,
                        maxLines = 1,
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


@Composable
internal fun AudioOutputDialog(
    devices: List<AudioRouteDevice>,
    currentDevice: AudioRouteDevice?,
    preferredDeviceId: String?,
    onSelectDevice: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    LaunchedEffect(Unit) {
        AudioRouteMonitor.refreshDevices()
    }
    SonoraModalDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = s2.outputDeviceTitle,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutputDeviceChoiceRow(
                    title = s2.outputSystemDefault,
                    subtitle = currentDevice?.name,
                    iconRes = audioRouteIconRes(currentDevice),
                    selected = preferredDeviceId == null,
                    onClick = {
                        onSelectDevice(null)
                        onDismiss()
                    },
                )
                devices.forEach { device ->
                    OutputDeviceChoiceRow(
                        title = device.name,
                        subtitle = null,
                        iconRes = audioRouteIconRes(device),
                        selected = preferredDeviceId == device.id,
                        onClick = {
                            onSelectDevice(device.id)
                            onDismiss()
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
                TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                    Text(strings.closeAction, color = SonoraTextSecondary)
                }
            }
        },
    )
}

@DrawableRes
internal fun audioRouteIconRes(device: AudioRouteDevice?): Int {
    if (device == null) return R.drawable.ic_sonora_speaker
    return when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.drawable.ic_sonora_device_phone
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID,
        26 -> R.drawable.ic_sonora_device_headphones
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        30 -> {
            val lower = device.name.lowercase()
            if ("speaker" in lower || "soundbar" in lower || "boom" in lower || "jbl" in lower) {
                R.drawable.ic_sonora_device_speaker
            } else {
                R.drawable.ic_sonora_device_bluetooth
            }
        }
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        29 -> R.drawable.ic_sonora_device_tv
        27,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_AUX_LINE,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> R.drawable.ic_sonora_device_speaker
        else -> R.drawable.ic_sonora_speaker
    }
}

@Composable
private fun OutputDeviceChoiceRow(
    title: String,
    subtitle: String?,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) SonoraProgressBar.copy(alpha = 0.14f) else SonoraSurface,
        border = BorderStroke(
            1.dp,
            if (selected) SonoraProgressBar.copy(alpha = 0.45f) else SonoraBorder,
        ),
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
                tint = if (selected) SonoraProgressBar else SonoraTextSecondary,
                modifier = Modifier.size(16.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = SonoraTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_check),
                    contentDescription = null,
                    tint = SonoraProgressBar,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun DownloadsOverlay(
    activeDownloads: List<ActiveDownloadItem>,
    downloadedEntries: List<DownloadedTrackEntry>,
    cachedTracks: List<SonoraMediaCache.CachedTrackEntry>,
    cacheUsedBytes: Long,
    cacheLimitGb: Int,
    remoteTrackByKey: Map<String, RemoteTrack>,
    onCancelDownload: (String) -> Unit,
    onCancelAllDownloads: () -> Unit,
    onPlayDownloaded: (List<RemoteTrack>, Int) -> Unit,
    onRemoveDownloaded: (DownloadedTrackEntry) -> Unit,
    onRemoveAllDownloads: () -> Unit,
    onRemoveCached: (String) -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    BackHandler(onBack = onDismiss)

    fun formatCompactBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return if (safe < 1024L * 1024L) {
            "${(safe / 1024L).coerceAtLeast(1L)} KB"
        } else {
            s2.formatSizeBytes(safe)
        }
    }

    val downloadedTracks = remember(downloadedEntries) {
        downloadedEntries.map { it.toRemoteTrack() }
    }
    val downloadsTotalBytes = remember(downloadedEntries) {
        downloadedEntries.sumOf { it.fileSize.coerceAtLeast(0L) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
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
                text = s2.groupDownloads,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
                modifier = Modifier.weight(1f),
            )
            if (activeDownloads.isNotEmpty()) {
                Text(
                    text = s2.cancelAllAction,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onCancelAllDownloads)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }

        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

        if (activeDownloads.isEmpty() && downloadedEntries.isEmpty() && cachedTracks.isEmpty() && cacheUsedBytes <= 0L) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = s2.downloadsEmpty,
                    fontSize = 14.sp,
                    color = SonoraTextSecondary,
                )
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (activeDownloads.isNotEmpty()) {
                item(key = "active_header") {
                    DownloadsSectionHeader(
                        title = "${s2.activeDownloadsTitle} (${activeDownloads.size})",
                        actionLabel = null,
                        onActionClick = null,
                    )
                }
                items(activeDownloads, key = { "active_${it.key}" }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AlbumArt(
                            uri = item.track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                            modifier = Modifier.size(40.dp),
                            isActive = false,
                            cornerRadius = 6.dp,
                            iconSize = 16.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = item.track.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sizeLabel = if (item.totalBytes > 0L) {
                                "${formatCompactBytes(item.downloadedBytes)} / ${formatCompactBytes(item.totalBytes)}"
                            } else if (item.downloadedBytes > 0L) {
                                formatCompactBytes(item.downloadedBytes)
                            } else {
                                s2.downloadingLabel
                            }
                            Text(
                                text = "${item.track.artist} · $sizeLabel",
                                fontSize = 11.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.totalBytes > 0L) {
                                val fraction = (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape),
                                    color = SonoraProgressBar,
                                    trackColor = SonoraSurface,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape),
                                    color = SonoraProgressBar,
                                    trackColor = SonoraSurface,
                                )
                            }
                        }
                        IconButton(
                            onClick = { onCancelDownload(item.key) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_close),
                                contentDescription = strings.closeAction,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                }
            }

            if (downloadedEntries.isNotEmpty()) {
                item(key = "downloaded_header") {
                    DownloadsSectionHeader(
                        title = "${s2.groupDownloads} (${downloadedEntries.size}) · ${formatCompactBytes(downloadsTotalBytes)}",
                        actionLabel = s2.downloadsRemove,
                        onActionClick = onRemoveAllDownloads,
                    )
                }
                itemsIndexed(downloadedEntries, key = { _, entry -> "dl_${entry.provider}:${entry.id}" }) { index, entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPlayDownloaded(downloadedTracks, index)
                                onDismiss()
                            }
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AlbumArt(
                            uri = entry.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                            modifier = Modifier.size(40.dp),
                            isActive = false,
                            cornerRadius = 6.dp,
                            iconSize = 16.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = entry.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${entry.artist} · ${formatCompactBytes(entry.fileSize)}",
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onRemoveDownloaded(entry) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_trash),
                                contentDescription = s2.menuRemoveDownload,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                }
            }

            if (cachedTracks.isNotEmpty() || cacheUsedBytes > 0L) {
                item(key = "cache_header") {
                    val usedLabel = formatCompactBytes(cacheUsedBytes)
                    val limitLabel = s2.formatGb(cacheLimitGb.toString())
                    Column(modifier = Modifier.fillMaxWidth()) {
                        DownloadsSectionHeader(
                            title = "${s2.cachedTracksTitle} · $usedLabel / $limitLabel",
                            actionLabel = if (cacheUsedBytes > 0L) s2.cacheClear else null,
                            onActionClick = onClearCache,
                        )
                        val limitBytes = cacheLimitGb.coerceIn(1, 64).toFloat() * 1024f * 1024f * 1024f
                        val cacheFraction = (cacheUsedBytes.toFloat() / limitBytes).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { cacheFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .height(3.dp)
                                .clip(CircleShape),
                            color = SonoraProgressBar,
                            trackColor = SonoraSurface,
                        )
                    }
                }
                items(cachedTracks, key = { "cache_${it.key}" }) { cached ->
                    val meta = remoteTrackByKey["remote:${cached.trackKey}"] ?: remoteTrackByKey[cached.trackKey]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AlbumArt(
                            uri = meta?.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                            modifier = Modifier.size(40.dp),
                            isActive = false,
                            cornerRadius = 6.dp,
                            iconSize = 16.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = meta?.title ?: cached.trackId,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subPrefix = meta?.artist?.takeIf { it.isNotBlank() } ?: cached.provider
                            Text(
                                text = "$subPrefix · ${formatCompactBytes(cached.sizeBytes)}",
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onRemoveCached(cached.key) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_trash),
                                contentDescription = s2.cacheClear,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                }
            }
        }
    }
}

@Composable
private fun DownloadsSectionHeader(
    title: String,
    actionLabel: String?,
    onActionClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = SonoraTextMuted,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
