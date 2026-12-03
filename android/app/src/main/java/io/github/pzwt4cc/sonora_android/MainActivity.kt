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
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.SonoraException
import uniffi.sonora_ffi.StreamInfo
import uniffi.sonora_ffi.addTrackToPlaylist
import uniffi.sonora_ffi.checkStorage
import uniffi.sonora_ffi.coreVersion
import uniffi.sonora_ffi.createPlaylist
import uniffi.sonora_ffi.deletePlaylist
import uniffi.sonora_ffi.fetchProviderLibrary
import uniffi.sonora_ffi.fetchProviderPlaylists
import uniffi.sonora_ffi.fetchUpNextTracks
import uniffi.sonora_ffi.getPlaylists
import uniffi.sonora_ffi.getSignedInProviders
import uniffi.sonora_ffi.removeTrackFromPlaylist
import uniffi.sonora_ffi.resolveTrackStream
import uniffi.sonora_ffi.searchProviderTracks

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

internal data class RecentlyPlayedCardItem(
    val key: String,
    val id: String,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
)

private fun hasValidatedInternet(cm: ConnectivityManager?): Boolean {
    cm ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

@Composable
private fun rememberIsNetworkOnline(context: Context): Boolean {
    val cm = remember(context) {
        context.getSystemService(ConnectivityManager::class.java)
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var online by remember(cm) { mutableStateOf(hasValidatedInternet(cm)) }
    DisposableEffect(cm) {
        if (cm == null) return@DisposableEffect onDispose {}
        val syncState = { mainHandler.post { online = hasValidatedInternet(cm) } }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                syncState()
            }

            override fun onLost(network: Network) {
                syncState()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                syncState()
            }

            override fun onUnavailable() {
                mainHandler.post { online = false }
            }
        }
        val registered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.isSuccess
        onDispose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
    return online
}

internal fun formatSonoraError(err: Throwable, strings: AppStrings): String = when (err) {
    is SonoraException.AuthExpired -> strings.remoteAuthExpired
    is SonoraException.Network -> err.reason
    is SonoraException.Parse -> err.reason
    is SonoraException.NotSignedIn -> strings.providerSignedOutStatus
    is SonoraException.UnsupportedProvider -> err.provider
    else -> err.message ?: err.javaClass.simpleName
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
    var signedInProviders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSettings by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var mainSection by remember { mutableStateOf(MainSection.Home) }
    var selectedTab by remember { mutableStateOf(LibraryTab.Tracks) }
    var activeDetail by remember { mutableStateOf<LibraryDetail?>(null) }
    var playlists by remember { mutableStateOf<List<PlaylistRecord>>(emptyList()) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackForPlaylistDialog by remember { mutableStateOf<LocalTrack?>(null) }
    var pendingTrackForNewPlaylist by remember { mutableStateOf<LocalTrack?>(null) }

    var remoteLibraryTracks by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var remotePlaylists by remember { mutableStateOf<List<RemotePlaylist>>(emptyList()) }
    var playedRemoteCache by remember { mutableStateOf<Map<String, RemoteTrack>>(emptyMap()) }
    var remoteSearchResults by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var remoteLoading by remember { mutableStateOf(false) }
    var remotePlaylistsLoading by remember { mutableStateOf(false) }
    var remoteSearching by remember { mutableStateOf(false) }
    var remoteError by remember { mutableStateOf<String?>(null) }
    var remoteRefreshNonce by remember { mutableIntStateOf(0) }
    var remoteSearchNonce by remember { mutableIntStateOf(0) }
    var localRefreshNonce by remember { mutableIntStateOf(0) }
    var isLocalRefreshing by remember { mutableStateOf(false) }
    var resolvingRemoteTrackId by remember { mutableStateOf<String?>(null) }
    var remotePlayJob by remember { mutableStateOf<Job?>(null) }
    var activeRemoteQueue by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var remoteBaseQueue by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var activeRemoteIndex by remember { mutableIntStateOf(-1) }
    var remoteShuffleEnabled by remember { mutableStateOf(false) }
    var remoteEndedNonce by remember { mutableIntStateOf(0) }
    var upNextSeedId by remember { mutableStateOf<String?>(null) }
    var upNextTracks by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var upNextLoading by remember { mutableStateOf(false) }
    var remoteTrackForMenu by remember { mutableStateOf<RemoteTrack?>(null) }
    var localQueueVersion by remember { mutableIntStateOf(0) }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var tracks by remember { mutableStateOf<List<LocalTrack>>(emptyList()) }
    var playHistory by remember { mutableStateOf(PlayHistoryStore.load(context)) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var nowPlaying by remember { mutableStateOf<NowPlayingState?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }

    val effectiveLanguage = remember(settings.appLanguage) {
        AppLanguage.resolveEffective(settings.appLanguage)
    }
    val strings = remember(effectiveLanguage) {
        stringsForLanguage(effectiveLanguage)
    }

    val isNetworkOnline = rememberIsNetworkOnline(context)
    val activeProvider = remember(settings.musicProvider) {
        MusicProviderOption.fromSlug(settings.musicProvider)
    }
    val isOnlineAuthorized = activeProvider != MusicProviderOption.Offline &&
        activeProvider.slug in signedInProviders
    val showingOnlineLibrary = isOnlineAuthorized && isNetworkOnline

    val visibleTracks = remember(tracks, settings.hideShortTracks) {
        if (settings.hideShortTracks) {
            tracks.filter { it.durationMs >= 30_000L }
        } else {
            tracks
        }
    }

    val trackByUri = remember(visibleTracks) {
        visibleTracks.associateBy { it.contentUri.toString() }
    }
    val trackById = remember(visibleTracks) {
        visibleTracks.associateBy { it.id.toString() }
    }
    val recentTracks = remember(playHistory, trackByUri, trackById) {
        playHistory.mapNotNull { entry ->
            if (entry.uri.startsWith("remote:")) {
                null
            } else {
                trackByUri[entry.uri] ?: trackById[entry.id]
            }
        }
    }
    val remoteTrackByKey = remember(remoteLibraryTracks, playedRemoteCache) {
        buildMap {
            putAll(playedRemoteCache)
            remoteLibraryTracks.forEach { put("remote:${it.provider}:${it.id}", it) }
        }
    }
    val recentRemoteTracks = remember(playHistory, remoteTrackByKey) {
        playHistory.mapNotNull { remoteTrackByKey[it.uri] }
    }
    val albums = remember(visibleTracks) { buildAlbums(visibleTracks) }
    val artists = remember(visibleTracks) { buildArtists(visibleTracks) }

    val filteredTracks = remember(visibleTracks, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            visibleTracks
        } else {
            visibleTracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
        }
    }
    val filteredAlbums = remember(albums, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            albums
        } else {
            albums.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true)
            }
        }
    }
    val filteredArtists = remember(artists, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            artists
        } else {
            artists.filter { it.name.contains(query, ignoreCase = true) }
        }
    }
    val filteredPlaylists = remember(playlists, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            playlists
        } else {
            playlists.filter { it.name.contains(query, ignoreCase = true) }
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
        val loaded = withContext(Dispatchers.IO) {
            val v = runCatching { coreVersion() }.getOrElse { "FFI error: ${it.message}" }
            val s = runCatching { checkStorage(dataDir) }.getOrElse { "FFI error: ${it.message}" }
            val pl = runCatching { getPlaylists(dataDir) }.getOrDefault(emptyList())
            val signed = runCatching {
                getSignedInProviders(dataDir).mapTo(HashSet()) { it.provider }
            }.getOrDefault(emptySet())
            listOf(v, s, pl, signed)
        }
        version = loaded[0] as String
        storageStatus = loaded[1] as String
        @Suppress("UNCHECKED_CAST")
        playlists = loaded[2] as List<PlaylistRecord>
        @Suppress("UNCHECKED_CAST")
        signedInProviders = loaded[3] as Set<String>
    }

    LaunchedEffect(activeProvider.slug, isOnlineAuthorized) {
        remoteLibraryTracks = emptyList()
        remotePlaylists = emptyList()
        remoteSearchResults = emptyList()
        remoteError = null
        if (!isOnlineAuthorized) {
            remoteLoading = false
            remotePlaylistsLoading = false
            remoteSearching = false
        }
    }

    LaunchedEffect(showingOnlineLibrary) {
        searchQuery = ""
        searchExpanded = false
        if (showingOnlineLibrary) {
            activeDetail = null
        } else {
            remoteLoading = false
            remotePlaylistsLoading = false
            remoteSearching = false
        }
    }

    LaunchedEffect(dataDir, activeProvider.slug, showingOnlineLibrary, remoteRefreshNonce) {
        if (!showingOnlineLibrary) return@LaunchedEffect
        remoteLoading = true
        remotePlaylistsLoading = true
        remoteError = null
        val (libResult, playlistsResult) = withContext(Dispatchers.IO) {
            val libDeferred = async {
                runCatching { fetchProviderLibrary(dataDir, activeProvider.slug) }
            }
            val playlistsDeferred = async {
                runCatching { fetchProviderPlaylists(dataDir, activeProvider.slug) }
            }
            libDeferred.await() to playlistsDeferred.await()
        }
        libResult.onSuccess { fetched ->
            remoteLibraryTracks = fetched
        }.onFailure { err ->
            val msg = formatSonoraError(err, strings)
            remoteError = msg
            if (remoteLibraryTracks.isNotEmpty()) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
        playlistsResult.onSuccess { fetchedPlaylists ->
            remotePlaylists = fetchedPlaylists
        }
        remoteLoading = false
        remotePlaylistsLoading = false
    }

    LaunchedEffect(
        dataDir,
        activeProvider.slug,
        showingOnlineLibrary,
        searchQuery,
        remoteSearchNonce,
    ) {
        if (!showingOnlineLibrary) {
            remoteSearching = false
            return@LaunchedEffect
        }
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            remoteSearchResults = emptyList()
            remoteSearching = false
            return@LaunchedEffect
        }
        delay(400L)
        remoteSearching = true
        remoteError = null
        val result = withContext(Dispatchers.IO) {
            runCatching { searchProviderTracks(dataDir, activeProvider.slug, trimmed) }
        }
        result.onSuccess { fetched ->
            remoteSearchResults = fetched
        }.onFailure { err ->
            val msg = formatSonoraError(err, strings)
            remoteError = msg
            if (remoteSearchResults.isNotEmpty()) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
        remoteSearching = false
    }

    LaunchedEffect(hasAudioPermission, localRefreshNonce) {
        if (hasAudioPermission) {
            isLocalRefreshing = true
            tracks = withContext(Dispatchers.IO) {
                LocalMusicScanner.scan(context.contentResolver)
            }
            isLocalRefreshing = false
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
            localQueueVersion++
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
                if (playbackState == Player.STATE_ENDED) {
                    remoteEndedNonce++
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                localQueueVersion++
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                nowPlaying = mediaItem?.toNowPlaying()
                localQueueVersion++
                if (mediaItem != null) {
                    val rawUri = mediaItem.localConfiguration?.uri?.toString().orEmpty()
                    if (rawUri.startsWith("content://") || rawUri.startsWith("file://")) {
                        playHistory = PlayHistoryStore.record(
                            context = context,
                            id = mediaItem.mediaId,
                            uri = rawUri,
                        )
                    }
                }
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

            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(
                    context,
                    error.localizedMessage ?: "Playback failed",
                    Toast.LENGTH_SHORT,
                ).show()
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
            showQueue = false
        }
    }

    val activeRemoteTrack = activeRemoteQueue.getOrNull(activeRemoteIndex)
    LaunchedEffect(activeRemoteTrack?.id, activeRemoteTrack?.provider, showingOnlineLibrary, dataDir) {
        val current = activeRemoteTrack
        if (current == null || current.provider != "youtube" || !showingOnlineLibrary) {
            upNextLoading = false
            if (current == null) {
                upNextSeedId = null
                upNextTracks = emptyList()
            }
            return@LaunchedEffect
        }
        if (upNextSeedId == current.id && upNextTracks.isNotEmpty()) {
            return@LaunchedEffect
        }
        upNextLoading = true
        val fetched = withContext(Dispatchers.IO) {
            runCatching { fetchUpNextTracks(dataDir, current.provider, current.id) }
                .getOrDefault(emptyList())
        }
        if (activeRemoteQueue.getOrNull(activeRemoteIndex)?.id == current.id) {
            upNextSeedId = current.id
            upNextTracks = fetched
        }
        upNextLoading = false
    }

    fun playQueue(queue: List<LocalTrack>, startIndex: Int) {
        val mediaController = controller ?: return
        if (queue.isEmpty() || startIndex !in queue.indices) return
        remotePlayJob?.cancel()
        resolvingRemoteTrackId = null
        activeRemoteQueue = emptyList()
        remoteBaseQueue = emptyList()
        activeRemoteIndex = -1
        upNextSeedId = null
        upNextTracks = emptyList()
        val items = queue.map { it.toMediaItem() }
        mediaController.setMediaItems(items, startIndex, 0L)
        mediaController.prepare()
        mediaController.play()
        localQueueVersion++
    }

    fun playRemoteTrack(
        queue: List<RemoteTrack>,
        startIndex: Int,
        preserveBase: Boolean = false,
    ) {
        val mediaController = controller ?: return
        if (queue.isEmpty() || startIndex !in queue.indices) return
        val track = queue[startIndex]
        remotePlayJob?.cancel()
        if (!preserveBase) {
            remoteBaseQueue = queue
            if (remoteShuffleEnabled && queue.size > 2) {
                val head = queue.take(startIndex + 1)
                val tail = queue.drop(startIndex + 1).shuffled()
                activeRemoteQueue = head + tail
            } else {
                activeRemoteQueue = queue
            }
        } else {
            activeRemoteQueue = queue
        }
        activeRemoteIndex = startIndex
        resolvingRemoteTrackId = track.id
        lateinit var launched: Job
        launched = scope.launch {
            try {
                val streamInfo: StreamInfo = withContext(Dispatchers.IO) {
                    resolveTrackStream(track.id, track.provider)
                }
                PlaybackService.registerStreamHeaders(streamInfo.url, streamInfo.headers)
                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist.ifBlank { null })
                    .setAlbumTitle(track.album.ifBlank { null })
                    .apply {
                        track.artworkUrl
                            ?.takeIf { it.isNotBlank() }
                            ?.let { setArtworkUri(Uri.parse(it)) }
                    }
                    .build()
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(streamInfo.url)
                    .apply {
                        streamInfo.mimeType
                            ?.takeIf { it.isNotBlank() }
                            ?.let { setMimeType(it) }
                    }
                    .setMediaMetadata(metadata)
                    .build()
                mediaController.setMediaItem(item)
                mediaController.prepare()
                mediaController.play()
                val cacheKey = "remote:${track.provider}:${track.id}"
                playedRemoteCache = playedRemoteCache + (cacheKey to track)
                playHistory = PlayHistoryStore.record(
                    context = context,
                    id = track.id,
                    uri = cacheKey,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                Toast.makeText(
                    context,
                    formatSonoraError(err, strings),
                    Toast.LENGTH_SHORT,
                ).show()
            } finally {
                if (remotePlayJob === launched) {
                    resolvingRemoteTrackId = null
                }
            }
        }
        remotePlayJob = launched
    }

    fun skipNextTrack() {
        val mc = controller ?: return
        if (activeRemoteQueue.isEmpty()) {
            if (mc.hasNextMediaItem()) {
                mc.seekToNextMediaItem()
            } else if (mc.repeatMode == Player.REPEAT_MODE_ALL && mc.mediaItemCount > 0) {
                mc.seekToDefaultPosition(0)
            }
            return
        }
        val nextIdx = activeRemoteIndex + 1
        if (nextIdx in activeRemoteQueue.indices) {
            playRemoteTrack(activeRemoteQueue, nextIdx, preserveBase = true)
        } else if (repeatMode == Player.REPEAT_MODE_ALL && activeRemoteQueue.isNotEmpty()) {
            playRemoteTrack(activeRemoteQueue, 0, preserveBase = true)
        } else {
            val similar = upNextTracks.firstOrNull { sim ->
                activeRemoteQueue.none { it.id == sim.id }
            }
            if (similar != null) {
                val extended = activeRemoteQueue + similar
                remoteBaseQueue = remoteBaseQueue + similar
                playRemoteTrack(extended, extended.lastIndex, preserveBase = true)
            }
        }
    }

    fun skipPreviousTrack() {
        val mc = controller ?: return
        if (mc.currentPosition > 3_000L) {
            mc.seekTo(0L)
        } else if (activeRemoteQueue.isEmpty() && mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else if (activeRemoteQueue.isNotEmpty() && activeRemoteIndex - 1 in activeRemoteQueue.indices) {
            playRemoteTrack(activeRemoteQueue, activeRemoteIndex - 1, preserveBase = true)
        } else {
            mc.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        if (activeRemoteQueue.isNotEmpty() && activeRemoteIndex in activeRemoteQueue.indices) {
            val nextShuffle = !remoteShuffleEnabled
            remoteShuffleEnabled = nextShuffle
            val current = activeRemoteQueue[activeRemoteIndex]
            if (nextShuffle) {
                if (remoteBaseQueue.isEmpty()) {
                    remoteBaseQueue = activeRemoteQueue
                }
                val head = activeRemoteQueue.take(activeRemoteIndex + 1)
                val tail = activeRemoteQueue.drop(activeRemoteIndex + 1).shuffled()
                activeRemoteQueue = head + tail
            } else if (remoteBaseQueue.isNotEmpty()) {
                val currentPosInBase = remoteBaseQueue.indexOfFirst { it.id == current.id }
                if (currentPosInBase >= 0) {
                    activeRemoteQueue = remoteBaseQueue
                    activeRemoteIndex = currentPosInBase
                } else {
                    val remaining = remoteBaseQueue.filter { it.id != current.id }
                    activeRemoteQueue = listOf(current) + remaining
                    activeRemoteIndex = 0
                }
            }
        } else {
            mc.shuffleModeEnabled = !mc.shuffleModeEnabled
        }
    }

    fun cycleRepeat() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playNextLocal(track: LocalTrack) {
        val mc = controller ?: return
        if (activeRemoteQueue.isNotEmpty() || mc.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
            return
        }
        val insertIdx = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
        mc.addMediaItem(insertIdx, track.toMediaItem())
        localQueueVersion++
        Toast.makeText(context, strings.addedPlayNextToast(track.title), Toast.LENGTH_SHORT).show()
    }

    fun addToQueueLocal(track: LocalTrack) {
        val mc = controller ?: return
        if (activeRemoteQueue.isNotEmpty() || mc.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
            return
        }
        mc.addMediaItem(track.toMediaItem())
        localQueueVersion++
        Toast.makeText(context, strings.addedToQueueToast(track.title), Toast.LENGTH_SHORT).show()
    }

    fun playNextRemote(track: RemoteTrack) {
        if (activeRemoteQueue.isEmpty() || activeRemoteIndex !in activeRemoteQueue.indices) {
            playRemoteTrack(listOf(track), 0)
            return
        }
        val insertIdx = (activeRemoteIndex + 1).coerceIn(0, activeRemoteQueue.size)
        val updated = activeRemoteQueue.toMutableList().apply { add(insertIdx, track) }
        activeRemoteQueue = updated
        remoteBaseQueue = remoteBaseQueue + track
        Toast.makeText(context, strings.addedPlayNextToast(track.title), Toast.LENGTH_SHORT).show()
    }

    fun addToQueueRemote(track: RemoteTrack) {
        if (activeRemoteQueue.isEmpty() || activeRemoteIndex !in activeRemoteQueue.indices) {
            playRemoteTrack(listOf(track), 0)
            return
        }
        activeRemoteQueue = activeRemoteQueue + track
        remoteBaseQueue = remoteBaseQueue + track
        Toast.makeText(context, strings.addedToQueueToast(track.title), Toast.LENGTH_SHORT).show()
    }

    fun startRadioFromRemote(track: RemoteTrack) {
        playRemoteTrack(listOf(track), 0)
        scope.launch {
            val station = withContext(Dispatchers.IO) {
                runCatching { fetchUpNextTracks(dataDir, track.provider, track.id) }
                    .getOrDefault(emptyList())
            }
            if (station.isNotEmpty() && activeRemoteQueue.getOrNull(activeRemoteIndex)?.id == track.id) {
                val combined = listOf(track) + station.filter { it.id != track.id }
                remoteBaseQueue = combined
                activeRemoteQueue = if (remoteShuffleEnabled && combined.size > 2) {
                    listOf(track) + combined.drop(1).shuffled()
                } else {
                    combined
                }
                activeRemoteIndex = 0
                upNextSeedId = track.id
                upNextTracks = station
            }
        }
    }

    LaunchedEffect(remoteEndedNonce) {
        if (remoteEndedNonce == 0) return@LaunchedEffect
        val mc = controller ?: return@LaunchedEffect
        if (activeRemoteQueue.isNotEmpty()) {
            val nextIdx = activeRemoteIndex + 1
            if (nextIdx in activeRemoteQueue.indices) {
                playRemoteTrack(activeRemoteQueue, nextIdx, preserveBase = true)
            } else if (repeatMode == Player.REPEAT_MODE_ALL) {
                playRemoteTrack(activeRemoteQueue, 0, preserveBase = true)
            } else if (repeatMode == Player.REPEAT_MODE_OFF) {
                val similar = upNextTracks.firstOrNull { sim ->
                    activeRemoteQueue.none { it.id == sim.id }
                }
                if (similar != null) {
                    val extended = activeRemoteQueue + similar
                    remoteBaseQueue = remoteBaseQueue + similar
                    playRemoteTrack(extended, extended.lastIndex, preserveBase = true)
                }
            }
        }
    }

    fun refreshPlaylists() {
        scope.launch {
            playlists = withContext(Dispatchers.IO) {
                runCatching { getPlaylists(dataDir) }.getOrDefault(playlists)
            }
        }
    }

    fun refreshSignedInProviders() {
        scope.launch {
            signedInProviders = withContext(Dispatchers.IO) {
                runCatching {
                    getSignedInProviders(dataDir).mapTo(HashSet()) { it.provider }
                }.getOrDefault(signedInProviders)
            }
        }
    }

    BackHandler(enabled = searchExpanded && activeDetail == null && !showSettings && !showNowPlaying) {
        searchQuery = ""
        searchExpanded = false
    }

    BackHandler(enabled = activeDetail != null && !showSettings && !showNowPlaying) {
        activeDetail = null
    }

    BackHandler(
        enabled = mainSection == MainSection.Library &&
            activeDetail == null &&
            !searchExpanded &&
            !showSettings &&
            !showNowPlaying,
    ) {
        mainSection = MainSection.Home
    }

    val isSearchFiltering = searchQuery.trim().isNotEmpty()
    val isRemoteSearchActive = showingOnlineLibrary && isSearchFiltering
    val displayedRemoteTracks = if (isRemoteSearchActive) remoteSearchResults else remoteLibraryTracks
    val isRemoteBusy = if (isRemoteSearchActive) remoteSearching else remoteLoading
    val isRefreshing = if (showingOnlineLibrary) {
        isRemoteBusy || (mainSection == MainSection.Home && remotePlaylistsLoading)
    } else {
        isLocalRefreshing
    }

    val layoutDirection = if (effectiveLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection,
    ) {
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
            val showBottomNav = activeDetail == null
            val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val listBottomPadding = when {
                showBottomNav && nowPlaying != null -> navBarInset + 40.dp + 60.dp
                showBottomNav -> navBarInset + 40.dp + 10.dp
                nowPlaying != null -> navBarInset + 60.dp + 12.dp
                else -> navBarInset + 16.dp
            }
            val detail = activeDetail
            val detailAlbum = (detail as? LibraryDetail.Album)?.let { d -> albums.find { it.key == d.key } }
            val detailArtist = (detail as? LibraryDetail.Artist)?.let { d -> artists.find { it.key == d.key } }
            val detailPlaylist = (detail as? LibraryDetail.Playlist)?.let { d -> playlists.find { it.id == d.id } }
            val detailRemotePlaylist = (detail as? LibraryDetail.RemotePlaylist)?.playlist

            if (detailAlbum != null) {
                AlbumDetailView(
                    album = detailAlbum,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { activeDetail = null },
                    onPlayAll = { playQueue(detailAlbum.tracks, 0) },
                    onTrackClick = { idx -> playQueue(detailAlbum.tracks, idx) },
                    onTrackMenuClick = { track -> trackForPlaylistDialog = track },
                )
            } else if (detailArtist != null) {
                ArtistDetailView(
                    artist = detailArtist,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { activeDetail = null },
                    onPlayAll = { playQueue(detailArtist.tracks, 0) },
                    onTrackClick = { idx -> playQueue(detailArtist.tracks, idx) },
                    onTrackMenuClick = { track -> trackForPlaylistDialog = track },
                )
            } else if (detailPlaylist != null) {
                val plTracks = resolvePlaylistTracks(detailPlaylist, trackByUri, trackById)
                PlaylistDetailView(
                    playlist = detailPlaylist,
                    tracks = plTracks,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { activeDetail = null },
                    onPlayAll = { playQueue(plTracks, 0) },
                    onDeletePlaylist = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                deletePlaylist(dataDir, detailPlaylist.id)
                            }
                            if (ok) {
                                activeDetail = null
                                refreshPlaylists()
                            }
                        }
                    },
                    onTrackClick = { idx -> playQueue(plTracks, idx) },
                    onRemoveTrack = { track ->
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                removeTrackFromPlaylist(dataDir, detailPlaylist.id, track.contentUri.toString())
                                removeTrackFromPlaylist(dataDir, detailPlaylist.id, track.id.toString())
                            }
                            refreshPlaylists()
                        }
                    },
                )
            } else if (detailRemotePlaylist != null) {
                RemotePlaylistDetailView(
                    dataDir = dataDir,
                    playlist = detailRemotePlaylist,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingRemoteTrackId,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { activeDetail = null },
                    onPlayTrack = { queue, idx -> playRemoteTrack(queue, idx) },
                    onTrackMenuClick = { track -> remoteTrackForMenu = track },
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    LibraryTopBar(
                        searchQuery = searchQuery,
                        searchExpanded = searchExpanded,
                        onExpandSearch = { searchExpanded = true },
                        onCollapseSearch = {
                            searchQuery = ""
                            searchExpanded = false
                        },
                        onSearchQueryChange = { searchQuery = it },
                        searchPlaceholder = if (showingOnlineLibrary) {
                            strings.searchProviderPlaceholder(activeProvider.displayName)
                        } else {
                            strings.searchPlaceholder
                        },
                        showLibraryTabs = !showingOnlineLibrary && mainSection == MainSection.Library && !isSearchFiltering,
                        selectedTab = selectedTab,
                        onSelectTab = { tab ->
                            selectedTab = tab
                            activeDetail = null
                        },
                        isRefreshing = isRefreshing,
                        onRefreshClick = {
                            if (showingOnlineLibrary) {
                                if (!isRemoteBusy && !remotePlaylistsLoading) {
                                    if (isRemoteSearchActive) {
                                        remoteSearchNonce++
                                    } else {
                                        remoteRefreshNonce++
                                    }
                                }
                            } else if (!isLocalRefreshing) {
                                if (hasAudioPermission) {
                                    localRefreshNonce++
                                } else {
                                    permissionLauncher.launch(permission)
                                }
                            }
                        },
                        onSettingsClick = { showSettings = true },
                    )

                    HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

                    if (!isSearchFiltering && mainSection == MainSection.Home) {
                        HomeScreenContent(
                            showingOnlineLibrary = showingOnlineLibrary,
                            hasAudioPermission = hasAudioPermission,
                            onGrantPermission = { permissionLauncher.launch(permission) },
                            recentLocalTracks = recentTracks,
                            visibleLocalTracks = visibleTracks,
                            localAlbums = albums,
                            localPlaylists = playlists,
                            trackByUri = trackByUri,
                            trackById = trackById,
                            recentRemoteTracks = recentRemoteTracks,
                            remoteLibraryTracks = remoteLibraryTracks,
                            remotePlaylists = remotePlaylists,
                            remoteLoading = remoteLoading,
                            remotePlaylistsLoading = remotePlaylistsLoading,
                            remoteError = remoteError,
                            resolvingTrackId = resolvingRemoteTrackId,
                            nowPlayingId = nowPlaying?.mediaId,
                            isPlaying = isPlaying,
                            bottomPadding = listBottomPadding,
                            onRetryRemote = { remoteRefreshNonce++ },
                            onPlayLocalQueue = { queue, idx -> playQueue(queue, idx) },
                            onPlayRemoteQueue = { queue, idx -> playRemoteTrack(queue, idx) },
                            onOpenAlbum = { album -> activeDetail = LibraryDetail.Album(album.key) },
                            onOpenLocalPlaylist = { pl -> activeDetail = LibraryDetail.Playlist(pl.id) },
                            onOpenRemotePlaylist = { pl -> activeDetail = LibraryDetail.RemotePlaylist(pl) },
                            onCreatePlaylist = {
                                pendingTrackForNewPlaylist = null
                                showCreatePlaylistDialog = true
                            },
                            onOpenLibraryTab = { tab ->
                                selectedTab = tab
                                activeDetail = null
                                mainSection = MainSection.Library
                            },
                        )
                    } else if (showingOnlineLibrary) {
                        val remoteRecentCards = remember(isRemoteSearchActive, recentRemoteTracks) {
                            if (isRemoteSearchActive) {
                                emptyList()
                            } else {
                                recentRemoteTracks.map { track ->
                                    RecentlyPlayedCardItem(
                                        key = "${track.provider}:${track.id}",
                                        id = track.id,
                                        title = track.title,
                                        artist = track.artist,
                                        artworkUri = track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                                    )
                                }
                            }
                        }
                        RemoteLibraryContent(
                            tracks = displayedRemoteTracks,
                            recentItems = remoteRecentCards,
                            isLoading = isRemoteBusy,
                            isSearchActive = isRemoteSearchActive,
                            errorMessage = remoteError,
                            nowPlayingId = nowPlaying?.mediaId,
                            isPlaying = isPlaying,
                            resolvingTrackId = resolvingRemoteTrackId,
                            showTrackNumbers = settings.showTrackNumbers,
                            compactRows = settings.compactTrackList,
                            showCovers = settings.showListCovers,
                            bottomPadding = listBottomPadding,
                            onRetry = {
                                if (isRemoteSearchActive) {
                                    remoteSearchNonce++
                                } else {
                                    remoteRefreshNonce++
                                }
                            },
                            onRecentTrackClick = { idx ->
                                playRemoteTrack(recentRemoteTracks, idx)
                            },
                            onTrackClick = { idx ->
                                playRemoteTrack(displayedRemoteTracks, idx)
                            },
                            onTrackMenuClick = { track -> remoteTrackForMenu = track },
                        )
                    } else if (isSearchFiltering && mainSection == MainSection.Home) {
                        if (!hasAudioPermission) {
                            PermissionCard(
                                onGrantClick = { permissionLauncher.launch(permission) },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        } else if (filteredTracks.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = listBottomPadding),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (visibleTracks.isEmpty()) strings.noLocalAudio else strings.noMatchingTracks,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SonoraTextSecondary,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = listBottomPadding),
                            ) {
                                itemsIndexed(filteredTracks, key = { _, track -> track.id }) { index, track ->
                                    val isCurrent = nowPlaying?.mediaId == track.id.toString()
                                    TrackRow(
                                        index = index + 1,
                                        track = track,
                                        showIndex = settings.showTrackNumbers,
                                        compact = settings.compactTrackList,
                                        showCover = settings.showListCovers,
                                        isCurrent = isCurrent,
                                        isPlaying = isCurrent && isPlaying,
                                        onClick = { playQueue(filteredTracks, index) },
                                        onMenuClick = { trackForPlaylistDialog = track },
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
                    } else {
                        val pagerState = rememberPagerState(
                            initialPage = selectedTab.ordinal,
                            pageCount = { LibraryTab.entries.size },
                        )
                        LaunchedEffect(selectedTab) {
                            if (pagerState.currentPage != selectedTab.ordinal) {
                                pagerState.animateScrollToPage(selectedTab.ordinal)
                            }
                        }
                        LaunchedEffect(pagerState.settledPage) {
                            val settledTab = LibraryTab.entries.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
                            if (settledTab != selectedTab) {
                                selectedTab = settledTab
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = !isSearchFiltering,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            when (LibraryTab.entries[page]) {
                                LibraryTab.Tracks -> {
                                    if (!hasAudioPermission) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            PermissionCard(
                                                onGrantClick = { permissionLauncher.launch(permission) },
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            )
                                        }
                                    } else if (filteredTracks.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(bottom = listBottomPadding),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = if (visibleTracks.isEmpty()) strings.noLocalAudio else strings.noMatchingTracks,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SonoraTextSecondary,
                                            )
                                        }
                                    } else {
                                        val showRecentlyPlayed = searchQuery.trim().isEmpty() && recentTracks.isNotEmpty()
                                        val recentCards = remember(showRecentlyPlayed, recentTracks) {
                                            if (!showRecentlyPlayed) {
                                                emptyList()
                                            } else {
                                                recentTracks.map { track ->
                                                    RecentlyPlayedCardItem(
                                                        key = track.id.toString(),
                                                        id = track.id.toString(),
                                                        title = track.title,
                                                        artist = track.artist,
                                                        artworkUri = track.albumArtUri,
                                                    )
                                                }
                                            }
                                        }
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(bottom = listBottomPadding),
                                        ) {
                                            if (recentCards.isNotEmpty()) {
                                                item(key = "recently_played") {
                                                    RecentlyPlayedSection(
                                                        items = recentCards,
                                                        nowPlayingId = nowPlaying?.mediaId,
                                                        onItemClick = { idx -> playQueue(recentTracks, idx) },
                                                    )
                                                }
                                            }
                                            itemsIndexed(filteredTracks, key = { _, track -> track.id }) { index, track ->
                                                val isCurrent = nowPlaying?.mediaId == track.id.toString()
                                                TrackRow(
                                                    index = index + 1,
                                                    track = track,
                                                    showIndex = settings.showTrackNumbers,
                                                    compact = settings.compactTrackList,
                                                    showCover = settings.showListCovers,
                                                    isCurrent = isCurrent,
                                                    isPlaying = isCurrent && isPlaying,
                                                    onClick = { playQueue(filteredTracks, index) },
                                                    onMenuClick = { trackForPlaylistDialog = track },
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

                                LibraryTab.Albums -> {
                                    if (!hasAudioPermission) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            PermissionCard(
                                                onGrantClick = { permissionLauncher.launch(permission) },
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            )
                                        }
                                    } else {
                                        AlbumsGrid(
                                            albums = filteredAlbums,
                                            bottomPadding = listBottomPadding,
                                            onAlbumClick = { album -> activeDetail = LibraryDetail.Album(album.key) },
                                        )
                                    }
                                }

                                LibraryTab.Artists -> {
                                    if (!hasAudioPermission) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            PermissionCard(
                                                onGrantClick = { permissionLauncher.launch(permission) },
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            )
                                        }
                                    } else {
                                        ArtistsList(
                                            artists = filteredArtists,
                                            bottomPadding = listBottomPadding,
                                            onArtistClick = { artist -> activeDetail = LibraryDetail.Artist(artist.key) },
                                        )
                                    }
                                }

                                LibraryTab.Playlists -> {
                                    PlaylistsTab(
                                        playlists = filteredPlaylists,
                                        trackByUri = trackByUri,
                                        trackById = trackById,
                                        bottomPadding = listBottomPadding,
                                        onCreateClick = {
                                            pendingTrackForNewPlaylist = null
                                            showCreatePlaylistDialog = true
                                        },
                                        onPlaylistClick = { pl -> activeDetail = LibraryDetail.Playlist(pl.id) },
                                        onDeleteClick = { pl ->
                                            scope.launch {
                                                withContext(Dispatchers.IO) { deletePlaylist(dataDir, pl.id) }
                                                refreshPlaylists()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                AnimatedVisibility(
                    visible = nowPlaying != null,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                    modifier = Modifier
                        .then(if (showBottomNav) Modifier else Modifier.navigationBarsPadding())
                        .padding(
                            start = 10.dp,
                            end = 10.dp,
                            top = 4.dp,
                            bottom = if (showBottomNav) 6.dp else 8.dp,
                        ),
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
                            onNext = ::skipNextTrack,
                        )
                    }
                }
                if (showBottomNav) {
                    SonoraBottomBar(
                        selectedSection = mainSection,
                        onSelectSection = { section ->
                            mainSection = section
                            activeDetail = null
                            searchQuery = ""
                            searchExpanded = false
                        },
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
                        localRefreshNonce++
                    } else {
                        permissionLauncher.launch(permission)
                    }
                },
                onBack = { showSettings = false },
                onSessionsChanged = ::refreshSignedInProviders,
            )
        }

        val effectiveShuffle = if (activeRemoteQueue.isNotEmpty()) remoteShuffleEnabled else shuffleEnabled
        val upcomingQueueItems = remember(
            activeRemoteQueue,
            activeRemoteIndex,
            controller,
            localQueueVersion,
            shuffleEnabled,
        ) {
            if (activeRemoteQueue.isNotEmpty() && activeRemoteIndex in activeRemoteQueue.indices) {
                ((activeRemoteIndex + 1) until activeRemoteQueue.size).map { idx ->
                    val tr = activeRemoteQueue[idx]
                    QueueTrackItem(
                        queueIndex = idx,
                        id = tr.id,
                        title = tr.title,
                        artist = tr.artist,
                        artworkUri = tr.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                    )
                }
            } else {
                val mc = controller
                if (mc == null || mc.mediaItemCount == 0 || mc.currentMediaItemIndex == C.INDEX_UNSET) {
                    emptyList()
                } else {
                    val timeline = mc.currentTimeline
                    val out = ArrayList<QueueTrackItem>()
                    var w = timeline.getNextWindowIndex(
                        mc.currentMediaItemIndex,
                        Player.REPEAT_MODE_OFF,
                        mc.shuffleModeEnabled,
                    )
                    val guard = HashSet<Int>()
                    while (w != C.INDEX_UNSET && guard.add(w) && out.size < 200) {
                        val item = mc.getMediaItemAt(w)
                        out.add(
                            QueueTrackItem(
                                queueIndex = w,
                                id = item.mediaId,
                                title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "Unknown Title" },
                                artist = item.mediaMetadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
                                artworkUri = item.mediaMetadata.artworkUri,
                            ),
                        )
                        w = timeline.getNextWindowIndex(w, Player.REPEAT_MODE_OFF, mc.shuffleModeEnabled)
                    }
                    out
                }
            }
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
                    shuffleEnabled = effectiveShuffle,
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
                    onPrevious = ::skipPreviousTrack,
                    onNext = ::skipNextTrack,
                    onSeekTo = { targetMs ->
                        controller?.seekTo(targetMs)
                        positionMs = targetMs
                    },
                    onToggleShuffle = ::toggleShuffle,
                    onCycleRepeat = ::cycleRepeat,
                    onOpenQueue = { showQueue = true },
                )
            }
        }

        AnimatedVisibility(
            visible = showQueue && nowPlaying != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            val filteredSimilar = remember(upNextTracks, activeRemoteQueue) {
                val existingIds = activeRemoteQueue.mapTo(HashSet()) { it.id }
                upNextTracks.filter { it.id !in existingIds }
            }
            QueueOverlay(
                currentTrack = nowPlaying,
                upcomingItems = upcomingQueueItems,
                showSimilarSection = activeRemoteQueue.isNotEmpty() &&
                    activeRemoteQueue.getOrNull(activeRemoteIndex)?.provider == "youtube",
                upNextTracks = filteredSimilar,
                upNextLoading = upNextLoading,
                shuffleEnabled = effectiveShuffle,
                repeatMode = repeatMode,
                onDismiss = { showQueue = false },
                onToggleShuffle = ::toggleShuffle,
                onCycleRepeat = ::cycleRepeat,
                onClearUpcoming = {
                    if (activeRemoteQueue.isNotEmpty() && activeRemoteIndex in activeRemoteQueue.indices) {
                        activeRemoteQueue = activeRemoteQueue.take(activeRemoteIndex + 1)
                        remoteBaseQueue = activeRemoteQueue
                    } else {
                        val mc = controller
                        if (mc != null && mc.currentMediaItemIndex != C.INDEX_UNSET) {
                            val cur = mc.currentMediaItemIndex
                            if (cur + 1 < mc.mediaItemCount) {
                                mc.removeMediaItems(cur + 1, mc.mediaItemCount)
                            }
                            if (cur > 0) {
                                mc.removeMediaItems(0, cur)
                            }
                            localQueueVersion++
                        }
                    }
                },
                onSelectQueueIndex = { idx ->
                    if (activeRemoteQueue.isNotEmpty()) {
                        playRemoteTrack(activeRemoteQueue, idx, preserveBase = true)
                    } else {
                        controller?.seekToDefaultPosition(idx)
                        controller?.play()
                    }
                },
                onMoveQueueItem = { fromIdx, toIdx ->
                    if (activeRemoteQueue.isNotEmpty()) {
                        if (fromIdx in activeRemoteQueue.indices &&
                            toIdx in activeRemoteQueue.indices &&
                            fromIdx > activeRemoteIndex &&
                            toIdx > activeRemoteIndex
                        ) {
                            val mutable = activeRemoteQueue.toMutableList()
                            val moved = mutable.removeAt(fromIdx)
                            mutable.add(toIdx, moved)
                            activeRemoteQueue = mutable
                        }
                    } else {
                        controller?.moveMediaItem(fromIdx, toIdx)
                        localQueueVersion++
                    }
                },
                onRemoveQueueItem = { idx ->
                    if (activeRemoteQueue.isNotEmpty()) {
                        if (idx in activeRemoteQueue.indices && idx != activeRemoteIndex) {
                            val mutable = activeRemoteQueue.toMutableList()
                            mutable.removeAt(idx)
                            if (idx < activeRemoteIndex) {
                                activeRemoteIndex--
                            }
                            activeRemoteQueue = mutable
                        }
                    } else {
                        val mc = controller
                        if (mc != null && idx != mc.currentMediaItemIndex && idx in 0 until mc.mediaItemCount) {
                            mc.removeMediaItem(idx)
                            localQueueVersion++
                        }
                    }
                },
                onPlaySimilarTrack = { list, idx ->
                    val merged = activeRemoteQueue.take(activeRemoteIndex + 1) + list
                    val startAt = activeRemoteIndex + 1 + idx
                    playRemoteTrack(merged, startAt)
                },
                onAppendSimilarTrack = ::addToQueueRemote,
            )
        }

        val remoteMenuTrack = remoteTrackForMenu
        if (remoteMenuTrack != null) {
            RemoteTrackActionsDialog(
                track = remoteMenuTrack,
                onDismiss = { remoteTrackForMenu = null },
                onPlayNext = {
                    remoteTrackForMenu = null
                    playNextRemote(remoteMenuTrack)
                },
                onAddToQueue = {
                    remoteTrackForMenu = null
                    addToQueueRemote(remoteMenuTrack)
                },
                onStartRadio = if (remoteMenuTrack.provider == "youtube") {
                    {
                        remoteTrackForMenu = null
                        startRadioFromRemote(remoteMenuTrack)
                    }
                } else {
                    null
                },
            )
        }

        val addTrack = trackForPlaylistDialog
        if (addTrack != null) {
            AddToPlaylistDialog(
                track = addTrack,
                playlists = playlists,
                onDismiss = { trackForPlaylistDialog = null },
                onPlayNext = {
                    trackForPlaylistDialog = null
                    playNextLocal(addTrack)
                },
                onAddToQueue = {
                    trackForPlaylistDialog = null
                    addToQueueLocal(addTrack)
                },
                onSelectPlaylist = { pl ->
                    trackForPlaylistDialog = null
                    scope.launch {
                        val added = withContext(Dispatchers.IO) {
                            addTrackToPlaylist(dataDir, pl.id, addTrack.contentUri.toString())
                        }
                        refreshPlaylists()
                        Toast.makeText(
                            context,
                            if (added) strings.addedToToast(pl.name) else strings.alreadyInToast(pl.name),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onCreateNewClick = {
                    pendingTrackForNewPlaylist = addTrack
                    trackForPlaylistDialog = null
                    showCreatePlaylistDialog = true
                },
            )
        }

        if (showCreatePlaylistDialog) {
            CreatePlaylistDialog(
                onDismiss = {
                    showCreatePlaylistDialog = false
                    pendingTrackForNewPlaylist = null
                },
                onCreate = { name ->
                    val trackToAttach = pendingTrackForNewPlaylist
                    showCreatePlaylistDialog = false
                    pendingTrackForNewPlaylist = null
                    scope.launch {
                        val created = withContext(Dispatchers.IO) {
                            val pl = createPlaylist(dataDir, name)
                            if (pl != null && trackToAttach != null) {
                                addTrackToPlaylist(dataDir, pl.id, trackToAttach.contentUri.toString())
                            }
                            pl
                        }
                        refreshPlaylists()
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
    }
    }
}

@Composable
internal fun RecentlyPlayedSection(
    items: List<RecentlyPlayedCardItem>,
    nowPlayingId: String?,
    onItemClick: (Int) -> Unit,
    showBottomDivider: Boolean = true,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Text(
            text = strings.recentlyPlayedTitle,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = SonoraTextPrimary,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                val isCurrent = nowPlayingId == item.id
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SonoraPopover,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isCurrent) Color.White.copy(alpha = 0.24f) else SonoraBorder,
                    ),
                    modifier = Modifier
                        .width(128.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onItemClick(index) },
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlbumArt(
                            uri = item.artworkUri,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                            cornerRadius = 8.dp,
                            iconSize = 26.dp,
                            isActive = isCurrent,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.artist,
                                fontSize = 11.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (showBottomDivider) {
            HorizontalDivider(
                color = SonoraRowDivider,
                thickness = 0.5.dp,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun LibraryTopBar(
    searchQuery: String,
    searchExpanded: Boolean,
    onExpandSearch: () -> Unit,
    onCollapseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    showLibraryTabs: Boolean,
    selectedTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val refreshRotation = remember { Animatable(0f) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            while (isActive) {
                refreshRotation.animateTo(
                    targetValue = refreshRotation.value + 360f,
                    animationSpec = tween(durationMillis = 850, easing = LinearEasing),
                )
            }
        } else {
            refreshRotation.snapTo(0f)
        }
    }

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
            Text(
                text = "Sonora",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                color = SonoraTextPrimary,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(
                    onClick = {
                        if (!searchExpanded) {
                            onExpandSearch()
                        } else if (searchQuery.isEmpty()) {
                            onCollapseSearch()
                        }
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_search),
                        contentDescription = strings.searchAction,
                        tint = if (searchExpanded) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_refresh),
                        contentDescription = strings.refreshAction,
                        tint = if (isRefreshing) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier
                            .size(19.dp)
                            .rotate(refreshRotation.value),
                    )
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_settings),
                        contentDescription = strings.settingsTitle,
                        tint = SonoraTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = searchExpanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            var searchHadFocus by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
                keyboardController?.show()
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
                        painter = painterResource(R.drawable.ic_sonora_search),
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
                                text = searchPlaceholder,
                                fontSize = 13.sp,
                                color = SonoraTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        searchHadFocus = true
                                    } else if (searchHadFocus && searchQuery.isEmpty()) {
                                        keyboardController?.hide()
                                        onCollapseSearch()
                                    }
                                },
                        )
                    }
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            onCollapseSearch()
                        },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_close),
                            contentDescription = strings.clearSearch,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        if (showLibraryTabs) {
            LibraryTabStrip(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
            )
        }
    }
}

@Composable
private fun RemoteLibraryContent(
    tracks: List<RemoteTrack>,
    recentItems: List<RecentlyPlayedCardItem>,
    isLoading: Boolean,
    isSearchActive: Boolean,
    errorMessage: String?,
    nowPlayingId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onRetry: () -> Unit,
    onRecentTrackClick: (Int) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMenuClick: ((RemoteTrack) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxSize()) {
        if (isLoading && tracks.isNotEmpty()) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = SonoraTextPrimary,
                trackColor = Color.Transparent,
            )
        }

        when {
            isLoading && tracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = SonoraTextPrimary,
                        )
                        Text(
                            text = if (isSearchActive) strings.remoteSearching else strings.remoteLoading,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonoraTextSecondary,
                        )
                    }
                }
            }

            errorMessage != null && tracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .padding(bottom = bottomPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonoraTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        OutlinedButton(
                            onClick = onRetry,
                            border = BorderStroke(1.dp, SonoraBorder),
                        ) {
                            Text(strings.retryAction, color = SonoraTextPrimary)
                        }
                    }
                }
            }

            tracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isSearchActive) strings.remoteNoSearchResults else strings.remoteEmptyLibrary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonoraTextSecondary,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                ) {
                    if (recentItems.isNotEmpty()) {
                        item(key = "recently_played") {
                            RecentlyPlayedSection(
                                items = recentItems,
                                nowPlayingId = nowPlayingId,
                                onItemClick = onRecentTrackClick,
                            )
                        }
                    }
                    itemsIndexed(
                        tracks,
                        key = { index, track -> "${track.provider}:${track.id}:$index" },
                    ) { index, track ->
                        val isCurrent = nowPlayingId == track.id
                        RemoteTrackRow(
                            index = index + 1,
                            track = track,
                            showIndex = showTrackNumbers,
                            compact = compactRows,
                            showCover = showCovers,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isResolving = resolvingTrackId == track.id,
                            onClick = { onTrackClick(index) },
                            onMenuClick = onTrackMenuClick?.let { handler -> { handler(track) } },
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
}

@Composable
internal fun RemoteTrackRow(
    index: Int,
    track: RemoteTrack,
    showIndex: Boolean,
    compact: Boolean,
    showCover: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    onClick: () -> Unit,
    onMenuClick: (() -> Unit)? = null,
) {
    val verticalPad = if (compact) 6.dp else 9.dp
    val coverSize = if (compact) 32.dp else 40.dp
    val titleSize = if (compact) 13.sp else 14.sp
    val subtitleSize = if (compact) 11.sp else 12.sp
    val subtitle = if (track.album.isNotBlank()) "${track.artist} · ${track.album}" else track.artist
    val durationMs = track.durationMs.toLong()
    val artworkUri = remember(track.artworkUrl) {
        track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) SonoraSurface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = verticalPad),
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

        if (showCover) {
            AlbumArt(
                uri = artworkUri,
                modifier = Modifier.size(coverSize),
                cornerRadius = if (compact) 5.dp else 6.dp,
                iconSize = if (compact) 15.dp else 18.dp,
                isActive = isCurrent,
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp),
        ) {
            Text(
                text = track.title,
                fontSize = titleSize,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = subtitleSize,
                color = SonoraTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isResolving) {
            Spacer(modifier = Modifier.width(12.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.5.dp,
                color = SonoraTextPrimary,
            )
        } else if (durationMs > 0L) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = formatDuration(durationMs),
                style = TextStyle(
                    fontSize = 12.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = if (isCurrent) SonoraTextPrimary else SonoraTextMuted,
            )
        }

        if (onMenuClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_ellipsis),
                    contentDescription = LocalAppStrings.current.trackActionsTitle,
                    tint = SonoraTextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun TrackRow(
    index: Int,
    track: LocalTrack,
    showIndex: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
    showCover: Boolean = true,
    subtitle: String = track.artist,
    @DrawableRes trailingIconRes: Int = R.drawable.ic_sonora_ellipsis,
    trailingContentDescription: String = LocalAppStrings.current.addToPlaylistTitle,
    onMenuClick: (() -> Unit)? = null,
) {
    val verticalPad = if (compact) 6.dp else 9.dp
    val coverSize = if (compact) 32.dp else 40.dp
    val titleSize = if (compact) 13.sp else 14.sp
    val subtitleSize = if (compact) 11.sp else 12.sp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) SonoraSurface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = verticalPad),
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

        if (showCover) {
            AlbumArt(
                uri = track.albumArtUri,
                modifier = Modifier.size(coverSize),
                cornerRadius = if (compact) 5.dp else 6.dp,
                iconSize = if (compact) 15.dp else 18.dp,
                isActive = isCurrent,
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp),
        ) {
            Text(
                text = track.title,
                fontSize = titleSize,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = subtitleSize,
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

        if (onMenuClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    painter = painterResource(trailingIconRes),
                    contentDescription = trailingContentDescription,
                    tint = SonoraTextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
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
                    .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(
                    uri = state.artworkUri,
                    modifier = Modifier.size(36.dp),
                    cornerRadius = 6.dp,
                    iconSize = 16.dp,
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
                        fontSize = 11.5.sp,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        painter = painterResource(if (isPlaying) R.drawable.ic_sonora_pause else R.drawable.ic_sonora_play),
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_next),
                        contentDescription = "Next track",
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(17.dp),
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
            painter = painterResource(R.drawable.ic_sonora_music_note),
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
internal fun PermissionCard(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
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
                    text = strings.audioPermissionTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                )
                Text(
                    text = strings.audioPermissionSubtitle,
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            OutlinedButton(
                onClick = onGrantClick,
                border = BorderStroke(1.dp, SonoraBorder),
            ) {
                Text(strings.grantAction, color = SonoraTextPrimary)
            }
        }
    }
}
