package io.github.pzwt4cc.sonora_android

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.checkStorage
import uniffi.sonora_ffi.coreVersion

// Exact neutral palette from crates/ui/src/theme.rs (Theme::dark).
internal val SonoraBg = Color(0xFF0B0B0B)
internal val SonoraPopover = Color(0xFF141414)
internal val SonoraSurface = Color(0xFF171717)
internal val SonoraMuted = Color(0xFF262626)
internal val SonoraBorder = Color.White.copy(alpha = 0.09f)
internal val SonoraRowDivider = Color(0xB3262626)
internal val SonoraTextPrimary = Color(0xFFFAFAFA)
internal val SonoraTextSecondary = Color(0xFF919191)
internal val SonoraTextMuted = Color(0xFF8A8A8A)
internal val SonoraOnPrimary = Color(0xFF171717)
internal val SonoraProgressBar = Color(0xFFF5F5F5)

private val SonoraDarkScheme = darkColorScheme(
    background = SonoraBg,
    surface = SonoraPopover,
    surfaceVariant = SonoraSurface,
    primary = SonoraTextPrimary,
    onPrimary = SonoraOnPrimary,
    onBackground = SonoraTextPrimary,
    onSurface = SonoraTextPrimary,
    onSurfaceVariant = SonoraTextSecondary,
    outline = SonoraBorder,
)

internal fun vectorIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

internal val PlayIcon: ImageVector by lazy {
    vectorIcon("Play") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(8f, 5f)
            verticalLineTo(19f)
            lineTo(19f, 12f)
            close()
        }
    }
}

internal val PauseIcon: ImageVector by lazy {
    vectorIcon("Pause") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(7f, 5f)
            horizontalLineTo(10.5f)
            verticalLineTo(19f)
            horizontalLineTo(7f)
            close()
            moveTo(13.5f, 5f)
            horizontalLineTo(17f)
            verticalLineTo(19f)
            horizontalLineTo(13.5f)
            close()
        }
    }
}

internal val SkipNextIcon: ImageVector by lazy {
    vectorIcon("SkipNext") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(6f, 18f)
            lineTo(14.5f, 12f)
            lineTo(6f, 6f)
            close()
            moveTo(16f, 6f)
            horizontalLineTo(18f)
            verticalLineTo(18f)
            horizontalLineTo(16f)
            close()
        }
    }
}

internal val MusicNoteIcon: ImageVector by lazy {
    vectorIcon("MusicNote") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(12f, 3f)
            verticalLineTo(13.55f)
            curveTo(11.41f, 13.21f, 10.73f, 13f, 10f, 13f)
            curveTo(7.79f, 13f, 6f, 14.79f, 6f, 17f)
            reflectiveCurveTo(7.79f, 21f, 10f, 21f)
            reflectiveCurveTo(14f, 19.21f, 14f, 17f)
            verticalLineTo(7f)
            horizontalLineTo(18f)
            verticalLineTo(3f)
            close()
        }
    }
}

internal val SettingsIcon: ImageVector by lazy {
    vectorIcon("Settings") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(19.14f, 12.94f)
            curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
            reflectiveCurveTo(19.18f, 11.36f, 19.14f, 11.06f)
            lineTo(21.16f, 9.48f)
            curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f)
            lineTo(19.36f, 5.55f)
            curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f)
            lineTo(16.38f, 6.29f)
            curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f)
            lineTo(14.4f, 2.81f)
            curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f)
            horizontalLineTo(10.08f)
            curveTo(9.84f, 2.4f, 9.64f, 2.57f, 9.6f, 2.81f)
            lineTo(9.24f, 5.35f)
            curveTo(8.65f, 5.59f, 8.12f, 5.92f, 7.62f, 6.29f)
            lineTo(5.23f, 5.33f)
            curveTo(5.01f, 5.25f, 4.76f, 5.33f, 4.64f, 5.55f)
            lineTo(2.72f, 8.87f)
            curveTo(2.61f, 9.08f, 2.66f, 9.34f, 2.84f, 9.48f)
            lineTo(4.86f, 11.06f)
            curveTo(4.82f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
            reflectiveCurveTo(4.82f, 12.64f, 4.86f, 12.94f)
            lineTo(2.84f, 14.52f)
            curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
            lineTo(4.64f, 18.45f)
            curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
            lineTo(7.62f, 17.71f)
            curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
            lineTo(9.6f, 21.19f)
            curveTo(9.64f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
            horizontalLineTo(13.92f)
            curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.4f, 21.19f)
            lineTo(14.76f, 18.65f)
            curveTo(15.35f, 18.41f, 15.88f, 18.09f, 16.38f, 17.71f)
            lineTo(18.77f, 18.67f)
            curveTo(18.99f, 18.75f, 19.24f, 18.67f, 19.36f, 18.45f)
            lineTo(21.28f, 15.13f)
            curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.16f, 14.52f)
            close()
            moveTo(12f, 15.6f)
            curveTo(10.01f, 15.6f, 8.4f, 13.99f, 8.4f, 12f)
            reflectiveCurveTo(10.01f, 8.4f, 12f, 8.4f)
            reflectiveCurveTo(15.6f, 10.01f, 15.6f, 12f)
            reflectiveCurveTo(13.99f, 15.6f, 12f, 15.6f)
            close()
        }
    }
}

private val SearchIcon: ImageVector by lazy {
    vectorIcon("Search") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(15.5f, 14f)
            horizontalLineTo(14.71f)
            lineTo(14.43f, 13.73f)
            curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
            curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
            reflectiveCurveTo(3f, 5.91f, 3f, 9.5f)
            reflectiveCurveTo(5.91f, 16f, 9.5f, 16f)
            curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
            lineTo(14f, 14.71f)
            verticalLineTo(15.5f)
            lineTo(19f, 20.49f)
            lineTo(20.49f, 19f)
            close()
            moveTo(9.5f, 14f)
            curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
            reflectiveCurveTo(7.01f, 5f, 9.5f, 5f)
            reflectiveCurveTo(14f, 7.01f, 14f, 9.5f)
            reflectiveCurveTo(11.99f, 14f, 9.5f, 14f)
            close()
        }
    }
}

private val CloseIcon: ImageVector by lazy {
    vectorIcon("Close") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(19f, 6.41f)
            lineTo(17.59f, 5f)
            lineTo(12f, 10.59f)
            lineTo(6.41f, 5f)
            lineTo(5f, 6.41f)
            lineTo(10.59f, 12f)
            lineTo(5f, 17.59f)
            lineTo(6.41f, 19f)
            lineTo(12f, 13.41f)
            lineTo(17.59f, 19f)
            lineTo(19f, 17.59f)
            lineTo(13.41f, 12f)
            close()
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            MaterialTheme(colorScheme = SonoraDarkScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SonoraLibraryScreen()
                }
            }
        }
    }
}

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

private fun LocalTrack.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(contentUri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(albumArtUri)
                .build(),
        )
        .build()

private fun MediaItem.toNowPlaying(): NowPlayingState =
    NowPlayingState(
        mediaId = mediaId,
        title = mediaMetadata.title?.toString().orEmpty().ifBlank { "Unknown Title" },
        artist = mediaMetadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
        album = mediaMetadata.albumTitle?.toString().orEmpty(),
        artworkUri = mediaMetadata.artworkUri,
    )

internal fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
private fun SonoraLibraryScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataDir = remember(context) { context.filesDir.absolutePath }
    val permission = remember { audioPermission() }

    var settings by remember { mutableStateOf(SonoraPrefs.load(context)) }
    var version by remember { mutableStateOf("Loading...") }
    var storageStatus by remember { mutableStateOf("Checking...") }
    var showSettings by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var tracks by remember { mutableStateOf<List<LocalTrack>>(emptyList()) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var nowPlaying by remember { mutableStateOf<NowPlayingState?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }

    val visibleTracks = remember(tracks, settings.hideShortTracks) {
        if (settings.hideShortTracks) {
            tracks.filter { it.durationMs >= 30_000L }
        } else {
            tracks
        }
    }

    val filteredTracks = remember(visibleTracks, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            visibleTracks
        } else {
            visibleTracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasAudioPermission) {
            permissionLauncher.launch(permission)
        }
    }

    LaunchedEffect(dataDir) {
        val (ver, storage) = withContext(Dispatchers.IO) {
            val v = runCatching { coreVersion() }.getOrElse { "FFI error: ${it.message}" }
            val s = runCatching { checkStorage(dataDir) }.getOrElse { "FFI error: ${it.message}" }
            v to s
        }
        version = ver
        storageStatus = storage
    }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) {
            tracks = withContext(Dispatchers.IO) {
                LocalMusicScanner.scan(context.contentResolver)
            }
        }
    }

    DisposableEffect(context, controller, settings.pauseOnNoisy) {
        if (!settings.pauseOnNoisy) {
            return@DisposableEffect onDispose {}
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    controller?.pause()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var attachedController: MediaController? = null

        fun syncPlaybackState(mc: MediaController) {
            isPlaying = mc.isPlaying
            nowPlaying = mc.currentMediaItem?.toNowPlaying()
            positionMs = mc.currentPosition.coerceAtLeast(0L)
            durationMs = mc.duration.takeIf { it > 0L } ?: 0L
            shuffleEnabled = mc.shuffleModeEnabled
            repeatMode = mc.repeatMode
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                attachedController?.let { mc ->
                    positionMs = mc.currentPosition.coerceAtLeast(0L)
                    durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                attachedController?.let { mc ->
                    durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                    positionMs = mc.currentPosition.coerceAtLeast(0L)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                nowPlaying = mediaItem?.toNowPlaying()
                attachedController?.let { mc ->
                    positionMs = mc.currentPosition.coerceAtLeast(0L)
                    durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                positionMs = newPosition.positionMs.coerceAtLeast(0L)
            }

            override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                shuffleEnabled = enabled
            }

            override fun onRepeatModeChanged(mode: Int) {
                repeatMode = mode
            }
        }

        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mediaController ->
                    attachedController = mediaController
                    controller = mediaController
                    syncPlaybackState(mediaController)
                    mediaController.addListener(listener)
                }
            },
            ContextCompat.getMainExecutor(context),
        )

        onDispose {
            attachedController?.removeListener(listener)
            controller = null
            MediaController.releaseFuture(future)
        }
    }

    LaunchedEffect(controller, isPlaying) {
        val mc = controller ?: return@LaunchedEffect
        positionMs = mc.currentPosition.coerceAtLeast(0L)
        durationMs = mc.duration.takeIf { it > 0L } ?: 0L
        while (isPlaying) {
            delay(250L)
            positionMs = mc.currentPosition.coerceAtLeast(0L)
            durationMs = mc.duration.takeIf { it > 0L } ?: 0L
        }
    }

    LaunchedEffect(nowPlaying) {
        if (nowPlaying == null) {
            showNowPlaying = false
        }
    }

    fun playTrack(track: LocalTrack) {
        val mediaController = controller ?: return
        val index = visibleTracks.indexOfFirst { it.id == track.id }
        if (index < 0) return
        val items = visibleTracks.map { it.toMediaItem() }
        mediaController.setMediaItems(items, index, 0L)
        mediaController.prepare()
        mediaController.play()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LibraryTopBar(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    trackCount = visibleTracks.size,
                    hasPermission = hasAudioPermission,
                    onSettingsClick = { showSettings = true },
                )

                HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

                if (!hasAudioPermission) {
                    PermissionCard(
                        onGrantClick = { permissionLauncher.launch(permission) },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                } else if (filteredTracks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = if (nowPlaying != null) 96.dp else 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (visibleTracks.isEmpty()) "No local audio files found" else "No matching tracks",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonoraTextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            bottom = if (nowPlaying != null) 96.dp else 20.dp,
                        ),
                    ) {
                        itemsIndexed(filteredTracks, key = { _, track -> track.id }) { index, track ->
                            val isCurrent = nowPlaying?.mediaId == track.id.toString()
                            TrackRow(
                                index = index + 1,
                                track = track,
                                showIndex = settings.showTrackNumbers,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                onClick = { playTrack(track) },
                            )
                            if (index < filteredTracks.lastIndex) {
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

            AnimatedVisibility(
                visible = nowPlaying != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                nowPlaying?.let { current ->
                    val progress = if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    MiniPlayer(
                        state = current,
                        isPlaying = isPlaying,
                        progress = progress,
                        onOpenNowPlaying = { showNowPlaying = true },
                        onTogglePlayPause = {
                            val mc = controller ?: return@MiniPlayer
                            if (mc.isPlaying) mc.pause() else mc.play()
                        },
                        onNext = { controller?.seekToNextMediaItem() },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showSettings,
            enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
        ) {
            SettingsScreen(
                settings = settings,
                onSettingsChange = { updated ->
                    settings = updated
                    SonoraPrefs.save(context, updated)
                },
                trackCount = visibleTracks.size,
                coreVersion = version,
                storageStatus = storageStatus,
                onRescanLibrary = {
                    if (hasAudioPermission) {
                        scope.launch {
                            tracks = withContext(Dispatchers.IO) {
                                LocalMusicScanner.scan(context.contentResolver)
                            }
                        }
                    } else {
                        permissionLauncher.launch(permission)
                    }
                },
                onBack = { showSettings = false },
            )
        }

        AnimatedVisibility(
            visible = showNowPlaying && nowPlaying != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            nowPlaying?.let { current ->
                NowPlayingScreen(
                    state = current,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    ambientBackdrop = settings.ambientBackdrop,
                    dynamicAccent = settings.dynamicAccent,
                    showTimeLeft = settings.showTimeLeft,
                    keepScreenOn = settings.keepScreenOn,
                    onDismiss = { showNowPlaying = false },
                    onTogglePlayPause = {
                        val mc = controller ?: return@NowPlayingScreen
                        if (mc.isPlaying) mc.pause() else mc.play()
                    },
                    onPrevious = { controller?.seekToPreviousMediaItem() },
                    onNext = { controller?.seekToNextMediaItem() },
                    onSeekTo = { targetMs ->
                        controller?.seekTo(targetMs)
                        positionMs = targetMs
                    },
                    onToggleShuffle = {
                        val mc = controller ?: return@NowPlayingScreen
                        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
                    },
                    onCycleRepeat = {
                        val mc = controller ?: return@NowPlayingScreen
                        mc.repeatMode = when (mc.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun LibraryTopBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    trackCount: Int,
    hasPermission: Boolean,
    onSettingsClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Sonora",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                    color = SonoraTextPrimary,
                )
                if (hasPermission) {
                    Text(
                        text = "$trackCount",
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = SonoraTextMuted,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }

            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = SettingsIcon,
                    contentDescription = "Settings",
                    tint = SonoraTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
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
                    imageVector = SearchIcon,
                    contentDescription = null,
                    tint = SonoraTextMuted,
                    modifier = Modifier.size(16.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Filter tracks or artists",
                            fontSize = 13.sp,
                            color = SonoraTextMuted,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = SonoraTextPrimary,
                            fontSize = 13.sp,
                        ),
                        cursorBrush = SolidColor(SonoraTextPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = CloseIcon,
                            contentDescription = "Clear search",
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    index: Int,
    track: LocalTrack,
    showIndex: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) SonoraSurface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showIndex) {
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier.width(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(SonoraTextPrimary),
                    )
                }
            } else {
                Text(
                    text = "$index",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (isCurrent) SonoraTextPrimary else SonoraTextMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .width(24.dp)
                        .padding(end = 6.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        } else if (isCurrent && isPlaying) {
            Box(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(SonoraTextPrimary),
            )
        }

        AlbumArt(
            uri = track.albumArtUri,
            modifier = Modifier.size(40.dp),
            cornerRadius = 6.dp,
            iconSize = 18.dp,
            isActive = isCurrent,
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                fontSize = 14.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = SonoraTextPrimary,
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

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = formatDuration(track.durationMs),
            style = TextStyle(
                fontSize = 12.sp,
                fontFeatureSettings = "tnum",
            ),
            color = if (isCurrent) SonoraTextPrimary else SonoraTextMuted,
        )
    }
}

@Composable
private fun MiniPlayer(
    state: NowPlayingState,
    isPlaying: Boolean,
    progress: Float,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        shadowElevation = 14.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Slim progress line inspired by Sonora floating bar timeline.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(SonoraProgressBar),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNowPlaying)
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(
                    uri = state.artworkUri,
                    modifier = Modifier.size(40.dp),
                    cornerRadius = 6.dp,
                    iconSize = 18.dp,
                    isActive = false,
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = state.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.artist,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) PauseIcon else PlayIcon,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = SkipNextIcon,
                        contentDescription = "Next track",
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AlbumArt(
    uri: Uri?,
    modifier: Modifier,
    cornerRadius: Dp,
    iconSize: Dp,
    isActive: Boolean,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(SonoraMuted),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MusicNoteIcon,
            contentDescription = null,
            tint = if (isActive) SonoraTextPrimary.copy(alpha = 0.7f) else SonoraTextMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(iconSize),
        )
        if (uri != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(uri)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PermissionCard(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Audio access needed",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                )
                Text(
                    text = "Grant permission to scan your local music library",
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            OutlinedButton(
                onClick = onGrantClick,
                border = BorderStroke(1.dp, SonoraBorder),
            ) {
                Text("Grant", color = SonoraTextPrimary)
            }
        }
    }
}
