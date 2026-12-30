package io.github.pzwt4cc.sonora_android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.data.LyricsLookupCache
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage3StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.AudioFileInfo
import uniffi.sonora_ffi.LyricsData
import uniffi.sonora_ffi.LyricsQueryRequest
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.RemoteGenre
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.fetchLyrics
import uniffi.sonora_ffi.readAudioFileInfoFd
import java.io.File
import java.util.Locale

internal val RADIO_PROVIDERS: Set<String> = setOf(
    "youtube",
    "tidal",
    "deezer",
    "soundcloud",
    "subsonic",
    "jellyfin",
    "plex",
)

internal fun playlistCoverFile(coverPath: String?): File? {
    val path = coverPath?.takeIf { it.isNotBlank() } ?: return null
    val file = File(path)
    return file.takeIf { it.exists() && it.length() > 0L }
}

internal val LocalCoverViewerOrigin = staticCompositionLocalOf<((Rect, Dp) -> Unit)?> { null }

@Composable
internal fun Modifier.coverViewerClickable(
    cornerDp: Dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    if (!enabled) return this
    val reportOrigin = LocalCoverViewerOrigin.current
    var bounds by remember { mutableStateOf<Rect?>(null) }
    return this
        .onGloballyPositioned { coords -> bounds = coords.boundsInRoot() }
        .clickable {
            bounds?.let { reportOrigin?.invoke(it, cornerDp) }
            onClick()
        }
}

@Composable
internal fun CoverViewerOverlay(
    imageModel: Any,
    originBounds: Rect? = null,
    originCornerDp: Dp = 8.dp,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val progress = remember(imageModel) { Animatable(0f) }
    var closing by remember(imageModel) { mutableStateOf(false) }
    var targetBounds by remember(imageModel) { mutableStateOf<Rect?>(null) }
    var scale by remember(imageModel) { mutableFloatStateOf(1f) }
    var offset by remember(imageModel) { mutableStateOf(Offset.Zero) }
    val originCornerPx = with(density) { originCornerDp.toPx() }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        if (closing) return@rememberTransformableState
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale <= 1.01f) {
            Offset.Zero
        } else {
            Offset(
                x = (offset.x + panChange.x).coerceIn(-600f * nextScale, 600f * nextScale),
                y = (offset.y + panChange.y).coerceIn(-600f * nextScale, 600f * nextScale),
            )
        }
    }

    LaunchedEffect(imageModel) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        )
    }

    fun triggerDismiss() {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            )
            onDismiss()
        }
    }

    BackHandler(onBack = ::triggerDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f
            }
            .pointerInput(imageModel) {
                detectTapGestures(
                    onTap = {
                        if (scale <= 1.05f) triggerDismiss()
                    },
                    onDoubleTap = {
                        if (closing) return@detectTapGestures
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(Color.Black.copy(alpha = 0.94f)),
        )

        AsyncImage(
            model = imageModel,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInRoot()
                    if (rect.width > 0f && rect.height > 0f) {
                        targetBounds = rect
                    }
                }
                .transformable(state = transformState)
                .graphicsLayer {
                    val p = progress.value
                    val origin = originBounds
                    val target = targetBounds
                    val activeScale = lerp(1f, scale, p)
                    val activeOx = offset.x * p
                    val activeOy = offset.y * p
                    if (origin != null && target != null && target.width > 0f && target.height > 0f) {
                        val startScale = maxOf(
                            origin.width / target.width,
                            origin.height / target.height,
                        ).coerceIn(0.05f, 1.5f)
                        val curScale = lerp(startScale, 1f, p)
                        val tx = lerp(origin.center.x - target.center.x, 0f, p)
                        val ty = lerp(origin.center.y - target.center.y, 0f, p)
                        val renderedCorner = lerp(originCornerPx, 0f, p)
                        scaleX = curScale * activeScale
                        scaleY = curScale * activeScale
                        translationX = tx + activeOx
                        translationY = ty + activeOy
                        clip = renderedCorner > 0.5f
                        shape = RoundedCornerShape((renderedCorner / curScale.coerceAtLeast(0.05f)).coerceAtLeast(0f))
                        alpha = (p / 0.12f).coerceIn(0f, 1f)
                    } else {
                        val curScale = lerp(0.86f, 1f, p)
                        scaleX = curScale * activeScale
                        scaleY = curScale * activeScale
                        translationX = activeOx
                        translationY = activeOy
                        alpha = p
                    }
                },
        )

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(14.dp)
                .graphicsLayer { alpha = progress.value },
        ) {
            IconButton(
                onClick = ::triggerDismiss,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_close),
                    contentDescription = s5.closeAction,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun SearchHistoryView(
    queries: List<String>,
    prompt: String,
    onSelectQuery: (String) -> Unit,
    onRemoveQuery: (String) -> Unit,
    onClearAll: () -> Unit,
    genres: List<RemoteGenre> = emptyList(),
    genresTitle: String = "",
    onOpenGenre: (RemoteGenre) -> Unit = {},
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    if (queries.isEmpty() && genres.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPadding, bottom = bottomPadding, start = 24.dp, end = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_search),
                    contentDescription = null,
                    tint = SonoraTextMuted,
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SonoraTextSecondary,
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding + 8.dp, bottom = bottomPadding),
    ) {
        if (queries.isNotEmpty()) item(key = "history_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = s5.recentSearches,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextSecondary,
                )
                Text(
                    text = s5.clearHistory,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onClearAll)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        items(queries, key = { it.lowercase(Locale.ROOT) }) { query ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectQuery(query) }
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_search),
                    contentDescription = null,
                    tint = SonoraTextMuted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = query,
                    fontSize = 14.sp,
                    color = SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onRemoveQuery(query) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_close),
                        contentDescription = null,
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
        if (genres.isNotEmpty()) {
            item(key = "search_genres_shelf") {
                Spacer(Modifier.height(if (queries.isNotEmpty()) 18.dp else 4.dp))
                GenresAndMoodsShelf(
                    title = genresTitle.ifBlank { s5.genresAndMoodsTitle },
                    genres = genres,
                    onOpenGenre = onOpenGenre,
                )
            }
        }
    }
}

@Composable
internal fun AboutArtistCard(
    biography: String,
    onOpenFull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SonoraSurface,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenFull),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = s5.aboutArtist,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
            Text(
                text = biography,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = SonoraTextSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = s5.readMore,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraPrimary,
            )
        }
    }
}

@Composable
internal fun AboutArtistDialog(
    artistName: String,
    artworkUrl: String?,
    biography: String,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    SonoraModalDialog(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape),
                    )
                }
                Column {
                    Text(
                        text = s5.aboutArtist,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                    )
                    Text(
                        text = artistName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = biography,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = SonoraTextPrimary,
                )
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                    Text(s5.closeAction, color = SonoraPrimary)
                }
            }
        },
    )
}

@Composable
internal fun PlaylistEditorDialog(
    playlist: PlaylistRecord,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, coverPath: String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    var name by remember(playlist.id) { mutableStateOf(playlist.name) }
    var description by remember(playlist.id) { mutableStateOf(playlist.description) }
    var coverPath by remember(playlist.id) { mutableStateOf(playlist.coverPath) }
    var copyingCover by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        copyingCover = true
        scope.launch {
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "playlist_covers").apply { mkdirs() }
                    val dest = File(dir, "${playlist.id}_${System.currentTimeMillis()}.img")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    dest.takeIf { it.exists() && it.length() > 0L }?.absolutePath
                }.getOrNull()
            }
            copyingCover = false
            if (copied != null) {
                coverPath = copied
            }
        }
    }

    val previewFile = remember(coverPath) { playlistCoverFile(coverPath) }

    SonoraModalDialog(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        title = {
            Text(
                text = s5.editPlaylist,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SonoraSurface)
                            .clickable { imagePicker.launch(arrayOf("image/*")) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (previewFile != null) {
                            AsyncImage(
                                model = previewFile,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_playlists),
                                contentDescription = null,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        if (copyingCover) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = SonoraPrimary,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SonoraSurface,
                            border = BorderStroke(1.dp, SonoraBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { imagePicker.launch(arrayOf("image/*")) },
                        ) {
                            Text(
                                text = s5.chooseCover,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                        // Only offer remove cover when a custom cover is actually set.
                        if (previewFile != null) {
                            Text(
                                text = s5.removeCover,
                                fontSize = 12.sp,
                                color = Color(0xFFF87171),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { coverPath = null }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SonoraTextPrimary,
                    unfocusedTextColor = SonoraTextPrimary,
                    focusedBorderColor = SonoraPrimary,
                    unfocusedBorderColor = SonoraBorder,
                    focusedLabelColor = SonoraPrimary,
                    unfocusedLabelColor = SonoraTextSecondary,
                    cursorColor = SonoraPrimary,
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s5.playlistNameLabel, fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(s5.playlistDescriptionLabel, fontSize = 12.sp) },
                    placeholder = {
                        Text(
                            s5.playlistDescriptionPlaceholder,
                            fontSize = 12.sp,
                            color = SonoraTextMuted,
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            SonoraDialogButtonRow(
                dismissLabel = strings.cancelAction,
                onDismiss = onDismiss,
                confirmLabel = s4.saveAction,
                confirmEnabled = name.trim().isNotEmpty() && !copyingCover,
                onConfirm = { onSave(name.trim(), description.trim(), coverPath) },
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SongDetailView(
    dataDir: String,
    localTrack: LocalTrack? = null,
    remoteTrack: RemoteTrack? = null,
    isFavorite: Boolean = false,
    lyricsEnabled: Boolean = true,
    lyricsForLocalFiles: Boolean = true,
    lyricsWordSyncedFirst: Boolean = false,
    lyricsProviderOrder: List<String> = DEFAULT_LYRICS_PROVIDERS,
    enabledLyricsProviders: Set<String> = DEFAULT_LYRICS_PROVIDERS.toSet(),
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit,
    onCoverClick: (Any) -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onArtistClick: (() -> Unit)? = null,
    onAlbumClick: (() -> Unit)? = null,
    onEditTags: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val s3 = remember(strings.localeTag) { stage3StringsFor(strings.localeTag) }
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    val title = localTrack?.title ?: remoteTrack?.title.orEmpty()
    val artist = localTrack?.artist ?: remoteTrack?.artist.orEmpty()
    val album = localTrack?.album ?: remoteTrack?.album.orEmpty()
    val durationMs = localTrack?.durationMs ?: remoteTrack?.durationMs?.toLong() ?: 0L
    val coverModel: Any? = localTrack?.albumArtUri ?: remoteTrack?.artworkUrl?.takeIf { it.isNotBlank() }

    var fileInfo by remember(localTrack?.id) { mutableStateOf<AudioFileInfo?>(null) }
    var loadingInfo by remember(localTrack?.id) { mutableStateOf(localTrack != null) }

    LaunchedEffect(localTrack?.contentUri) {
        if (localTrack == null) {
            fileInfo = null
            loadingInfo = false
            return@LaunchedEffect
        }
        loadingInfo = true
        fileInfo = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openFileDescriptor(localTrack.contentUri, "r")?.use { pfd ->
                    readAudioFileInfoFd(pfd.detachFd())
                }
            }.getOrNull()
        }
        loadingInfo = false
    }

    val lyricsLookupKey = remember(
        title,
        artist,
        album,
        durationMs,
        localTrack?.id,
        localTrack?.contentUri,
        remoteTrack?.id,
        remoteTrack?.provider,
        lyricsForLocalFiles,
        lyricsWordSyncedFirst,
        lyricsProviderOrder,
        enabledLyricsProviders,
    ) {
        LyricsLookupCache.buildKey(
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            trackId = remoteTrack?.id ?: localTrack?.id?.toString(),
            trackProvider = remoteTrack?.provider ?: "offline",
            localContentUri = localTrack?.contentUri,
            lookupLocal = lyricsForLocalFiles,
            wordSyncedFirst = lyricsWordSyncedFirst,
            providerPriority = lyricsProviderOrder,
            enabledProviders = enabledLyricsProviders,
        )
    }
    val initialLyricsCache = remember(lyricsLookupKey) { LyricsLookupCache.peek(lyricsLookupKey) }
    var lyricsData by remember(lyricsLookupKey) { mutableStateOf<LyricsData?>(initialLyricsCache?.data) }
    var loadingLyrics by remember(lyricsLookupKey) { mutableStateOf(false) }

    LaunchedEffect(lyricsLookupKey, lyricsEnabled, dataDir) {
        if (!lyricsEnabled || title.isBlank() || enabledLyricsProviders.isEmpty()) {
            lyricsData = null
            loadingLyrics = false
            return@LaunchedEffect
        }
        val cached = LyricsLookupCache.peek(lyricsLookupKey)
        if (cached != null) {
            lyricsData = cached.data
            loadingLyrics = false
            return@LaunchedEffect
        }
        loadingLyrics = true
        lyricsData = LyricsLookupCache.fetch(
            context = context,
            dataDir = dataDir,
            key = lyricsLookupKey,
        )
        loadingLyrics = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_chevron_left),
                    contentDescription = strings.back,
                    tint = SonoraTextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = s5.trackDetails,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onToggleFavorite != null) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        painter = painterResource(
                            if (isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                        ),
                        contentDescription = null,
                        tint = if (isFavorite) SonoraPrimary else SonoraTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (onEditTags != null) {
                IconButton(onClick = onEditTags) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_edit),
                        contentDescription = s4.tagsEditTitle,
                        tint = SonoraTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomPadding + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "song_hero") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SonoraSurface)
                            .then(
                                if (coverModel != null) {
                                    Modifier.coverViewerClickable(cornerDp = 14.dp) { onCoverClick(coverModel) }
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverModel != null) {
                            AsyncImage(
                                model = coverModel,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_music_note),
                                contentDescription = null,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title.ifBlank { s5.unknownTitle },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = SonoraTextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (artist.isNotBlank()) {
                            Text(
                                text = artist,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (onArtistClick != null) SonoraPrimary else SonoraTextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(if (onArtistClick != null) Modifier.clickable(onClick = onArtistClick) else Modifier)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        if (album.isNotBlank()) {
                            Text(
                                text = album,
                                fontSize = 13.sp,
                                color = if (onAlbumClick != null) SonoraTextSecondary else SonoraTextMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(if (onAlbumClick != null) Modifier.clickable(onClick = onAlbumClick) else Modifier)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SongActionChip(
                            iconRes = R.drawable.ic_sonora_play,
                            label = strings.playAll,
                            accent = true,
                            onClick = onPlay,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SongActionChip(
                                iconRes = R.drawable.ic_sonora_next,
                                label = strings.playNextAction,
                                onClick = onPlayNext,
                                modifier = Modifier.weight(1f),
                            )
                            SongActionChip(
                                iconRes = R.drawable.ic_sonora_queue,
                                label = strings.addToQueueAction,
                                onClick = onAddToQueue,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item(key = "audio_info") {
                val info = fileInfo
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = s5.audioInfoSection,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SonoraTextPrimary,
                        )
                        if (loadingInfo) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = SonoraPrimary,
                            )
                        } else {
                            if (remoteTrack != null) {
                                SongInfoRow(
                                    label = s5.fieldProvider,
                                    value = MusicProviderOption.fromSlug(remoteTrack.provider).displayName,
                                )
                            }
                            if (info != null) {
                                SongInfoRow(s5.fieldFormat, info.format)
                                info.bitrateKbps?.let { SongInfoRow(s5.fieldBitrate, "$it kbps") }
                                info.sampleRateHz?.let { sr ->
                                    val khz = String.format(Locale.US, "%.1f kHz", sr.toDouble() / 1000.0)
                                    SongInfoRow(s5.fieldSampleRate, khz)
                                }
                                info.bitDepth?.let { SongInfoRow(s5.fieldBitDepth, "$it-bit") }
                                info.channels?.let { ch ->
                                    val chLabel = when (ch.toInt()) {
                                        1 -> s5.channelMono
                                        2 -> s5.channelStereo
                                        else -> s5.channelsCount(ch.toInt())
                                    }
                                    SongInfoRow(s5.fieldChannels, chLabel)
                                }
                            }
                            if (durationMs > 0L) {
                                SongInfoRow(s5.fieldDuration, formatTrackDuration(durationMs))
                            }
                            localTrack?.filePath?.takeIf { it.isNotBlank() }?.let { path ->
                                val fileName = File(path).name.ifBlank { path }
                                SongInfoRow(s5.fieldFilePath, fileName)
                            }
                        }
                    }
                }
            }

            val tags = fileInfo?.tags
            if (tags != null) {
                val creditRows = buildList<Pair<String, String>> {
                    tags.albumArtists.joinToString(", ").takeIf { it.isNotBlank() }?.let { add(s5.fieldAlbumArtist to it) }
                    tags.year.takeIf { it.isNotBlank() }?.let { add(s4.tagsYear to it) }
                    tags.genre.takeIf { it.isNotBlank() }?.let { add(s4.tagsGenre to it) }
                    val td = buildString {
                        if (tags.trackNumber.isNotBlank()) {
                            append(tags.trackNumber)
                            if (tags.trackTotal.isNotBlank()) append("/${tags.trackTotal}")
                        }
                        if (tags.discNumber.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("D${tags.discNumber}")
                            if (tags.discTotal.isNotBlank()) append("/${tags.discTotal}")
                        }
                    }
                    if (td.isNotEmpty()) add(s5.fieldTrackDisc to td)
                    tags.composer.takeIf { it.isNotBlank() }?.let { add(s5.fieldComposer to it) }
                    tags.publisher.takeIf { it.isNotBlank() }?.let { add(s5.fieldPublisher to it) }
                    tags.isrc.takeIf { it.isNotBlank() }?.let { add(s5.fieldIsrc to it) }
                    tags.comment.takeIf { it.isNotBlank() }?.let { add(s4.tagsComment to it) }
                }
                if (creditRows.isNotEmpty()) {
                    item(key = "credits_info") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SonoraSurface,
                            border = BorderStroke(1.dp, SonoraBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = s5.creditsSection,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary,
                                )
                                creditRows.forEach { (k, v) -> SongInfoRow(k, v) }
                            }
                        }
                    }
                }
            }

            if (lyricsEnabled) {
                item(key = "lyrics_preview") {
                    val plainLyrics = remember(lyricsData) {
                        lyricsData?.lines
                            ?.map { it.text.trim() }
                            ?.filter { it.isNotEmpty() }
                            ?.joinToString("\n")
                            .orEmpty()
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = s5.lyricsSection,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary,
                                )
                                if (plainLyrics.isNotEmpty()) {
                                    Text(
                                        text = s5.copyLyrics,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SonoraPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText(title, plainLyrics))
                                                Toast.makeText(context, s5.lyricsCopied, Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            when {
                                loadingLyrics -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = SonoraPrimary,
                                    )
                                }
                                lyricsData?.isInstrumental == true && plainLyrics.isEmpty() -> {
                                    Text(
                                        text = s3.lyricsInstrumental,
                                        fontSize = 13.sp,
                                        color = SonoraTextSecondary,
                                    )
                                }
                                plainLyrics.isEmpty() -> {
                                    Text(
                                        text = s5.noLyricsAvailable,
                                        fontSize = 13.sp,
                                        color = SonoraTextMuted,
                                    )
                                }
                                else -> {
                                    Text(
                                        text = plainLyrics,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp,
                                        color = SonoraTextSecondary,
                                    )
                                    val creditName = lyricsData?.creditName?.takeIf { it.isNotBlank() }
                                    val creditUrl = lyricsData?.creditUrl?.takeIf { it.isNotBlank() }
                                    if (creditName != null) {
                                        Text(
                                            text = creditName,
                                            fontSize = 11.sp,
                                            color = if (creditUrl != null) SonoraPrimary else SonoraTextMuted,
                                            modifier = if (creditUrl != null) {
                                                Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .clickable {
                                                        runCatching {
                                                            if (creditUrl.startsWith("https://", ignoreCase = true) || creditUrl.startsWith("http://", ignoreCase = true)) {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(creditUrl)))
                                                            }
                                                        }
                                                    }
                                                    .padding(vertical = 2.dp)
                                            } else {
                                                Modifier
                                            },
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
}

@Composable
private fun SongActionChip(
    iconRes: Int,
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (accent) SonoraPrimary else SonoraSurface,
        border = if (accent) null else BorderStroke(1.dp, SonoraBorder),
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (accent) SonoraOnPrimary else SonoraTextPrimary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (accent) SonoraOnPrimary else SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SongInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = SonoraTextMuted,
            modifier = Modifier.width(106.dp),
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = SonoraTextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatTrackDuration(ms: Long): String {
    val totalSecs = (ms / 1_000L).coerceAtLeast(0L)
    val mins = totalSecs / 60L
    val secs = totalSecs % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

@Composable
internal fun MultiSelectActionBar(
    selectedCount: Int,
    allSelected: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_close),
                        contentDescription = s5.closeAction,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = s5.selectedCount(selectedCount),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (!allSelected) {
                    Text(
                        text = s5.selectAll,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onSelectAll)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BatchBarButton(
                    iconRes = R.drawable.ic_sonora_next,
                    label = strings.playNextAction,
                    onClick = onPlayNext,
                    modifier = Modifier.weight(1f),
                )
                BatchBarButton(
                    iconRes = R.drawable.ic_sonora_queue,
                    label = strings.addToQueueAction,
                    onClick = onAddToQueue,
                    modifier = Modifier.weight(1f),
                )
                if (onAddToPlaylist != null) {
                    BatchBarButton(
                        iconRes = R.drawable.ic_sonora_playlists,
                        label = s5.addToPlaylistBatch,
                        onClick = onAddToPlaylist,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onRemoveFromPlaylist != null) {
                    BatchBarButton(
                        iconRes = R.drawable.ic_sonora_trash,
                        label = s5.removeFromPlaylistBatch,
                        danger = true,
                        onClick = onRemoveFromPlaylist,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchBarButton(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val tint = if (danger) Color(0xFFF87171) else SonoraTextPrimary
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SonoraSurface,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun BatchAddToPlaylistDialog(
    playlists: List<PlaylistRecord>,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onSelectPlaylist: (PlaylistRecord) -> Unit,
    onCreateNewClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    SonoraModalDialog(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        title = {
            Text(
                text = "${s5.addToPlaylistBatch} (${s5.selectedCount(selectedCount)})",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "create_new") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCreateNewClick)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_plus),
                            contentDescription = null,
                            tint = SonoraPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = strings.newPlaylist,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraPrimary,
                        )
                    }
                }
                items(playlists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectPlaylist(pl) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_playlists),
                            contentDescription = null,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = pl.name,
                            fontSize = 14.sp,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = pl.trackIds.size.toString(),
                            fontSize = 12.sp,
                            color = SonoraTextMuted,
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
                    Text(strings.cancelAction, color = SonoraTextSecondary)
                }
            }
        },
    )
}
