package io.github.pzwt4cc.sonora_android

import io.github.pzwt4cc.sonora_android.data.*
import io.github.pzwt4cc.sonora_android.i18n.*
import io.github.pzwt4cc.sonora_android.player.AudioRouteMonitor
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import io.github.pzwt4cc.sonora_android.player.RemoteTransportDelegate
import io.github.pzwt4cc.sonora_android.player.SleepTimerMode
import io.github.pzwt4cc.sonora_android.ui.SleepTimerDialog
import io.github.pzwt4cc.sonora_android.player.SonoraMediaCache
import io.github.pzwt4cc.sonora_android.ui.*
import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.annotation.OptIn
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import uniffi.sonora_ffi.AudioTags
import uniffi.sonora_ffi.SonoraException
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemoteArtist
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteSearchResults
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.ScrobbleTrackInput
import uniffi.sonora_ffi.SponsorBlockSegment
import uniffi.sonora_ffi.StreamInfo
import uniffi.sonora_ffi.addTrackToPlaylist
import uniffi.sonora_ffi.addTrackToRemotePlaylist
import uniffi.sonora_ffi.fetchProviderPlaylistTracks
import uniffi.sonora_ffi.checkStorage
import uniffi.sonora_ffi.coreVersion
import uniffi.sonora_ffi.createPlaylist
import uniffi.sonora_ffi.deletePlaylist
import uniffi.sonora_ffi.eqGetState
import uniffi.sonora_ffi.eqReadFdLoudness
import uniffi.sonora_ffi.eqSetNormalisation
import uniffi.sonora_ffi.eqSetTrackLoudness
import uniffi.sonora_ffi.fetchProviderFavoriteIds
import uniffi.sonora_ffi.fetchProviderLibrary
import uniffi.sonora_ffi.fetchProviderPlaylists
import uniffi.sonora_ffi.setProviderTrackFavorite
import uniffi.sonora_ffi.fetchSponsorblockSegments
import uniffi.sonora_ffi.fetchUpNextTracks
import uniffi.sonora_ffi.getPlaylists
import uniffi.sonora_ffi.getSignedInProviders
import uniffi.sonora_ffi.removeTrackFromPlaylist
import uniffi.sonora_ffi.reportYoutubePlay
import uniffi.sonora_ffi.resolveTrackStream
import uniffi.sonora_ffi.scrobbleFlushBacklog
import uniffi.sonora_ffi.scrobbleNowPlaying
import uniffi.sonora_ffi.scrobbleStopped
import uniffi.sonora_ffi.scrobbleSubmitPlay
import uniffi.sonora_ffi.searchProvider
import uniffi.sonora_ffi.writeAudioTagsFd
import java.io.File
import kotlin.math.abs

private fun hasValidatedInternet(cm: ConnectivityManager?): Boolean {
    cm ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    val notSuspended = Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
        notSuspended
}

private fun isRemoteConnectivityFailure(err: Throwable): Boolean = when (err) {
    is SonoraException.AuthExpired,
    is SonoraException.NotSignedIn,
    is SonoraException.UnsupportedProvider -> false
    else -> true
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LocalMusicScanner.ensureImageLoader(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            MaterialTheme(colorScheme = SonoraThemeState.materialColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SonoraLibraryScreen(
                        onSystemBarStyleChange = { isDark ->
                            val barStyle = if (isDark) {
                                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                            } else {
                                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                            }
                            enableEdgeToEdge(
                                statusBarStyle = barStyle,
                                navigationBarStyle = barStyle,
                            )
                        },
                    )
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

private fun requiredPlayerPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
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

private class ScrobbleRuntimeState {
    var key: String? = null
    var providerSlug: String = "local"
    var input: ScrobbleTrackInput? = null
    var playedMs: Long = 0L
    var submitted: Boolean = false
}

private data class PendingFavoriteRemoval(
    val id: Long,
    val track: RemoteTrack,
    val libraryIndex: Int,
)

private data class LikeToastState(
    val id: Long,
    val track: RemoteTrack,
    val destinationName: String,
    val addedToStandardLikes: Boolean,
    val alreadyPresent: Boolean = false,
)

@Composable
private fun SonoraLibraryScreen(
    onSystemBarStyleChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataDir = remember(context) { context.filesDir.absolutePath }
    val permission = remember { audioPermission() }

    var settings by remember { mutableStateOf(SonoraPrefs.load(context)) }
    val appVersion = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0"
        }.getOrDefault("0.1.0")
    }
    var updateStatus by remember { mutableStateOf<AppUpdateStatus>(AppUpdateStatus.Idle) }
    var signedInProviders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSettings by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    val sleepTimerMode by PlaybackService.sleepTimerMode.collectAsState()
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showOutputPicker by remember { mutableStateOf(false) }
    var showDownloadsManager by remember { mutableStateOf(false) }
    var eqEnabled by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showNowPlayingLyrics by remember { mutableStateOf(false) }
    var activeCoverTint by remember { mutableStateOf<CoverTint?>(null) }
    var miniPlayerArtBounds by remember { mutableStateOf<Rect?>(null) }
    var showQueue by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var mainSection by remember { mutableStateOf(MainSection.Home) }
    var selectedTab by remember { mutableStateOf(LibraryTab.Tracks) }
    val libraryPagerState = rememberPagerState(
        initialPage = selectedTab.ordinal,
        pageCount = { LibraryTab.entries.size },
    )
    var detailStack by remember { mutableStateOf<List<LibraryDetail>>(emptyList()) }
    val activeDetail = detailStack.lastOrNull()
    var playlists by remember { mutableStateOf<List<PlaylistRecord>>(emptyList()) }
    var smartPlaylists by remember { mutableStateOf<List<SmartPlaylist>>(emptyList()) }
    var editingSmartPlaylist by remember { mutableStateOf<SmartPlaylist?>(null) }
    var showSmartPlaylistEditor by remember { mutableStateOf(false) }
    var showPlayHistory by remember { mutableStateOf(false) }
    var trackForTagEditor by remember { mutableStateOf<LocalTrack?>(null) }
    var pendingTagWrite by remember { mutableStateOf<Pair<LocalTrack, AudioTags>?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackForPlaylistDialog by remember { mutableStateOf<LocalTrack?>(null) }
    var pendingTrackForNewPlaylist by remember { mutableStateOf<LocalTrack?>(null) }
    val scrobbleRuntime = remember { ScrobbleRuntimeState() }
    var scrobbleTransitionNonce by remember { mutableIntStateOf(0) }

    var remoteLibraryTracks by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var remotePlaylists by remember { mutableStateOf<List<RemotePlaylist>>(emptyList()) }
    var playedRemoteCache by remember { mutableStateOf<Map<String, RemoteTrack>>(emptyMap()) }
    var remoteSearchResults by remember { mutableStateOf(RemoteSearchResults(emptyList(), emptyList(), emptyList(), emptyList())) }
    var remoteSearchTab by remember { mutableStateOf(RemoteSearchTab.Tracks) }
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
    var localQueueFillJob by remember { mutableStateOf<Job?>(null) }
    var historyPersistJob by remember { mutableStateOf<Job?>(null) }
    var activeRemoteQueue by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var remoteBaseQueue by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var activeRemoteIndex by remember { mutableIntStateOf(-1) }
    var remoteShuffleEnabled by remember { mutableStateOf(false) }
    var remoteEndedNonce by remember { mutableIntStateOf(0) }
    var remoteRetryNonce by remember { mutableIntStateOf(0) }
    var lastAutoRetriedRemoteKey by remember { mutableStateOf<String?>(null) }
    var upNextSeedId by remember { mutableStateOf<String?>(null) }
    var upNextTracks by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var upNextLoading by remember { mutableStateOf(false) }
    var remoteTrackForMenu by remember { mutableStateOf<RemoteTrack?>(null) }
    var favoriteTrackKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingFavoriteRemoval by remember { mutableStateOf<PendingFavoriteRemoval?>(null) }
    var pendingRemovalSeq by remember { mutableLongStateOf(0L) }
    var likeToast by remember { mutableStateOf<LikeToastState?>(null) }
    var likeToastSeq by remember { mutableLongStateOf(0L) }
    var likeDestDialogTrack by remember { mutableStateOf<Pair<RemoteTrack, Boolean>?>(null) }
    var defaultLikePlaylist by remember(settings.musicProvider) {
        mutableStateOf(SonoraPrefs.getDefaultLikePlaylist(context, settings.musicProvider))
    }
    val localQueueVersionState = remember { mutableIntStateOf(0) }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var tracks by remember { mutableStateOf<List<LocalTrack>>(emptyList()) }
    var playHistory by remember { mutableStateOf<List<PlayHistoryEntry>>(emptyList()) }
    var playHistoryLoaded by remember { mutableStateOf(false) }
    var syncedPlayHistoryRef by remember { mutableStateOf(playHistory) }
    var pinnedRemotePlaylists by remember { mutableStateOf<List<uniffi.sonora_ffi.RemotePlaylist>>(emptyList()) }
    var pinnedRemoteAlbums by remember { mutableStateOf<List<uniffi.sonora_ffi.RemoteAlbum>>(emptyList()) }
    var pinnedLocalIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pinnedLocalAlbumKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var resolvingDetailJob by remember { mutableStateOf<Job?>(null) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var nowPlaying by remember { mutableStateOf<NowPlayingState?>(null) }
    val positionMsState = remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }

    val systemDark = isSystemInDarkTheme()
    val resolvedPalette = remember(
        settings.themeId,
        systemDark,
        settings.adaptiveTheme,
        activeCoverTint,
    ) {
        resolvePalette(
            themeId = settings.themeId,
            systemDark = systemDark,
            adaptiveTheme = settings.adaptiveTheme,
            coverTint = activeCoverTint,
        )
    }
    val themeModeKey = Triple(settings.themeId, settings.adaptiveTheme, systemDark)
    var lastThemeModeKey by remember { mutableStateOf(themeModeKey) }
    var lastSystemBarDark by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(resolvedPalette) {
        if (lastSystemBarDark != resolvedPalette.isDark) {
            lastSystemBarDark = resolvedPalette.isDark
            onSystemBarStyleChange(resolvedPalette.isDark)
        }
        val modeChanged = lastThemeModeKey != themeModeKey
        lastThemeModeKey = themeModeKey
        val from = SonoraThemeState.palette
        if (from == resolvedPalette) return@LaunchedEffect
        // Adaptive cover tint changes update in one pass to avoid root MaterialTheme
        // recompositions across 320ms while the user is scrolling.
        if (!modeChanged || from.isDark != resolvedPalette.isDark) {
            SonoraThemeState.update(resolvedPalette)
            return@LaunchedEffect
        }
        val progress = Animatable(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 320,
                easing = Easing { t ->
                    val inv = 1f - t
                    1f - inv * inv * inv
                },
            ),
        ) {
            SonoraThemeState.update(lerpPalette(from, resolvedPalette, value))
        }
        SonoraThemeState.update(resolvedPalette)
    }

    LaunchedEffect(settings.lyricsEnabled) {
        if (!settings.lyricsEnabled && showNowPlayingLyrics) {
            showNowPlayingLyrics = false
        }
    }

    val effectiveLanguage = remember(settings.appLanguage) {
        AppLanguage.resolveEffective(settings.appLanguage)
    }
    val strings = remember(effectiveLanguage) {
        stringsForLanguage(effectiveLanguage)
    }
    val s2 = remember(strings.localeTag) {
        stage2StringsFor(strings.localeTag)
    }
    val s4 = remember(strings.localeTag) {
        stage4StringsFor(strings.localeTag)
    }

    val downloadedEntries by OfflineDownloadsStore.entries.collectAsState()
    val downloadingKeys by OfflineDownloadsStore.downloadingKeys.collectAsState()
    val activeDownloads by OfflineDownloadsStore.activeDownloads.collectAsState()
    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            OfflineDownloadsStore.ensureLoaded(context)
            listOf(
                SmartPlaylistsStore.load(context),
                PlayHistoryStore.load(context),
                PinnedPlaylistsStore.loadRemote(context),
                PinnedPlaylistsStore.loadRemoteAlbums(context),
                PinnedPlaylistsStore.loadLocalIds(context),
                PinnedPlaylistsStore.loadLocalAlbumKeys(context),
            )
        }
        @Suppress("UNCHECKED_CAST")
        smartPlaylists = loaded[0] as List<SmartPlaylist>
        @Suppress("UNCHECKED_CAST")
        val loadedHistory = loaded[1] as List<PlayHistoryEntry>
        if (!playHistoryLoaded) {
            syncedPlayHistoryRef = loadedHistory
            playHistory = loadedHistory
            playHistoryLoaded = true
        }
        @Suppress("UNCHECKED_CAST")
        pinnedRemotePlaylists = loaded[2] as List<uniffi.sonora_ffi.RemotePlaylist>
        @Suppress("UNCHECKED_CAST")
        pinnedRemoteAlbums = loaded[3] as List<uniffi.sonora_ffi.RemoteAlbum>
        @Suppress("UNCHECKED_CAST")
        pinnedLocalIds = loaded[4] as List<String>
        @Suppress("UNCHECKED_CAST")
        pinnedLocalAlbumKeys = loaded[5] as List<String>
    }
    LaunchedEffect(settings.keepTracks, settings.cacheGb) {
        withContext(Dispatchers.IO) {
            SonoraMediaCache.configure(settings.keepTracks, settings.cacheGb)
        }
    }

    LaunchedEffect(
        nowPlaying?.artworkUri,
        settings.adaptiveTheme,
        settings.dynamicAccent,
        settings.ambientBackdrop,
    ) {
        val uri = nowPlaying?.artworkUri
        if (uri == null || (!settings.adaptiveTheme && !settings.dynamicAccent && !settings.ambientBackdrop)) {
            activeCoverTint = null
            return@LaunchedEffect
        }
        activeCoverTint = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .size(128)
                    .allowHardware(false)
                    .build()
                val result = Coil.imageLoader(context).execute(request) as? SuccessResult
                val bitmap = (result?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                extractCoverTint(bitmap)
            }.getOrNull()
        }
    }

    val isNetworkOnline = rememberIsNetworkOnline(context)
    val canUseNetwork = isNetworkOnline && !settings.offlineMode
    val activeProvider = remember(settings.musicProvider) {
        MusicProviderOption.fromSlug(settings.musicProvider)
    }
    val isOnlineAuthorized = activeProvider != MusicProviderOption.Offline &&
        activeProvider.slug in signedInProviders
    var isLocalFallback by remember { mutableStateOf(false) }
    val isRemoteMode = isOnlineAuthorized && (settings.offlineMode || (isNetworkOnline && !isLocalFallback))
    val showingOnlineLibrary = isRemoteMode && canUseNetwork
    val showingRemoteOffline = isRemoteMode && !canUseNetwork
    val downloadedForProvider = remember(downloadedEntries, activeProvider.slug) {
        downloadedEntries.values
            .filter { it.provider == activeProvider.slug }
            .map { it.toRemoteTrack() }
    }
    val allDownloadedRemote = remember(downloadedEntries) {
        downloadedEntries.values.map { it.toRemoteTrack() }
    }
    val cacheRevision by SonoraMediaCache.cacheVersion.collectAsState()
    val cachedTrackKeys by produceState(
        initialValue = emptySet<String>(),
        cacheRevision,
        settings.keepTracks,
        settings.cacheGb,
    ) {
        value = if (settings.keepTracks) {
            withContext(Dispatchers.IO) {
                SonoraMediaCache.cachedTrackKeys(context, settings.cacheGb)
            }
        } else {
            emptySet()
        }
    }

    val discoveredFolders = remember(tracks) {
        LocalMusicScanner.discoverFolders(tracks)
    }
    val folderFilteredTracks = remember(tracks, settings.includedFolders) {
        LocalMusicScanner.filterByFolders(tracks, settings.includedFolders)
    }
    val visibleTracks = remember(folderFilteredTracks, settings.hideShortTracks) {
        if (settings.hideShortTracks) {
            folderFilteredTracks.filter { it.durationMs >= 30_000L }
        } else {
            folderFilteredTracks
        }
    }

    val trackByUri = remember(visibleTracks) {
        visibleTracks.associateBy { it.contentUri.toString() }
    }
    val trackById = remember(visibleTracks) {
        visibleTracks.associateBy { it.id.toString() }
    }
    val currentTrackByUri by rememberUpdatedState(trackByUri)
    val currentTrackById by rememberUpdatedState(trackById)

    fun recordPlayHistory(
        id: String,
        uri: String,
        title: String,
        artist: String,
        album: String,
        artworkUri: String,
        durationMs: Long,
        provider: String,
    ) {
        if (id.isBlank() && uri.isBlank()) return
        if (!playHistoryLoaded) {
            historyPersistJob?.cancel()
            historyPersistJob = scope.launch(Dispatchers.IO) {
                val recorded = PlayHistoryStore.record(
                    context = context,
                    id = id,
                    uri = uri,
                    title = title,
                    artist = artist,
                    album = album,
                    artworkUri = artworkUri,
                    durationMs = durationMs,
                    provider = provider,
                )
                withContext(Dispatchers.Main) {
                    playHistory = recorded
                    playHistoryLoaded = true
                }
            }
            return
        }
        val updated = PlayHistoryStore.recordInMemory(
            current = playHistory,
            id = id,
            uri = uri,
            title = title,
            artist = artist,
            album = album,
            artworkUri = artworkUri,
            durationMs = durationMs,
            provider = provider,
        )
        playHistory = updated
        historyPersistJob?.cancel()
        historyPersistJob = scope.launch(Dispatchers.IO) {
            PlayHistoryStore.persist(context, updated)
        }
    }
    val playCounts = remember(playHistory) {
        buildMap {
            playHistory.forEach { entry ->
                if (entry.uri.isNotBlank()) put(entry.uri, entry.playCount)
                if (entry.provider == "local" && entry.id.isNotBlank()) {
                    put(entry.id, entry.playCount)
                }
            }
        }
    }
    val recentTracks = remember(playHistory, trackByUri, trackById) {
        playHistory.mapNotNull { entry ->
            if (entry.uri.startsWith("remote:")) {
                null
            } else {
                trackByUri[entry.uri] ?: trackById[entry.id]
            }
        }.take(20)
    }
    val remoteTrackByKey = remember(remoteLibraryTracks, playedRemoteCache, downloadedEntries, playHistory) {
        buildMap {
            playHistory.forEach { entry ->
                if (entry.uri.startsWith("remote:") && entry.title.isNotBlank()) {
                    put(
                        entry.uri,
                        RemoteTrack(
                            id = entry.id,
                            title = entry.title,
                            artist = entry.artist,
                            album = entry.album,
                            durationMs = entry.durationMs.coerceAtLeast(0L).toULong(),
                            artworkUrl = entry.artworkUri.takeIf { it.isNotBlank() },
                            provider = entry.provider,
                        ),
                    )
                }
            }
            putAll(playedRemoteCache)
            downloadedEntries.values.forEach { entry ->
                val tr = entry.toRemoteTrack()
                put("remote:${tr.provider}:${tr.id}", tr)
            }
            remoteLibraryTracks.forEach { put("remote:${it.provider}:${it.id}", it) }
        }
    }
    val recentRemoteTracks = remember(playHistory, remoteTrackByKey) {
        playHistory.mapNotNull { remoteTrackByKey[it.uri] }.take(20)
    }
    val albums = remember(visibleTracks) { buildAlbums(visibleTracks) }
    val artists = remember(visibleTracks) { buildArtists(visibleTracks) }
    val activePinnedRemote = remember(pinnedRemotePlaylists, activeProvider.slug) {
        pinnedRemotePlaylists.filter { it.provider == activeProvider.slug }
    }
    val pinnedRemoteKeySet = remember(activePinnedRemote) {
        activePinnedRemote.mapTo(HashSet()) { remotePlaylistPinKey(it) }
    }
    val activePinnedRemoteAlbums = remember(pinnedRemoteAlbums, activeProvider.slug) {
        pinnedRemoteAlbums.filter { it.provider == activeProvider.slug }
    }
    val pinnedRemoteAlbumKeySet = remember(activePinnedRemoteAlbums) {
        activePinnedRemoteAlbums.mapTo(HashSet()) { remoteAlbumPinKey(it) }
    }
    val pinnedLocalPlaylists = remember(pinnedLocalIds, playlists) {
        val byId = playlists.associateBy { it.id }
        pinnedLocalIds.mapNotNull { byId[it] }
    }
    val pinnedLocalAlbums = remember(pinnedLocalAlbumKeys, albums) {
        val byKey = albums.associateBy { it.key }
        pinnedLocalAlbumKeys.mapNotNull { byKey[it] }
    }

    val trackSortOption = remember(settings.trackSort) { TrackSortOption.fromId(settings.trackSort) }
    val albumSortOption = remember(settings.albumSort) { AlbumSortOption.fromId(settings.albumSort) }
    val artistSortOption = remember(settings.artistSort) { ArtistSortOption.fromId(settings.artistSort) }
    val playlistSortOption = remember(settings.playlistSort) { PlaylistSortOption.fromId(settings.playlistSort) }
    val remoteSortOption = remember(settings.remoteSort) { RemoteSortOption.fromId(settings.remoteSort) }

    val filteredTracks = remember(visibleTracks, searchQuery, trackSortOption) {
        val query = searchQuery.trim()
        val matching = if (query.isEmpty()) {
            visibleTracks
        } else {
            visibleTracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
        }
        sortLocalTracks(matching, trackSortOption)
    }
    val filteredAlbums = remember(albums, searchQuery, albumSortOption) {
        val query = searchQuery.trim()
        val matching = if (query.isEmpty()) {
            albums
        } else {
            albums.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true)
            }
        }
        sortLocalAlbums(matching, albumSortOption)
    }
    val filteredArtists = remember(artists, searchQuery, artistSortOption) {
        val query = searchQuery.trim()
        val matching = if (query.isEmpty()) {
            artists
        } else {
            artists.filter { it.name.contains(query, ignoreCase = true) }
        }
        sortLocalArtists(matching, artistSortOption)
    }
    val filteredPlaylists = remember(playlists, searchQuery, playlistSortOption) {
        val query = searchQuery.trim()
        val matching = if (query.isEmpty()) {
            playlists
        } else {
            playlists.filter { it.name.contains(query, ignoreCase = true) }
        }
        sortLocalPlaylists(matching, playlistSortOption)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        hasAudioPermission = ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun requestAllPlayerPermissionsNow() {
        SonoraPrefs.markPermissionsPrompted(context)
        val missing = requiredPlayerPermissions().filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        if (missing.isNotEmpty()) {
            permissionsLauncher.launch(missing)
        }
    }

    lateinit var persistEditedTags: (LocalTrack, AudioTags, Boolean) -> Unit
    val writeRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val pending = pendingTagWrite
        pendingTagWrite = null
        if (result.resultCode == android.app.Activity.RESULT_OK && pending != null) {
            persistEditedTags(pending.first, pending.second, false)
        }
    }
    persistEditedTags = { track, tags, allowPermissionPrompt ->
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val pfd = context.contentResolver.openFileDescriptor(track.contentUri, "rw")
                        ?: error("Cannot open audio file")
                    val fd = try {
                        pfd.detachFd()
                    } catch (err: Throwable) {
                        runCatching { pfd.close() }
                        throw err
                    }
                    writeAudioTagsFd(fd, tags)
                }
            }
            outcome.onSuccess {
                if (track.filePath.isNotBlank()) {
                    MediaScannerConnection.scanFile(context, arrayOf(track.filePath), null) { _, _ -> }
                }
                trackForTagEditor = null
                pendingTagWrite = null
                localRefreshNonce++
                Toast.makeText(
                    context,
                    s4.formatTagsSaved(tags.title.ifBlank { track.title }),
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { err ->
                val isSecurity = err is SecurityException || err.cause is SecurityException
                val intentSender = if (allowPermissionPrompt && isSecurity) {
                    when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                            pendingTagWrite = track to tags
                            runCatching {
                                MediaStore.createWriteRequest(context.contentResolver, listOf(track.contentUri)).intentSender
                            }.getOrNull()
                        }
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && err is RecoverableSecurityException -> {
                            pendingTagWrite = track to tags
                            err.userAction.actionIntent.intentSender
                        }
                        else -> null
                    }
                } else {
                    null
                }
                if (intentSender != null) {
                    runCatching {
                        writeRequestLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }.onFailure {
                        pendingTagWrite = null
                        Toast.makeText(context, err.localizedMessage ?: s4.tagsFailed, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    pendingTagWrite = null
                    Toast.makeText(context, err.localizedMessage ?: s4.tagsFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(settings.onboardingCompleted) {
        if (settings.onboardingCompleted && !SonoraPrefs.hasPromptedPermissions(context)) {
            requestAllPlayerPermissionsNow()
        }
    }

    val routeAppliedSnapshot by AudioRouteMonitor.appliedSnapshot.collectAsState()
    val audioCurrentDevice by AudioRouteMonitor.currentDevice.collectAsState()
    val audioConnectedDevices by AudioRouteMonitor.connectedDevices.collectAsState()
    val audioPreferredDeviceId by AudioRouteMonitor.preferredDeviceId.collectAsState()
    var loudnessJob by remember { mutableStateOf<Job?>(null) }
    val preloadedRemoteLoudness = remember { HashMap<String, Pair<Float?, Float?>>() }

    @OptIn(UnstableApi::class)
    suspend fun buildRemoteMediaItem(track: RemoteTrack): Triple<MediaItem, Float?, Float?> {
        val localEntry = withContext(Dispatchers.IO) {
            OfflineDownloadsStore.findLocal(context, track.provider, track.id)
        }
        val resolvedUri: Uri
        val resolvedMime: String?
        val customCacheKey: String?
        val lufs: Float?
        val peak: Float?
        if (localEntry != null) {
            resolvedUri = Uri.fromFile(File(localEntry.localPath))
            resolvedMime = localEntry.mimeType
            customCacheKey = null
            lufs = localEntry.loudnessLufs
            peak = localEntry.loudnessPeak
        } else {
            val cachedKey = if (settings.keepTracks) {
                withContext(Dispatchers.IO) {
                    SonoraMediaCache.findCachedPlaybackKey(
                        context,
                        track,
                        settings.streamQuality,
                        settings.subsonicFormat,
                        settings.subsonicBitrate,
                        settings.cacheGb,
                    )
                }
            } else {
                null
            }
            if (!canUseNetwork) {
                if (cachedKey == null) {
                    throw IllegalStateException(s2.offlineModeDetail)
                }
                resolvedUri = Uri.parse("https://sonora.cache/${track.provider}/${track.id}")
                resolvedMime = null
                customCacheKey = cachedKey
                lufs = null
                peak = null
            } else {
                val streamResult = runCatching {
                    withContext(Dispatchers.IO) {
                        resolveTrackStream(
                            track.id,
                            track.provider,
                            settings.streamQuality,
                            settings.subsonicFormat,
                            settings.subsonicBitrate.coerceAtLeast(0).toUInt(),
                        )
                    }
                }
                val streamInfo = streamResult.getOrNull()
                if (streamInfo != null) {
                    PlaybackService.registerStreamHeaders(streamInfo.url, streamInfo.headers)
                    resolvedUri = Uri.parse(streamInfo.url)
                    resolvedMime = streamInfo.mimeType
                    customCacheKey = SonoraMediaCache.cacheKeyFor(
                        track,
                        settings.streamQuality,
                        settings.subsonicFormat,
                        settings.subsonicBitrate,
                    )
                    lufs = streamInfo.loudnessLufs
                    peak = streamInfo.loudnessPeak
                } else if (cachedKey != null) {
                    resolvedUri = Uri.parse("https://sonora.cache/${track.provider}/${track.id}")
                    resolvedMime = null
                    customCacheKey = cachedKey
                    lufs = null
                    peak = null
                } else {
                    throw streamResult.exceptionOrNull()!!
                }
            }
        }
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
            .setUri(resolvedUri)
            .apply {
                resolvedMime
                    ?.takeIf { it.isNotBlank() }
                    ?.let { setMimeType(it) }
                if (!customCacheKey.isNullOrBlank()) {
                    setCustomCacheKey(customCacheKey)
                }
            }
            .setMediaMetadata(metadata)
            .build()
        return Triple(item, lufs, peak)
    }

    fun syncLocalTrackLoudness(uri: Uri?) {
        val raw = uri?.toString().orEmpty()
        if (!raw.startsWith("content://") && !raw.startsWith("file://")) return
        loudnessJob?.cancel()
        loudnessJob = scope.launch {
            val info = withContext(Dispatchers.IO) {
                runCatching {
                    val pfd = context.contentResolver.openFileDescriptor(uri!!, "r")
                        ?: return@runCatching null
                    val fd = try {
                        pfd.detachFd()
                    } catch (err: Throwable) {
                        runCatching { pfd.close() }
                        throw err
                    }
                    eqReadFdLoudness(fd)
                }.getOrNull()
            }
            withContext(Dispatchers.IO) {
                runCatching { eqSetTrackLoudness(dataDir, info?.lufs, info?.peak) }
            }
        }
    }

    LaunchedEffect(dataDir) {
        AudioRouteMonitor.ensureStarted(context, dataDir)
        val loaded = withContext(Dispatchers.IO) {
            runCatching { checkStorage(dataDir) }
            runCatching { eqSetNormalisation(dataDir, settings.normalizeLoudness) }
            val pl = runCatching { getPlaylists(dataDir) }.getOrDefault(emptyList())
            val signed = runCatching {
                getSignedInProviders(dataDir).mapTo(HashSet()) { it.provider }
            }.getOrDefault(emptySet())
            val eqOn = runCatching { eqGetState(dataDir).enabled }.getOrDefault(false)
            Triple(pl, signed, eqOn)
        }
        playlists = loaded.first
        signedInProviders = loaded.second
        eqEnabled = loaded.third
    }

    LaunchedEffect(routeAppliedSnapshot) {
        routeAppliedSnapshot?.let { eqEnabled = it.enabled }
    }

    fun checkForUpdates(force: Boolean = true) {
        if (updateStatus is AppUpdateStatus.Checking || updateStatus is AppUpdateStatus.Downloading) return
        if (!force && !shouldAutoCheckUpdates(context)) {
            cachedAvailableUpdate(context, appVersion)?.let { updateStatus = it }
            return
        }
        updateStatus = AppUpdateStatus.Checking
        scope.launch {
            val res = checkLatestRelease(appVersion)
            val resolved = if (res is AppUpdateStatus.Available) {
                val cached = cachedReleaseApk(context, res.release)
                if (cached != null) AppUpdateStatus.ReadyToInstall(res.release, cached) else res
            } else {
                res
            }
            saveUpdateCheckResult(context, resolved)
            updateStatus = resolved
        }
    }

    fun installOrDownloadUpdate() {
        val current = updateStatus
        if (current is AppUpdateStatus.ReadyToInstall && current.apkFile.isFile) {
            launchApkInstall(context, current.apkFile)
            return
        }
        val release = (current as? AppUpdateStatus.Available)?.release
            ?: (current as? AppUpdateStatus.ReadyToInstall)?.release
            ?: return
        val cached = cachedReleaseApk(context, release)
        if (cached != null) {
            updateStatus = AppUpdateStatus.ReadyToInstall(release, cached)
            launchApkInstall(context, cached)
            return
        }
        updateStatus = AppUpdateStatus.Downloading(release, 0f)
        scope.launch {
            val result = downloadReleaseApk(context, release) { progress ->
                updateStatus = AppUpdateStatus.Downloading(release, progress)
            }
            result.onSuccess { file ->
                updateStatus = AppUpdateStatus.ReadyToInstall(release, file)
                launchApkInstall(context, file)
            }.onFailure { err ->
                updateStatus = AppUpdateStatus.Available(release)
                Toast.makeText(
                    context,
                    err.localizedMessage ?: strings.updateStatusFailed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LaunchedEffect(settings.onboardingCompleted) {
        if (settings.onboardingCompleted && settings.autoCheckUpdates && updateStatus is AppUpdateStatus.Idle) {
            checkForUpdates(force = false)
        }
    }

    suspend fun commitFavoriteRemoval(pending: PendingFavoriteRemoval, restoreOnFailure: Boolean) {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                setProviderTrackFavorite(dataDir, pending.track.provider, pending.track.id, false)
            }
        }
        res.onFailure { err ->
            if (restoreOnFailure) {
                favoriteTrackKeys = favoriteTrackKeys + favoriteTrackKey(pending.track.provider, pending.track.id)
                if (pending.libraryIndex >= 0 &&
                    (pending.track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || pending.track.provider == "youtube") &&
                    activeProvider.slug == pending.track.provider &&
                    remoteLibraryTracks.none { it.id == pending.track.id && it.provider == pending.track.provider }
                ) {
                    val mutable = remoteLibraryTracks.toMutableList()
                    mutable.add(pending.libraryIndex.coerceIn(0, mutable.size), pending.track)
                    remoteLibraryTracks = mutable
                }
            }
            Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(pendingFavoriteRemoval?.id) {
        val current = pendingFavoriteRemoval ?: return@LaunchedEffect
        delay(4_500L)
        if (pendingFavoriteRemoval?.id == current.id) {
            pendingFavoriteRemoval = null
            commitFavoriteRemoval(current, restoreOnFailure = true)
        }
    }

    LaunchedEffect(likeToast?.id, likeDestDialogTrack) {
        val current = likeToast ?: return@LaunchedEffect
        if (likeDestDialogTrack != null) return@LaunchedEffect
        delay(4_500L)
        if (likeToast?.id == current.id) {
            likeToast = null
        }
    }

    fun showLikeBanner(
        track: RemoteTrack,
        destinationName: String,
        addedToStandardLikes: Boolean,
        alreadyPresent: Boolean = false,
    ) {
        likeToastSeq += 1L
        likeToast = LikeToastState(
            id = likeToastSeq,
            track = track,
            destinationName = destinationName,
            addedToStandardLikes = addedToStandardLikes,
            alreadyPresent = alreadyPresent,
        )
    }

    fun undoPendingFavoriteRemoval() {
        val current = pendingFavoriteRemoval ?: return
        pendingFavoriteRemoval = null
        val key = favoriteTrackKey(current.track.provider, current.track.id)
        favoriteTrackKeys = favoriteTrackKeys + key
        if (current.libraryIndex >= 0 &&
            (current.track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || current.track.provider == "youtube") &&
            activeProvider.slug == current.track.provider &&
            remoteLibraryTracks.none { it.id == current.track.id && it.provider == current.track.provider }
        ) {
            val mutable = remoteLibraryTracks.toMutableList()
            mutable.add(current.libraryIndex.coerceIn(0, mutable.size), current.track)
            remoteLibraryTracks = mutable
        }
    }

    fun applyDefaultLikeDestination(
        track: RemoteTrack,
        wasAddedToStandardLikes: Boolean,
        chosen: RemotePlaylist?,
    ) {
        val slug = activeProvider.slug
        val nextDest = chosen?.let { it.id to it.title }
        defaultLikePlaylist = nextDest
        SonoraPrefs.setDefaultLikePlaylist(context, slug, chosen?.id, chosen?.title)
        likeDestDialogTrack = null
        val key = favoriteTrackKey(track.provider, track.id)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    if (chosen != null) {
                        addTrackToRemotePlaylist(dataDir, track.provider, chosen.id, track.id)
                        if (wasAddedToStandardLikes) {
                            runCatching { setProviderTrackFavorite(dataDir, track.provider, track.id, false) }
                        }
                        runCatching { fetchProviderPlaylistTracks(dataDir, track.provider, chosen.id).map { it.id } }
                            .getOrNull()
                    } else {
                        if (!wasAddedToStandardLikes) {
                            setProviderTrackFavorite(dataDir, track.provider, track.id, true)
                        }
                        runCatching { fetchProviderFavoriteIds(dataDir, track.provider) }.getOrNull()
                    }
                }
            }
            res.onSuccess { updatedIds ->
                if (chosen != null && wasAddedToStandardLikes &&
                    (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
                    activeProvider.slug == track.provider
                ) {
                    remoteLibraryTracks = remoteLibraryTracks.filterNot {
                        it.id == track.id && it.provider == track.provider
                    }
                } else if (chosen == null && !wasAddedToStandardLikes &&
                    (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
                    activeProvider.slug == track.provider &&
                    remoteLibraryTracks.none { it.id == track.id && it.provider == track.provider }
                ) {
                    remoteLibraryTracks = listOf(track) + remoteLibraryTracks
                }
                if (updatedIds != null) {
                    favoriteTrackKeys = updatedIds.mapTo(HashSet()) { favoriteTrackKey(track.provider, it) } + key
                } else {
                    favoriteTrackKeys = favoriteTrackKeys + key
                }
                showLikeBanner(
                    track = track,
                    destinationName = chosen?.title ?: s2.likedSongsDefault,
                    addedToStandardLikes = chosen == null,
                )
            }.onFailure { err ->
                Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun toggleRemoteFavorite(track: RemoteTrack) {
        if (track.provider !in FAVORITE_PROVIDERS) return
        val key = favoriteTrackKey(track.provider, track.id)
        val wasLiked = key in favoriteTrackKeys
        val activeDest = defaultLikePlaylist?.takeIf { activeProvider.slug == track.provider }
        if (!wasLiked) {
            if (activeDest == null &&
                pendingFavoriteRemoval?.track?.let { it.provider == track.provider && it.id == track.id } == true
            ) {
                undoPendingFavoriteRemoval()
                showLikeBanner(
                    track = track,
                    destinationName = s2.likedSongsDefault,
                    addedToStandardLikes = true,
                )
                return
            }
            favoriteTrackKeys = favoriteTrackKeys + key
            if (activeDest == null) {
                val addedToLibrary = (track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") &&
                    activeProvider.slug == track.provider &&
                    remoteLibraryTracks.none { it.id == track.id && it.provider == track.provider }
                if (addedToLibrary) {
                    remoteLibraryTracks = listOf(track) + remoteLibraryTracks
                }
                showLikeBanner(
                    track = track,
                    destinationName = s2.likedSongsDefault,
                    addedToStandardLikes = true,
                )
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            setProviderTrackFavorite(dataDir, track.provider, track.id, true)
                        }
                    }
                    res.onFailure { err ->
                        favoriteTrackKeys = favoriteTrackKeys - key
                        if (likeToast?.track?.id == track.id && likeToast?.track?.provider == track.provider) {
                            likeToast = null
                        }
                        if (addedToLibrary) {
                            remoteLibraryTracks = remoteLibraryTracks.filterNot {
                                it.id == track.id && it.provider == track.provider
                            }
                        }
                        Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                showLikeBanner(
                    track = track,
                    destinationName = activeDest.second,
                    addedToStandardLikes = false,
                )
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            addTrackToRemotePlaylist(dataDir, track.provider, activeDest.first, track.id)
                        }
                    }
                    res.onFailure { err ->
                        favoriteTrackKeys = favoriteTrackKeys - key
                        if (likeToast?.track?.id == track.id && likeToast?.track?.provider == track.provider) {
                            likeToast = null
                        }
                        Toast.makeText(context, formatSonoraError(err, strings), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } else if (activeDest != null) {
            showLikeBanner(
                track = track,
                destinationName = activeDest.second,
                addedToStandardLikes = false,
                alreadyPresent = true,
            )
        } else {
            likeToast = null
            favoriteTrackKeys = favoriteTrackKeys - key
            val idx = if ((track.provider in LIBRARY_IS_FAVORITES_PROVIDERS || track.provider == "youtube") && activeProvider.slug == track.provider) {
                remoteLibraryTracks.indexOfFirst { it.id == track.id && it.provider == track.provider }
            } else {
                -1
            }
            if (idx >= 0) {
                remoteLibraryTracks = remoteLibraryTracks.filterNot { it.id == track.id && it.provider == track.provider }
            }
            val previousPending = pendingFavoriteRemoval
            if (previousPending != null) {
                scope.launch {
                    commitFavoriteRemoval(previousPending, restoreOnFailure = false)
                }
            }
            pendingRemovalSeq += 1L
            pendingFavoriteRemoval = PendingFavoriteRemoval(
                id = pendingRemovalSeq,
                track = track,
                libraryIndex = idx,
            )
        }
    }

    LaunchedEffect(activeProvider.slug, isOnlineAuthorized) {
        pendingFavoriteRemoval?.let { pending ->
            pendingFavoriteRemoval = null
            scope.launch { commitFavoriteRemoval(pending, restoreOnFailure = false) }
        }
        likeToast = null
        likeDestDialogTrack = null
        defaultLikePlaylist = SonoraPrefs.getDefaultLikePlaylist(context, activeProvider.slug)
        favoriteTrackKeys = emptySet()
        remoteLibraryTracks = emptyList()
        remotePlaylists = emptyList()
        remoteSearchResults = RemoteSearchResults(emptyList(), emptyList(), emptyList(), emptyList())
        remoteSearchTab = RemoteSearchTab.Tracks
        remoteError = null
        if (!isOnlineAuthorized) {
            remoteLoading = false
            remotePlaylistsLoading = false
            remoteSearching = false
        }
    }

    LaunchedEffect(isRemoteMode) {
        searchQuery = ""
        searchExpanded = false
        if (isRemoteMode) {
            detailStack = emptyList()
        }
    }

    LaunchedEffect(activeProvider.slug, settings.offlineMode) {
        isLocalFallback = isOnlineAuthorized && !settings.offlineMode && !isNetworkOnline
    }

    LaunchedEffect(isOnlineAuthorized, isNetworkOnline, settings.offlineMode) {
        if (!isOnlineAuthorized || settings.offlineMode) {
            isLocalFallback = false
        } else if (!isNetworkOnline) {
            isLocalFallback = true
        }
    }

    LaunchedEffect(showingOnlineLibrary) {
        if (!showingOnlineLibrary) {
            remoteLoading = false
            remotePlaylistsLoading = false
            remoteSearching = false
            remoteError = null
        }
    }

    LaunchedEffect(dataDir, activeProvider.slug, showingOnlineLibrary, remoteRefreshNonce) {
        if (!showingOnlineLibrary) return@LaunchedEffect
        remoteLoading = true
        remotePlaylistsLoading = true
        remoteError = null
        val libDeferred = scope.async(Dispatchers.IO) {
            runCatching { fetchProviderLibrary(dataDir, activeProvider.slug) }
        }
        val playlistsDeferred = scope.async(Dispatchers.IO) {
            runCatching { fetchProviderPlaylists(dataDir, activeProvider.slug) }
        }
        val initialLikeDest = SonoraPrefs.getDefaultLikePlaylist(context, activeProvider.slug)
        val favIdsDeferred = if (initialLikeDest != null) {
            scope.async(Dispatchers.IO) {
                runCatching {
                    fetchProviderPlaylistTracks(dataDir, activeProvider.slug, initialLikeDest.first).map { it.id }
                }
            }
        } else if (activeProvider.slug in FAVORITE_PROVIDERS && activeProvider.slug !in LIBRARY_IS_FAVORITES_PROVIDERS) {
            scope.async(Dispatchers.IO) {
                runCatching { fetchProviderFavoriteIds(dataDir, activeProvider.slug) }
            }
        } else {
            null
        }
        val libResult = try {
            withTimeoutOrNull(12_000L) { libDeferred.await() }
        } catch (ce: CancellationException) {
            libDeferred.cancel()
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            throw ce
        }
        if (libResult == null) {
            libDeferred.cancel()
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            remoteLoading = false
            remotePlaylistsLoading = false
            if (!settings.offlineMode) {
                isLocalFallback = true
            } else {
                remoteError = strings.remoteLoading
            }
            return@LaunchedEffect
        }
        val libFailure = libResult.exceptionOrNull()
        if (libFailure != null) {
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            val msg = formatSonoraError(libFailure, strings)
            remoteLoading = false
            remotePlaylistsLoading = false
            if (!settings.offlineMode && isRemoteConnectivityFailure(libFailure)) {
                if (remoteLibraryTracks.isNotEmpty()) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                isLocalFallback = true
            } else {
                remoteError = msg
                if (remoteLibraryTracks.isNotEmpty()) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
            return@LaunchedEffect
        }
        val fetchedTracks = libResult.getOrDefault(emptyList())
        remoteLibraryTracks = fetchedTracks
        if (initialLikeDest == null && activeProvider.slug in LIBRARY_IS_FAVORITES_PROVIDERS) {
            favoriteTrackKeys = fetchedTracks.mapTo(HashSet()) { favoriteTrackKey(it.provider, it.id) }
        }
        remoteLoading = false
        val playlistsResult = try {
            withTimeoutOrNull(8_000L) { playlistsDeferred.await() }
        } catch (ce: CancellationException) {
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            throw ce
        }
        if (playlistsResult == null) {
            playlistsDeferred.cancel()
            favIdsDeferred?.cancel()
            remotePlaylistsLoading = false
            if (fetchedTracks.isEmpty() && !settings.offlineMode) {
                isLocalFallback = true
            }
            return@LaunchedEffect
        }
        playlistsResult.onSuccess { fetchedPlaylists ->
            remotePlaylists = fetchedPlaylists
        }.onFailure { err ->
            if (fetchedTracks.isEmpty() && !settings.offlineMode && isRemoteConnectivityFailure(err)) {
                isLocalFallback = true
            }
        }
        remotePlaylistsLoading = false
        if (favIdsDeferred != null) {
            val favResult = try {
                withTimeoutOrNull(8_000L) { favIdsDeferred.await() }
            } catch (ce: CancellationException) {
                favIdsDeferred.cancel()
                throw ce
            }
            if (favResult == null) {
                favIdsDeferred.cancel()
            } else {
                favResult.onSuccess { ids ->
                    favoriteTrackKeys = ids.mapTo(HashSet()) { favoriteTrackKey(activeProvider.slug, it) }
                }
            }
        }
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
            remoteSearchResults = RemoteSearchResults(emptyList(), emptyList(), emptyList(), emptyList())
            remoteSearchTab = RemoteSearchTab.Tracks
            remoteSearching = false
            return@LaunchedEffect
        }
        delay(400L)
        remoteSearching = true
        remoteError = null
        val result = withContext(Dispatchers.IO) {
            runCatching { searchProvider(dataDir, activeProvider.slug, trimmed) }
        }
        result.onSuccess { fetched ->
            remoteSearchResults = fetched
        }.onFailure { err ->
            val msg = formatSonoraError(err, strings)
            remoteError = msg
            val hasResults = remoteSearchResults.tracks.isNotEmpty() ||
                remoteSearchResults.albums.isNotEmpty() ||
                remoteSearchResults.artists.isNotEmpty() ||
                remoteSearchResults.playlists.isNotEmpty()
            if (hasResults) {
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

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var attachedController: MediaController? = null

        fun syncPlaybackState(mc: MediaController) {
            isPlaying = mc.isPlaying
            val currentItem = mc.currentMediaItem
            nowPlaying = currentItem?.toNowPlaying()
            syncLocalTrackLoudness(currentItem?.localConfiguration?.uri)
            positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
            durationMs = mc.duration.takeIf { it > 0L } ?: 0L
            shuffleEnabled = mc.shuffleModeEnabled
            repeatMode = mc.repeatMode
            localQueueVersionState.intValue++
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                attachedController?.let { mc ->
                    positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
                    durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                attachedController?.let { mc ->
                    durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                    positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
                }
                if (playbackState == Player.STATE_READY && activeRemoteQueue.isNotEmpty()) {
                    lastAutoRetriedRemoteKey = null
                }
                if (playbackState == Player.STATE_ENDED) {
                    remoteEndedNonce++
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                localQueueVersionState.intValue++
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                nowPlaying = mediaItem?.toNowPlaying()
                scrobbleTransitionNonce++
                localQueueVersionState.intValue++
                if (mediaItem != null) {
                    val remoteActive = activeRemoteQueue.isNotEmpty()
                    val transitionedForward = (attachedController?.currentMediaItemIndex ?: 0) > 0
                    if (remoteActive &&
                        (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                            reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) &&
                        (transitionedForward || activeRemoteQueue.getOrNull(activeRemoteIndex)?.id != mediaItem.mediaId)
                    ) {
                        val candidateNext = (activeRemoteIndex + 1).takeIf { it in activeRemoteQueue.indices }
                        val nextIdx = when {
                            candidateNext != null && activeRemoteQueue[candidateNext].id == mediaItem.mediaId -> candidateNext
                            activeRemoteQueue.firstOrNull()?.id == mediaItem.mediaId && repeatMode == Player.REPEAT_MODE_ALL -> 0
                            else -> activeRemoteQueue.indexOfFirst { it.id == mediaItem.mediaId }
                        }
                        if (nextIdx in activeRemoteQueue.indices) {
                            activeRemoteIndex = nextIdx
                            val track = activeRemoteQueue[nextIdx]
                            val loudness = preloadedRemoteLoudness.remove(track.id)
                            loudnessJob?.cancel()
                            loudnessJob = scope.launch(Dispatchers.IO) {
                                runCatching { eqSetTrackLoudness(dataDir, loudness?.first, loudness?.second) }
                            }
                            attachedController?.let { mc ->
                                val curIdx = mc.currentMediaItemIndex
                                if (curIdx > 0 && curIdx <= mc.mediaItemCount) {
                                    runCatching { mc.removeMediaItems(0, curIdx) }
                                }
                            }
                            val cacheKey = "remote:${track.provider}:${track.id}"
                            playedRemoteCache = playedRemoteCache + (cacheKey to track)
                            recordPlayHistory(
                                id = track.id,
                                uri = cacheKey,
                                title = track.title,
                                artist = track.artist,
                                album = track.album,
                                artworkUri = track.artworkUrl.orEmpty(),
                                durationMs = track.durationMs.toLong(),
                                provider = track.provider,
                            )
                        }
                    } else if (!remoteActive) {
                        val rawUri = mediaItem.localConfiguration?.uri?.toString().orEmpty()
                        if (rawUri.startsWith("content://") || rawUri.startsWith("file://")) {
                            syncLocalTrackLoudness(mediaItem.localConfiguration?.uri)
                            val matchedLocal = currentTrackByUri[rawUri]
                                ?: currentTrackById[mediaItem.mediaId]
                                ?: tracks.firstOrNull {
                                    it.contentUri.toString() == rawUri || it.id.toString() == mediaItem.mediaId
                                }
                            recordPlayHistory(
                                id = mediaItem.mediaId,
                                uri = rawUri,
                                title = matchedLocal?.title ?: mediaItem.mediaMetadata.title?.toString().orEmpty(),
                                artist = matchedLocal?.artist ?: mediaItem.mediaMetadata.artist?.toString().orEmpty(),
                                album = matchedLocal?.album ?: mediaItem.mediaMetadata.albumTitle?.toString().orEmpty(),
                                artworkUri = (matchedLocal?.albumArtUri ?: mediaItem.mediaMetadata.artworkUri)?.toString().orEmpty(),
                                durationMs = matchedLocal?.durationMs ?: 0L,
                                provider = "local",
                            )
                        }
                    }
                }
                attachedController?.let { mc ->
                    positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
                    durationMs = mc.duration.takeIf { it > 0L } ?: 0L
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                positionMsState.longValue = newPosition.positionMs.coerceAtLeast(0L)
            }

            override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                if (activeRemoteQueue.isEmpty()) {
                    shuffleEnabled = enabled
                }
            }

            override fun onRepeatModeChanged(mode: Int) {
                repeatMode = mode
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("SonoraPlayer", "Playback error: ${error.errorCodeName} (${error.errorCode})", error)
                val track = activeRemoteQueue.getOrNull(activeRemoteIndex)
                val retryKey = track?.let { "${it.provider}:${it.id}:$activeRemoteIndex" }
                val isRetryableError = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_REMOTE_ERROR ||
                    error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
                if (retryKey != null && isRetryableError && lastAutoRetriedRemoteKey != retryKey) {
                    lastAutoRetriedRemoteKey = retryKey
                    remoteRetryNonce++
                    return
                }
                val detail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: error.localizedMessage
                    ?: "Playback failed"
                Toast.makeText(
                    context,
                    detail,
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
        positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
        durationMs = mc.duration.takeIf { it > 0L } ?: 0L
        while (isPlaying) {
            delay(250L)
            positionMsState.longValue = mc.currentPosition.coerceAtLeast(0L)
            durationMs = mc.duration.takeIf { it > 0L } ?: 0L
        }
    }

    LaunchedEffect(nowPlaying) {
        if (nowPlaying == null) {
            showNowPlaying = false
            showQueue = false
        }
    }

    LaunchedEffect(canUseNetwork, dataDir) {
        if (canUseNetwork) {
            withContext(Dispatchers.IO) {
                runCatching { scrobbleFlushBacklog(dataDir) }
            }
        }
    }

    val currentScrobbleMediaId = nowPlaying?.mediaId
    LaunchedEffect(currentScrobbleMediaId, scrobbleTransitionNonce) {
        val prevInput = scrobbleRuntime.input
        val prevPlayedMs = scrobbleRuntime.playedMs
        val prevProvider = scrobbleRuntime.providerSlug
        val prevSubmitted = scrobbleRuntime.submitted
        if (prevInput != null && !prevSubmitted && prevPlayedMs > 0L && prevProvider !in settings.scrobbleProvidersDisabled) {
            scope.launch(Dispatchers.IO) {
                runCatching { scrobbleSubmitPlay(dataDir, prevInput, prevPlayedMs.toULong()) }
            }
        }

        val currentNp = nowPlaying
        if (currentNp == null) {
            scrobbleRuntime.key = null
            scrobbleRuntime.providerSlug = "local"
            scrobbleRuntime.input = null
            scrobbleRuntime.playedMs = 0L
            scrobbleRuntime.submitted = false
            scope.launch(Dispatchers.IO) {
                runCatching { scrobbleStopped(dataDir) }
            }
            return@LaunchedEffect
        }

        val remoteMatch = activeRemoteQueue.getOrNull(activeRemoteIndex)?.takeIf { it.id == currentNp.mediaId }
        val localMatch = if (remoteMatch == null) {
            trackById[currentNp.mediaId] ?: trackByUri[currentNp.mediaId]
        } else {
            null
        }
        val nextProvider = remoteMatch?.provider ?: "local"
        val nextDurationMs = when {
            remoteMatch != null && remoteMatch.durationMs > 0uL -> remoteMatch.durationMs.toLong()
            localMatch != null && localMatch.durationMs > 0L -> localMatch.durationMs
            durationMs > 0L -> durationMs
            else -> 0L
        }
        val nextInput = ScrobbleTrackInput(
            title = (remoteMatch?.title ?: localMatch?.title ?: currentNp.title).trim(),
            artist = (remoteMatch?.artist ?: localMatch?.artist ?: currentNp.artist).trim(),
            album = (remoteMatch?.album ?: localMatch?.album ?: currentNp.album).trim().ifBlank { null },
            durationMs = nextDurationMs.coerceAtLeast(0L).toULong(),
            startedAtSecs = System.currentTimeMillis() / 1000L,
            isrc = null,
        )
        scrobbleRuntime.key = "$nextProvider:${currentNp.mediaId}"
        scrobbleRuntime.providerSlug = nextProvider
        scrobbleRuntime.input = nextInput
        scrobbleRuntime.playedMs = 0L
        scrobbleRuntime.submitted = false
        if (nextProvider !in settings.scrobbleProvidersDisabled &&
            nextInput.title.isNotEmpty() &&
            nextInput.artist.isNotEmpty()
        ) {
            scope.launch(Dispatchers.IO) {
                runCatching { scrobbleNowPlaying(dataDir, nextInput, 0uL) }
            }
        }
        if (nextProvider == "youtube" && canUseNetwork) {
            val ytVideoId = currentNp.mediaId
            scope.launch(Dispatchers.IO) {
                runCatching { reportYoutubePlay(dataDir, ytVideoId) }
            }
        }
    }

    LaunchedEffect(isPlaying, currentScrobbleMediaId, scrobbleTransitionNonce, settings.scrobbleProvidersDisabled) {
        if (!isPlaying || scrobbleRuntime.input == null) return@LaunchedEffect
        while (isPlaying) {
            delay(1_000L)
            val currentInput = scrobbleRuntime.input ?: break
            val resolvedDurMs = if (currentInput.durationMs > 0uL) currentInput.durationMs.toLong() else durationMs
            val updatedInput = if (currentInput.durationMs == 0uL && resolvedDurMs > 0L) {
                currentInput.copy(durationMs = resolvedDurMs.toULong())
            } else {
                currentInput
            }
            scrobbleRuntime.input = updatedInput
            scrobbleRuntime.playedMs += 1_000L
            val playedSecs = scrobbleRuntime.playedMs / 1_000L
            val durSecs = updatedInput.durationMs.toLong() / 1_000L
            val ready = if (durSecs >= 120L) {
                playedSecs >= 240L || playedSecs * 2L >= durSecs
            } else {
                durSecs >= 30L && playedSecs + 3L >= durSecs
            }
            if (!scrobbleRuntime.submitted &&
                ready &&
                scrobbleRuntime.providerSlug !in settings.scrobbleProvidersDisabled
            ) {
                scrobbleRuntime.submitted = true
                val submitPlayedMs = scrobbleRuntime.playedMs
                scope.launch(Dispatchers.IO) {
                    runCatching { scrobbleSubmitPlay(dataDir, updatedInput, submitPlayedMs.toULong()) }
                }
            }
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

    var sponsorSegments by remember { mutableStateOf<List<SponsorBlockSegment>>(emptyList()) }
    var lastSkippedSegmentKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        activeRemoteTrack?.id,
        activeRemoteTrack?.provider,
        settings.sponsorblock,
        canUseNetwork,
    ) {
        val current = activeRemoteTrack
        lastSkippedSegmentKey = null
        if (current == null || current.provider != "youtube" || !settings.sponsorblock || !canUseNetwork) {
            sponsorSegments = emptyList()
            return@LaunchedEffect
        }
        val fetched = withContext(Dispatchers.IO) {
            runCatching { fetchSponsorblockSegments(current.id) }.getOrDefault(emptyList())
        }
        if (activeRemoteQueue.getOrNull(activeRemoteIndex)?.id == current.id) {
            sponsorSegments = fetched
        }
    }

    val validSponsorSegments = remember(sponsorSegments, durationMs) {
        if (durationMs <= 0L) {
            emptyList()
        } else {
            sponsorSegments.filter { seg ->
                seg.endMs > seg.startMs &&
                    abs(seg.videoDurationMs.toLong() - durationMs) <= 2_000L
            }
        }
    }

    val sponsorSkipRanges = remember(validSponsorSegments, durationMs) {
        if (durationMs <= 0L) {
            emptyList()
        } else {
            val dur = durationMs.toFloat()
            validSponsorSegments.map { seg ->
                (seg.startMs.toFloat() / dur).coerceIn(0f, 1f) to
                    (seg.endMs.toFloat() / dur).coerceIn(0f, 1f)
            }
        }
    }

    LaunchedEffect(validSponsorSegments, isPlaying, activeRemoteTrack?.id, durationMs) {
        if (!isPlaying || validSponsorSegments.isEmpty()) return@LaunchedEffect
        val trackId = activeRemoteTrack?.id ?: return@LaunchedEffect
        val mc = controller ?: return@LaunchedEffect
        snapshotFlow { positionMsState.longValue }.collect { currentPos ->
            val hit = validSponsorSegments.firstOrNull { seg ->
                currentPos >= seg.startMs.toLong() && currentPos < seg.endMs.toLong()
            }
            if (hit == null) {
                lastSkippedSegmentKey = null
            } else {
                val key = "$trackId:${hit.startMs}:${hit.endMs}"
                if (lastSkippedSegmentKey != key) {
                    lastSkippedSegmentKey = key
                    val targetMs = if (durationMs > 0L) hit.endMs.toLong().coerceAtMost(durationMs) else hit.endMs.toLong()
                    mc.seekTo(targetMs)
                    positionMsState.longValue = targetMs
                }
            }
        }
    }

    fun playQueue(
        queue: List<LocalTrack>,
        startIndex: Int,
        toggleIfCurrent: Boolean = false,
    ) {
        val mediaController = controller ?: return
        if (queue.isEmpty() || startIndex !in queue.indices) return
        if (toggleIfCurrent &&
            activeRemoteQueue.isEmpty() &&
            mediaController.mediaItemCount > 0 &&
            nowPlaying?.mediaId == queue[startIndex].id.toString()
        ) {
            if (mediaController.isPlaying) {
                mediaController.pause()
            } else {
                if (mediaController.playbackState == Player.STATE_ENDED) {
                    mediaController.seekTo(0L)
                }
                mediaController.play()
            }
            return
        }
        remotePlayJob?.cancel()
        localQueueFillJob?.cancel()
        resolvingRemoteTrackId = null
        activeRemoteQueue = emptyList()
        remoteBaseQueue = emptyList()
        activeRemoteIndex = -1
        upNextSeedId = null
        upNextTracks = emptyList()
        if (queue.size <= 16) {
            val items = queue.map { it.toMediaItem() }
            mediaController.setMediaItems(items, startIndex, 0L)
            mediaController.prepare()
            mediaController.play()
            localQueueVersionState.intValue++
        } else {
            mediaController.setMediaItem(queue[startIndex].toMediaItem())
            mediaController.prepare()
            mediaController.play()
            localQueueVersionState.intValue++
            localQueueFillJob = scope.launch {
                val before = if (startIndex > 0) {
                    withContext(Dispatchers.Default) {
                        queue.subList(0, startIndex).map { it.toMediaItem() }
                    }
                } else {
                    emptyList()
                }
                val after = if (startIndex + 1 < queue.size) {
                    withContext(Dispatchers.Default) {
                        queue.subList(startIndex + 1, queue.size).map { it.toMediaItem() }
                    }
                } else {
                    emptyList()
                }
                after.chunked(120).forEach { chunk ->
                    mediaController.addMediaItems(chunk)
                    yield()
                }
                var insertOffset = 0
                before.chunked(120).forEach { chunk ->
                    mediaController.addMediaItems(insertOffset, chunk)
                    insertOffset += chunk.size
                    yield()
                }
                localQueueVersionState.intValue++
            }
        }
    }

    fun playQueueShuffled(queue: List<LocalTrack>) {
        val mediaController = controller ?: return
        if (queue.isEmpty()) return
        mediaController.shuffleModeEnabled = true
        playQueue(queue, queue.indices.random())
    }

    fun playRemoteTrack(
        queue: List<RemoteTrack>,
        startIndex: Int,
        preserveBase: Boolean = false,
        toggleIfCurrent: Boolean = false,
        baseQueueOverride: List<RemoteTrack>? = null,
        enableShuffle: Boolean? = null,
    ) {
        val mediaController = controller ?: return
        if (queue.isEmpty() || startIndex !in queue.indices) return
        val track = queue[startIndex]
        if (toggleIfCurrent) {
            if (resolvingRemoteTrackId == track.id && remotePlayJob?.isActive == true) {
                return
            }
            val currentRemote = activeRemoteQueue.getOrNull(activeRemoteIndex)
            if (currentRemote != null &&
                currentRemote.id == track.id &&
                currentRemote.provider == track.provider &&
                nowPlaying?.mediaId == track.id &&
                mediaController.mediaItemCount > 0
            ) {
                if (mediaController.isPlaying) {
                    mediaController.pause()
                } else {
                    if (mediaController.playbackState == Player.STATE_ENDED) {
                        mediaController.seekTo(0L)
                    }
                    mediaController.play()
                }
                return
            }
        }
        remotePlayJob?.cancel()
        localQueueFillJob?.cancel()
        val nextActiveQueue = if (!preserveBase && baseQueueOverride == null && remoteShuffleEnabled && queue.size > 2) {
            val head = queue.take(startIndex + 1)
            val tail = queue.drop(startIndex + 1).shuffled()
            head + tail
        } else {
            queue
        }
        resolvingRemoteTrackId = track.id
        lateinit var launched: Job
        launched = scope.launch {
            try {
                val (item, lufs, peak) = buildRemoteMediaItem(track)
                loudnessJob?.cancel()
                withContext(Dispatchers.IO) {
                    runCatching {
                        eqSetTrackLoudness(dataDir, lufs, peak)
                    }
                }
                preloadedRemoteLoudness.clear()
                if (enableShuffle != null) {
                    remoteShuffleEnabled = enableShuffle
                }
                if (baseQueueOverride != null) {
                    remoteBaseQueue = baseQueueOverride
                } else if (!preserveBase) {
                    remoteBaseQueue = queue
                }
                activeRemoteQueue = nextActiveQueue
                activeRemoteIndex = startIndex
                mediaController.setMediaItem(item)
                mediaController.prepare()
                mediaController.play()
                val cacheKey = "remote:${track.provider}:${track.id}"
                playedRemoteCache = playedRemoteCache + (cacheKey to track)
                recordPlayHistory(
                    id = track.id,
                    uri = cacheKey,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    artworkUri = track.artworkUrl.orEmpty(),
                    durationMs = track.durationMs.toLong(),
                    provider = track.provider,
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

    fun playRemoteQueueShuffled(queue: List<RemoteTrack>) {
        if (queue.isEmpty()) return
        val startIndex = queue.indices.random()
        val picked = queue[startIndex]
        val remaining = queue.filterIndexed { idx, _ -> idx != startIndex }.shuffled()
        playRemoteTrack(
            queue = listOf(picked) + remaining,
            startIndex = 0,
            preserveBase = true,
            baseQueueOverride = queue,
            enableShuffle = true,
        )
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
                playRemoteTrack(
                    queue = extended,
                    startIndex = extended.lastIndex,
                    preserveBase = true,
                    baseQueueOverride = remoteBaseQueue + similar,
                )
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

    val remoteQueueState = rememberUpdatedState(activeRemoteQueue)
    val remoteIndexState = rememberUpdatedState(activeRemoteIndex)
    val remoteShuffleState = rememberUpdatedState(remoteShuffleEnabled)
    val repeatModeState = rememberUpdatedState(repeatMode)
    val upNextTracksState = rememberUpdatedState(upNextTracks)
    val onSkipNextState = rememberUpdatedState(::skipNextTrack)
    val onSkipPreviousState = rememberUpdatedState(::skipPreviousTrack)
    val onToggleShuffleState = rememberUpdatedState(::toggleShuffle)

    DisposableEffect(controller) {
        if (controller == null) return@DisposableEffect onDispose {}
        val delegate = object : RemoteTransportDelegate {
            override fun hasRemoteQueue(): Boolean = remoteQueueState.value.isNotEmpty()
            override fun canSkipNext(): Boolean {
                val q = remoteQueueState.value
                val idx = remoteIndexState.value
                if (q.isEmpty()) return false
                if (idx + 1 in q.indices) return true
                if (repeatModeState.value == Player.REPEAT_MODE_ALL) return true
                return upNextTracksState.value.any { sim -> q.none { it.id == sim.id } }
            }
            override fun canSkipPrevious(): Boolean {
                val q = remoteQueueState.value
                val idx = remoteIndexState.value
                return q.isNotEmpty() && (idx - 1 in q.indices)
            }
            override fun isRemoteShuffleEnabled(): Boolean = remoteShuffleState.value
            override fun onSkipNext() = onSkipNextState.value()
            override fun onSkipPrevious() = onSkipPreviousState.value()
            override fun onToggleShuffle() = onToggleShuffleState.value()
        }
        PlaybackService.setRemoteTransportDelegate(delegate)
        onDispose {
            PlaybackService.setRemoteTransportDelegate(null)
        }
    }

    LaunchedEffect(
        controller,
        activeRemoteQueue,
        activeRemoteIndex,
        remoteShuffleEnabled,
        repeatMode,
        upNextTracks,
    ) {
        if (controller != null) {
            PlaybackService.notifyRemoteTransportChanged()
        }
    }

    fun dismissActiveTrack() {
        remotePlayJob?.cancel()
        remotePlayJob = null
        localQueueFillJob?.cancel()
        localQueueFillJob = null
        resolvingRemoteTrackId = null
        activeRemoteQueue = emptyList()
        remoteBaseQueue = emptyList()
        activeRemoteIndex = -1
        upNextSeedId = null
        upNextTracks = emptyList()
        upNextLoading = false
        showNowPlaying = false
        showNowPlayingLyrics = false
        showQueue = false
        isPlaying = false
        nowPlaying = null
        positionMsState.longValue = 0L
        durationMs = 0L
        controller?.let { mc ->
            mc.stop()
            mc.clearMediaItems()
            localQueueVersionState.intValue++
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
        localQueueVersionState.intValue++
        Toast.makeText(context, strings.addedPlayNextToast(track.title), Toast.LENGTH_SHORT).show()
    }

    fun addToQueueLocal(track: LocalTrack) {
        val mc = controller ?: return
        if (activeRemoteQueue.isNotEmpty() || mc.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
            return
        }
        mc.addMediaItem(track.toMediaItem())
        localQueueVersionState.intValue++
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
        val playJob = remotePlayJob
        scope.launch {
            val station = withContext(Dispatchers.IO) {
                runCatching { fetchUpNextTracks(dataDir, track.provider, track.id) }
                    .getOrDefault(emptyList())
            }
            playJob?.join()
            val currentJob = remotePlayJob
            if (station.isNotEmpty() &&
                (currentJob == null || currentJob === playJob) &&
                activeRemoteQueue.getOrNull(activeRemoteIndex)?.id == track.id
            ) {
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

    LaunchedEffect(
        controller,
        activeRemoteQueue,
        activeRemoteIndex,
        repeatMode,
        isPlaying,
        resolvingRemoteTrackId,
    ) {
        val mc = controller ?: return@LaunchedEffect
        if (activeRemoteQueue.isEmpty()) return@LaunchedEffect
        val expectedCount = mc.currentMediaItemIndex + 1
        if (repeatMode == Player.REPEAT_MODE_ONE) {
            if (expectedCount >= 0 && mc.mediaItemCount > expectedCount) {
                runCatching { mc.removeMediaItems(expectedCount, mc.mediaItemCount) }
            }
            return@LaunchedEffect
        }
        val nextIdx = when {
            activeRemoteIndex + 1 in activeRemoteQueue.indices -> activeRemoteIndex + 1
            repeatMode == Player.REPEAT_MODE_ALL && activeRemoteQueue.size > 1 -> 0
            else -> {
                if (expectedCount >= 0 && mc.mediaItemCount > expectedCount) {
                    runCatching { mc.removeMediaItems(expectedCount, mc.mediaItemCount) }
                }
                return@LaunchedEffect
            }
        }
        val nextTrack = activeRemoteQueue[nextIdx]
        if (expectedCount >= 0 && mc.mediaItemCount > expectedCount) {
            val queuedNext = runCatching { mc.getMediaItemAt(expectedCount).mediaId }.getOrNull()
            if (queuedNext == nextTrack.id) {
                return@LaunchedEffect
            }
            runCatching { mc.removeMediaItems(expectedCount, mc.mediaItemCount) }
        }
        if (!isPlaying || resolvingRemoteTrackId != null) return@LaunchedEffect
        delay(1_500L)
        val built = runCatching { buildRemoteMediaItem(nextTrack) }.getOrNull() ?: return@LaunchedEffect
        if (!isPlaying ||
            resolvingRemoteTrackId != null ||
            repeatMode == Player.REPEAT_MODE_ONE ||
            activeRemoteQueue.getOrNull(nextIdx)?.id != nextTrack.id
        ) {
            return@LaunchedEffect
        }
        val currentExpected = mc.currentMediaItemIndex + 1
        if (currentExpected <= 0 || mc.mediaItemCount != currentExpected) {
            return@LaunchedEffect
        }
        preloadedRemoteLoudness[nextTrack.id] = built.second to built.third
        runCatching { mc.addMediaItem(built.first) }
    }

    LaunchedEffect(remoteEndedNonce) {
        if (remoteEndedNonce == 0) return@LaunchedEffect
        if (PlaybackService.consumeSleepEndOfTrackStop()) return@LaunchedEffect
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
                    playRemoteTrack(
                        queue = extended,
                        startIndex = extended.lastIndex,
                        preserveBase = true,
                        baseQueueOverride = remoteBaseQueue + similar,
                    )
                }
            }
        }
    }

    LaunchedEffect(remoteRetryNonce) {
        if (remoteRetryNonce == 0) return@LaunchedEffect
        activeRemoteQueue.getOrNull(activeRemoteIndex) ?: return@LaunchedEffect
        playRemoteTrack(activeRemoteQueue, activeRemoteIndex, preserveBase = true)
    }

    fun refreshPlaylists() {
        scope.launch {
            playlists = withContext(Dispatchers.IO) {
                runCatching { getPlaylists(dataDir) }.getOrDefault(playlists)
            }
        }
    }

    fun downloadRemoteTrack(track: RemoteTrack) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                OfflineDownloadsStore.downloadTrack(
                    context = context,
                    track = track,
                    streamQuality = settings.streamQuality,
                    transcodeFormat = settings.subsonicFormat,
                    transcodeBitrate = settings.subsonicBitrate,
                )
            }
            result.onFailure { err ->
                if (err !is CancellationException) {
                    Toast.makeText(
                        context,
                        formatSonoraError(err, strings),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    fun downloadRemoteTracks(tracks: List<RemoteTrack>) {
        if (tracks.isEmpty()) return
        val batchEpoch = OfflineDownloadsStore.currentBatchEpoch()
        scope.launch {
            val firstFailure = withContext(Dispatchers.IO) {
                var failure: Throwable? = null
                for (track in tracks) {
                    if (OfflineDownloadsStore.currentBatchEpoch() != batchEpoch) break
                    if (OfflineDownloadsStore.findLocal(context, track.provider, track.id) == null) {
                        val res = OfflineDownloadsStore.downloadTrack(
                            context = context,
                            track = track,
                            streamQuality = settings.streamQuality,
                            transcodeFormat = settings.subsonicFormat,
                            transcodeBitrate = settings.subsonicBitrate,
                        )
                        val err = res.exceptionOrNull()
                        if (err is CancellationException) {
                            if (OfflineDownloadsStore.currentBatchEpoch() != batchEpoch) break
                        } else if (failure == null) {
                            failure = err
                        }
                    }
                }
                failure
            }
            if (firstFailure != null) {
                Toast.makeText(
                    context,
                    formatSonoraError(firstFailure, strings),
                    Toast.LENGTH_SHORT,
                ).show()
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

    fun togglePinRemotePlaylist(playlist: RemotePlaylist) {
        scope.launch {
            val (updated, pinned) = withContext(Dispatchers.IO) {
                PinnedPlaylistsStore.toggleRemote(context, playlist)
            }
            pinnedRemotePlaylists = updated
            Toast.makeText(
                context,
                if (pinned) "${strings.pinAction}: ${playlist.title}" else strings.unpinnedToast(playlist.title),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun togglePinLocalPlaylist(playlist: PlaylistRecord) {
        scope.launch {
            val (updated, pinned) = withContext(Dispatchers.IO) {
                PinnedPlaylistsStore.toggleLocal(context, playlist.id)
            }
            pinnedLocalIds = updated
            Toast.makeText(
                context,
                if (pinned) "${strings.pinAction}: ${playlist.name}" else strings.unpinnedToast(playlist.name),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun togglePinRemoteAlbum(album: RemoteAlbum) {
        scope.launch {
            val (updated, pinned) = withContext(Dispatchers.IO) {
                PinnedPlaylistsStore.toggleRemoteAlbum(context, album)
            }
            pinnedRemoteAlbums = updated
            Toast.makeText(
                context,
                if (pinned) "${strings.pinAction}: ${album.title}" else strings.unpinnedToast(album.title),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun togglePinLocalAlbum(album: LibraryAlbum) {
        scope.launch {
            val (updated, pinned) = withContext(Dispatchers.IO) {
                PinnedPlaylistsStore.toggleLocalAlbum(context, album.key)
            }
            pinnedLocalAlbumKeys = updated
            Toast.makeText(
                context,
                if (pinned) "${strings.pinAction}: ${album.title}" else strings.unpinnedToast(album.title),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun openLocalArtist(artistName: String) {
        val target = artistName.trim()
        if (target.isEmpty()) return
        val found = artists.firstOrNull { it.name.equals(target, ignoreCase = true) }
            ?: artists.firstOrNull { it.name.contains(target, ignoreCase = true) }
        if (found != null) {
            detailStack = detailStack + LibraryDetail.Artist(found.key)
        } else {
            Toast.makeText(context, strings.noArtistsFound, Toast.LENGTH_SHORT).show()
        }
    }

    fun openLocalAlbum(
        albumTitle: String,
        artistName: String? = null,
        albumKey: String? = null,
    ) {
        val byKey = albumKey?.let { k -> albums.firstOrNull { it.key == k } }
        val target = albumTitle.trim()
        val artist = artistName?.trim().orEmpty()
        val found = byKey
            ?: (if (target.isNotEmpty() && artist.isNotEmpty()) {
                albums.firstOrNull {
                    it.title.equals(target, ignoreCase = true) &&
                        it.artist.equals(artist, ignoreCase = true)
                }
            } else null)
            ?: target.takeIf { it.isNotEmpty() }?.let { t ->
                albums.firstOrNull { it.title.equals(t, ignoreCase = true) }
                    ?: albums.firstOrNull { it.title.contains(t, ignoreCase = true) }
            }
        if (found != null) {
            detailStack = detailStack + LibraryDetail.Album(found.key)
        } else {
            Toast.makeText(context, strings.noAlbumsFound, Toast.LENGTH_SHORT).show()
        }
    }

    fun openRemoteArtist(
        artistName: String,
        providerSlug: String = activeProvider.slug,
    ) {
        val target = artistName.trim()
        if (target.isEmpty() || providerSlug.isBlank()) return
        val cached = if (providerSlug == activeProvider.slug) {
            remoteSearchResults.artists.firstOrNull { it.name.equals(target, ignoreCase = true) }
                ?: remoteSearchResults.artists.firstOrNull { it.name.contains(target, ignoreCase = true) }
        } else null
        if (cached != null) {
            detailStack = detailStack + LibraryDetail.RemoteArtist(cached)
            return
        }
        resolvingDetailJob?.cancel()
        resolvingDetailJob = scope.launch {
            val primary = target.split(',', '&').firstOrNull()?.trim().orEmpty()
            val match = withContext(Dispatchers.IO) {
                fun pickArtist(list: List<RemoteArtist>, needle: String): RemoteArtist? =
                    list.firstOrNull { it.name.equals(needle, ignoreCase = true) }
                        ?: list.firstOrNull { it.name.contains(needle, ignoreCase = true) }
                        ?: list.firstOrNull()
                val res = runCatching { searchProvider(dataDir, providerSlug, target) }.getOrNull()
                val firstTry = res?.artists?.let { pickArtist(it, target) }
                if (firstTry != null || primary.isEmpty() || primary.equals(target, ignoreCase = true)) {
                    firstTry
                } else {
                    val res2 = runCatching { searchProvider(dataDir, providerSlug, primary) }.getOrNull()
                    res2?.artists?.let { pickArtist(it, primary) }
                }
            }
            if (match != null) {
                detailStack = detailStack + LibraryDetail.RemoteArtist(match)
            } else {
                Toast.makeText(context, strings.noArtistsFound, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openRemoteAlbum(
        albumTitle: String,
        artistName: String? = null,
        providerSlug: String = activeProvider.slug,
    ) {
        val target = albumTitle.trim()
        val artist = artistName?.trim().orEmpty()
        if (target.isEmpty() || providerSlug.isBlank()) return
        fun pickAlbum(list: List<RemoteAlbum>): RemoteAlbum? =
            (if (artist.isNotEmpty()) {
                list.firstOrNull {
                    it.title.equals(target, ignoreCase = true) &&
                        it.artist.contains(artist, ignoreCase = true)
                }
            } else null)
                ?: list.firstOrNull { it.title.equals(target, ignoreCase = true) }
                ?: list.firstOrNull { it.title.contains(target, ignoreCase = true) }
                ?: list.firstOrNull()

        val cached = if (providerSlug == activeProvider.slug) {
            remoteSearchResults.albums.takeIf { it.isNotEmpty() }?.let(::pickAlbum)?.takeIf {
                it.title.equals(target, ignoreCase = true)
            }
        } else null
        if (cached != null) {
            detailStack = detailStack + LibraryDetail.RemoteAlbum(cached)
            return
        }
        resolvingDetailJob?.cancel()
        resolvingDetailJob = scope.launch {
            val query = if (artist.isNotEmpty()) "$target $artist" else target
            val match = withContext(Dispatchers.IO) {
                val res = runCatching { searchProvider(dataDir, providerSlug, query) }.getOrNull()
                res?.albums?.let(::pickAlbum)
            }
            if (match != null) {
                detailStack = detailStack + LibraryDetail.RemoteAlbum(match)
            } else {
                Toast.makeText(context, strings.noAlbumsFound, Toast.LENGTH_SHORT).show()
            }
        }
    }

    BackHandler(enabled = searchExpanded && activeDetail == null && !showSettings && !showNowPlaying) {
        searchQuery = ""
        searchExpanded = false
    }

    BackHandler(enabled = activeDetail != null && !showSettings && !showNowPlaying) {
        detailStack = detailStack.dropLast(1)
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
    val showLocalLibraryPager = !isRemoteMode && mainSection == MainSection.Library && !isSearchFiltering && activeDetail == null
    val libraryPagerSync = rememberSmoothPagerTabSync(
        pagerState = libraryPagerState,
        selectedIndex = selectedTab.ordinal,
        attached = showLocalLibraryPager,
        onSettledIndex = { idx ->
            LibraryTab.entries.getOrNull(idx)?.let { selectedTab = it }
        },
    )
    val baseDisplayedRemoteTracks = when {
        showingRemoteOffline && isSearchFiltering -> {
            val q = searchQuery.trim()
            downloadedForProvider.filter { tr ->
                tr.title.contains(q, ignoreCase = true) ||
                    tr.artist.contains(q, ignoreCase = true) ||
                    tr.album.contains(q, ignoreCase = true)
            }
        }
        showingRemoteOffline -> downloadedForProvider
        isRemoteSearchActive -> remoteSearchResults.tracks
        else -> remoteLibraryTracks
    }
    val displayedRemoteTracks = remember(baseDisplayedRemoteTracks, remoteSortOption, isRemoteSearchActive) {
        if (isRemoteSearchActive) {
            baseDisplayedRemoteTracks
        } else {
            sortRemoteTracks(baseDisplayedRemoteTracks, remoteSortOption)
        }
    }
    val effectiveRemoteTracks = if (showingRemoteOffline) downloadedForProvider else remoteLibraryTracks
    val effectiveRemotePlaylists = if (showingRemoteOffline) emptyList() else remotePlaylists
    val effectivePinnedRemote = if (showingRemoteOffline) emptyList() else activePinnedRemote
    val effectivePinnedRemoteAlbums = if (showingRemoteOffline) emptyList() else activePinnedRemoteAlbums
    val effectiveRecentRemote = if (showingRemoteOffline) {
        val offlineKeys = HashSet<String>().apply {
            downloadedForProvider.forEach { add("${it.provider}:${it.id}") }
            addAll(cachedTrackKeys)
        }
        recentRemoteTracks.filter { "${it.provider}:${it.id}" in offlineKeys }
    } else {
        recentRemoteTracks
    }
    val isRemoteBusy = when {
        showingRemoteOffline -> false
        isRemoteSearchActive -> remoteSearching
        else -> remoteLoading
    }
    val isRefreshing = if (isRemoteMode) {
        isRemoteBusy || (!showingRemoteOffline && mainSection == MainSection.Home && remotePlaylistsLoading)
    } else {
        isLocalRefreshing
    }

    val playerExpandAnim = remember { Animatable(0f) }
    val isNowPlayingMounted by remember {
        derivedStateOf {
            (showNowPlaying || playerExpandAnim.value > 0.001f) && nowPlaying != null
        }
    }
    LaunchedEffect(showNowPlaying, nowPlaying != null) {
        val target = if (showNowPlaying && nowPlaying != null) 1f else 0f
        if (target == 1f && playerExpandAnim.value < 0.01f) {
            // Wait for NowPlayingScreen's first mount frame before stepping the spring.
            withFrameNanos { }
        }
        playerExpandAnim.animateTo(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 340f,
                visibilityThreshold = 0.0005f,
            ),
        )
    }
    LaunchedEffect(isNowPlayingMounted) {
        if (!isNowPlayingMounted) {
            showNowPlayingLyrics = false
        }
    }

    val isNowPlayingCovering by remember {
        derivedStateOf { showNowPlaying && nowPlaying != null && playerExpandAnim.value >= 0.999f }
    }
    val isHomeVisible = !isSearchFiltering &&
        mainSection == MainSection.Home &&
        activeDetail == null &&
        !isNowPlayingCovering &&
        !showSettings &&
        !showPlayHistory &&
        !showDownloadsManager &&
        !showEqualizer &&
        !showQueue
    var homeRecentLocalTracks by remember { mutableStateOf(recentTracks) }
    var homeRecentRemoteTracks by remember { mutableStateOf(effectiveRecentRemote) }
    var syncedHomeProvider by remember { mutableStateOf(activeProvider.slug) }
    var syncedHomeRemoteMode by remember { mutableStateOf(isRemoteMode) }
    var syncedRemoteOffline by remember { mutableStateOf(showingRemoteOffline) }
    LaunchedEffect(
        isHomeVisible,
        recentTracks,
        effectiveRecentRemote,
        playHistory,
        activeProvider.slug,
        isRemoteMode,
        showingRemoteOffline,
    ) {
        val immediateSync = playHistory.isEmpty() ||
            playHistory === syncedPlayHistoryRef ||
            syncedHomeProvider != activeProvider.slug ||
            syncedHomeRemoteMode != isRemoteMode ||
            syncedRemoteOffline != showingRemoteOffline
        if (!immediateSync && isHomeVisible) {
            return@LaunchedEffect
        }
        if (!immediateSync) {
            delay(350L)
        }
        homeRecentLocalTracks = recentTracks
        homeRecentRemoteTracks = effectiveRecentRemote
        syncedPlayHistoryRef = playHistory
        syncedHomeProvider = activeProvider.slug
        syncedHomeRemoteMode = isRemoteMode
        syncedRemoteOffline = showingRemoteOffline
    }

    val layoutDirection = if (effectiveLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection,
    ) {
    if (!settings.onboardingCompleted) {
        WelcomeScreen(
            dataDir = dataDir,
            onSelectOffline = {
                requestAllPlayerPermissionsNow()
                val updated = settings.copy(
                    musicProvider = PROVIDER_OFFLINE,
                    onboardingCompleted = true,
                )
                settings = updated
                scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
            },
            onAuthenticated = { provider ->
                requestAllPlayerPermissionsNow()
                signedInProviders = signedInProviders + provider.slug
                val updated = settings.copy(
                    musicProvider = provider.slug,
                    onboardingCompleted = true,
                )
                settings = updated
                scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                refreshSignedInProviders()
            },
        )
    } else {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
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
            val detailSmartPlaylist = (detail as? LibraryDetail.SmartPlaylist)?.let { d -> smartPlaylists.find { it.id == d.id } }
            val detailRemotePlaylist = (detail as? LibraryDetail.RemotePlaylist)?.playlist
            val detailRemoteAlbum = (detail as? LibraryDetail.RemoteAlbum)?.album
            val detailRemoteArtist = (detail as? LibraryDetail.RemoteArtist)?.artist

            if (detailAlbum != null) {
                AlbumDetailView(
                    album = detailAlbum,
                    isPinned = detailAlbum.key in pinnedLocalAlbumKeys,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { detailStack = detailStack.dropLast(1) },
                    onTogglePin = { togglePinLocalAlbum(detailAlbum) },
                    onPlayAll = { playQueue(detailAlbum.tracks, 0) },
                    onShuffleAll = { playQueueShuffled(detailAlbum.tracks) },
                    onTrackClick = { idx -> playQueue(detailAlbum.tracks, idx, toggleIfCurrent = true) },
                    onTrackMenuClick = { track -> trackForPlaylistDialog = track },
                    onArtistClick = { artistName -> openLocalArtist(artistName) },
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
                    onBack = { detailStack = detailStack.dropLast(1) },
                    onPlayAll = { playQueue(detailArtist.tracks, 0) },
                    onTrackClick = { idx -> playQueue(detailArtist.tracks, idx, toggleIfCurrent = true) },
                    onTrackMenuClick = { track -> trackForPlaylistDialog = track },
                )
            } else if (detailPlaylist != null) {
                val plTracks = resolvePlaylistTracks(detailPlaylist, trackByUri, trackById)
                PlaylistDetailView(
                    playlist = detailPlaylist,
                    tracks = plTracks,
                    isPinned = detailPlaylist.id in pinnedLocalIds,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { detailStack = detailStack.dropLast(1) },
                    onPlayAll = { playQueue(plTracks, 0) },
                    onShuffleAll = { playQueueShuffled(plTracks) },
                    onTogglePin = { togglePinLocalPlaylist(detailPlaylist) },
                    onDeletePlaylist = {
                        scope.launch {
                            val (ok, updatedPins) = withContext(Dispatchers.IO) {
                                val deleted = deletePlaylist(dataDir, detailPlaylist.id)
                                val pins = if (deleted) PinnedPlaylistsStore.removeLocal(context, detailPlaylist.id) else null
                                deleted to pins
                            }
                            if (ok && updatedPins != null) {
                                pinnedLocalIds = updatedPins
                                detailStack = emptyList()
                                refreshPlaylists()
                            }
                        }
                    },
                    onTrackClick = { idx -> playQueue(plTracks, idx, toggleIfCurrent = true) },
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
            } else if (detailSmartPlaylist != null) {
                val smartTracks = remember(detailSmartPlaylist, visibleTracks, playCounts) {
                    SmartPlaylistsStore.evaluate(detailSmartPlaylist, visibleTracks, playCounts)
                }
                SmartPlaylistDetailView(
                    playlist = detailSmartPlaylist,
                    tracks = smartTracks,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { detailStack = detailStack.dropLast(1) },
                    onPlayAll = { playQueue(smartTracks, 0) },
                    onShuffleAll = { playQueueShuffled(smartTracks) },
                    onEditRules = {
                        editingSmartPlaylist = detailSmartPlaylist
                        showSmartPlaylistEditor = true
                    },
                    onDeletePlaylist = {
                        val idToDelete = detailSmartPlaylist.id
                        detailStack = detailStack.dropLast(1)
                        scope.launch {
                            smartPlaylists = withContext(Dispatchers.IO) {
                                SmartPlaylistsStore.delete(context, idToDelete)
                            }
                        }
                    },
                    onTrackClick = { idx -> playQueue(smartTracks, idx, toggleIfCurrent = true) },
                    onTrackMenuClick = { track -> trackForPlaylistDialog = track },
                )
            } else if (detailRemotePlaylist != null) {
                RemotePlaylistDetailView(
                    dataDir = dataDir,
                    playlist = detailRemotePlaylist,
                    isPinned = remotePlaylistPinKey(detailRemotePlaylist) in pinnedRemoteKeySet,
                    downloadedKeys = downloadedEntries.keys,
                    downloadingKeys = downloadingKeys,
                    favoriteKeys = favoriteTrackKeys,
                    onToggleFavoriteTrack = if (canUseNetwork) ::toggleRemoteFavorite else null,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingRemoteTrackId,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { detailStack = detailStack.dropLast(1) },
                    onTogglePin = { togglePinRemotePlaylist(detailRemotePlaylist) },
                    onDownloadAll = if (canUseNetwork) ::downloadRemoteTracks else null,
                    onPlayTrack = { queue, idx -> playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                    onShufflePlay = { queue -> playRemoteQueueShuffled(queue) },
                    onTrackMenuClick = { track -> remoteTrackForMenu = track },
                )
            } else if (detailRemoteAlbum != null) {
                RemoteAlbumDetailView(
                    dataDir = dataDir,
                    album = detailRemoteAlbum,
                    isPinned = detailRemoteAlbum.id.isNotBlank() &&
                        remoteAlbumPinKey(detailRemoteAlbum) in pinnedRemoteAlbumKeySet,
                    downloadedKeys = downloadedEntries.keys,
                    downloadingKeys = downloadingKeys,
                    favoriteKeys = favoriteTrackKeys,
                    onToggleFavoriteTrack = if (canUseNetwork) ::toggleRemoteFavorite else null,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingRemoteTrackId,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { detailStack = detailStack.dropLast(1) },
                    onTogglePin = if (detailRemoteAlbum.id.isNotBlank()) {
                        { togglePinRemoteAlbum(detailRemoteAlbum) }
                    } else {
                        null
                    },
                    onDownloadAll = if (canUseNetwork) ::downloadRemoteTracks else null,
                    onPlayTrack = { queue, idx -> playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                    onShufflePlay = { queue -> playRemoteQueueShuffled(queue) },
                    onArtistClick = { artistName ->
                        openRemoteArtist(artistName, detailRemoteAlbum.provider)
                    },
                    onTrackMenuClick = { track -> remoteTrackForMenu = track },
                )
            } else if (detailRemoteArtist != null) {
                RemoteArtistDetailView(
                    dataDir = dataDir,
                    artist = detailRemoteArtist,
                    downloadedKeys = downloadedEntries.keys,
                    downloadingKeys = downloadingKeys,
                    favoriteKeys = favoriteTrackKeys,
                    onToggleFavoriteTrack = if (canUseNetwork) ::toggleRemoteFavorite else null,
                    nowPlayingId = nowPlaying?.mediaId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingRemoteTrackId,
                    showTrackNumbers = settings.showTrackNumbers,
                    compactRows = settings.compactTrackList,
                    showCovers = settings.showListCovers,
                    bottomPadding = listBottomPadding,
                    onBack = { detailStack = detailStack.dropLast(1) },
                    onPlayTrack = { queue, idx -> playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                    onAlbumClick = { alb -> detailStack = detailStack + LibraryDetail.RemoteAlbum(alb) },
                    onTrackMenuClick = { track -> remoteTrackForMenu = track },
                )
            } else {
                val density = LocalDensity.current
                var topBarHeightPx by remember { mutableFloatStateOf(with(density) { 56.dp.toPx() }) }
                var tabStripHeightPx by remember { mutableFloatStateOf(with(density) { 68.dp.toPx() }) }
                val hasLibraryTabs = !isRemoteMode && mainSection == MainSection.Library && !isSearchFiltering
                val totalHeaderHeightPx = topBarHeightPx + if (hasLibraryTabs) tabStripHeightPx else 0f
                val canCollapseHeader = !searchExpanded && totalHeaderHeightPx > 0f
                var headerOffsetPx by remember { mutableFloatStateOf(0f) }
                var snapHeaderJob by remember { mutableStateOf<Job?>(null) }

                val currentCanCollapse by rememberUpdatedState(canCollapseHeader)
                val currentHasLibraryTabs by rememberUpdatedState(hasLibraryTabs)
                val currentTopBarHeightPx by rememberUpdatedState(topBarHeightPx)
                val currentTabStripHeightPx by rememberUpdatedState(tabStripHeightPx)
                val currentTotalHeaderPx by rememberUpdatedState(totalHeaderHeightPx)

                fun animateHeaderTo(target: Float) {
                    val clamped = target.coerceIn(-currentTotalHeaderPx, 0f)
                    snapHeaderJob?.cancel()
                    snapHeaderJob = scope.launch {
                        AnimationState(initialValue = headerOffsetPx).animateTo(
                            targetValue = clamped,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        ) {
                            headerOffsetPx = value
                        }
                    }
                }

                LaunchedEffect(mainSection, selectedTab, searchExpanded, isRemoteMode, isSearchFiltering) {
                    if (headerOffsetPx != 0f) {
                        animateHeaderTo(0f)
                    }
                }

                LaunchedEffect(totalHeaderHeightPx) {
                    val clamped = headerOffsetPx.coerceIn(-totalHeaderHeightPx, 0f)
                    if (clamped != headerOffsetPx) {
                        headerOffsetPx = clamped
                    }
                }

                val headerNestedScroll = remember {
                    object : NestedScrollConnection {
                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource,
                        ): Offset {
                            if (!currentCanCollapse) return Offset.Zero
                            val delta = if (consumed.y != 0f) {
                                consumed.y
                            } else if (available.y > 0f) {
                                available.y
                            } else {
                                0f
                            }
                            if (delta != 0f) {
                                snapHeaderJob?.cancel()
                                val next = (headerOffsetPx + delta).coerceIn(-currentTotalHeaderPx, 0f)
                                if (next != headerOffsetPx) {
                                    headerOffsetPx = next
                                }
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                            if (!currentCanCollapse) return Velocity.Zero
                            if (available.y > 0f) {
                                animateHeaderTo(0f)
                                return Velocity.Zero
                            }
                            val current = headerOffsetPx
                            if (current == 0f || current == -currentTotalHeaderPx) return Velocity.Zero
                            val topH = currentTopBarHeightPx
                            val tabH = currentTabStripHeightPx
                            val target = if (currentHasLibraryTabs && topH > 0f) {
                                when {
                                    current > -topH * 0.5f -> 0f
                                    current > -topH - tabH * 0.5f -> -topH
                                    else -> -currentTotalHeaderPx
                                }
                            } else {
                                if (current > -topH * 0.5f) 0f else -topH
                            }
                            animateHeaderTo(target)
                            return Velocity.Zero
                        }
                    }
                }

                val topBarHeightDp = with(density) { topBarHeightPx.toDp() }
                val tabStripHeightDp = with(density) { tabStripHeightPx.toDp() }
                val libraryTopPadding = topBarHeightDp + if (!isSearchFiltering) tabStripHeightDp else 0.dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .nestedScroll(headerNestedScroll),
                ) {
                    AnimatedContent(
                        targetState = mainSection,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val forward = targetState.ordinal > initialState.ordinal
                            val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(
                                durationMillis = 220,
                                easing = FastOutSlowInEasing,
                            )
                            val enter = slideInHorizontally(animationSpec = slideSpec) { width ->
                                if (forward) width else -width
                            }
                            val exit = slideOutHorizontally(animationSpec = slideSpec) { width ->
                                if (forward) -width else width
                            }
                            (enter togetherWith exit).using(
                                SizeTransform(clip = true) { _, _ -> snap() },
                            )
                        },
                        label = "main_section_transition",
                    ) { section ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (!isSearchFiltering && section == MainSection.Home) {
                                HomeScreenContent(
                                    showingOnlineLibrary = isRemoteMode,
                                    hasAudioPermission = hasAudioPermission,
                                    onGrantPermission = { permissionsLauncher.launch(arrayOf(permission)) },
                                    recentLocalTracks = homeRecentLocalTracks,
                                    visibleLocalTracks = visibleTracks,
                                    localAlbums = albums,
                                    localPlaylists = playlists,
                                    trackByUri = trackByUri,
                                    trackById = trackById,
                                    recentRemoteTracks = homeRecentRemoteTracks,
                                    downloadedRemoteTracks = allDownloadedRemote,
                                    remoteLibraryTracks = effectiveRemoteTracks,
                                    remotePlaylists = effectiveRemotePlaylists,
                                    pinnedRemotePlaylists = effectivePinnedRemote,
                                    pinnedRemoteAlbums = effectivePinnedRemoteAlbums,
                                    pinnedLocalPlaylists = pinnedLocalPlaylists,
                                    pinnedLocalAlbums = pinnedLocalAlbums,
                                    remoteLoading = if (showingRemoteOffline) false else remoteLoading,
                                    remotePlaylistsLoading = if (showingRemoteOffline) false else remotePlaylistsLoading,
                                    remoteError = if (showingRemoteOffline) null else remoteError,
                                    resolvingTrackId = resolvingRemoteTrackId,
                                    nowPlayingId = nowPlaying?.mediaId,
                                    isPlaying = isPlaying,
                                    bottomPadding = listBottomPadding,
                                    onRetryRemote = { remoteRefreshNonce++ },
                                    onPlayLocalQueue = { queue, idx -> playQueue(queue, idx, toggleIfCurrent = true) },
                                    onPlayRemoteQueue = { queue, idx -> playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                                    onOpenAlbum = { album -> detailStack = listOf(LibraryDetail.Album(album.key)) },
                                    onOpenRemoteAlbum = { album ->
                                        if (album.id.isNotBlank()) {
                                            detailStack = listOf(LibraryDetail.RemoteAlbum(album))
                                        } else {
                                            openRemoteAlbum(album.title, album.artist, album.provider.ifBlank { activeProvider.slug })
                                        }
                                    },
                                    onOpenLocalPlaylist = { pl -> detailStack = listOf(LibraryDetail.Playlist(pl.id)) },
                                    onOpenRemotePlaylist = { pl -> detailStack = listOf(LibraryDetail.RemotePlaylist(pl)) },
                                    onUnpinRemotePlaylist = { pl -> togglePinRemotePlaylist(pl) },
                                    onUnpinRemoteAlbum = { al -> togglePinRemoteAlbum(al) },
                                    onUnpinLocalPlaylist = { pl -> togglePinLocalPlaylist(pl) },
                                    onUnpinLocalAlbum = { al -> togglePinLocalAlbum(al) },
                                    onCreatePlaylist = {
                                        pendingTrackForNewPlaylist = null
                                        showCreatePlaylistDialog = true
                                    },
                                    onOpenLibraryTab = { tab ->
                                        selectedTab = tab
                                        detailStack = emptyList()
                                        mainSection = MainSection.Library
                                    },
                                    onViewAllHistory = { showPlayHistory = true },
                                    onOpenDownloadsManager = { showDownloadsManager = true },
                                    topPadding = topBarHeightDp,
                                )
                            } else if (isRemoteMode) {
                                val remoteRecentCards = remember(isRemoteSearchActive, showingRemoteOffline, effectiveRecentRemote) {
                                    if (isRemoteSearchActive || showingRemoteOffline) {
                                        emptyList()
                                    } else {
                                        effectiveRecentRemote.map { track ->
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
                                    albums = if (isRemoteSearchActive) remoteSearchResults.albums else emptyList(),
                                    artists = if (isRemoteSearchActive) remoteSearchResults.artists else emptyList(),
                                    playlists = if (isRemoteSearchActive) remoteSearchResults.playlists else emptyList(),
                                    pinnedPlaylistKeys = pinnedRemoteKeySet,
                                    pinnedAlbumKeys = pinnedRemoteAlbumKeySet,
                                    downloadedKeys = downloadedEntries.keys,
                                    downloadingKeys = downloadingKeys,
                                    favoriteKeys = favoriteTrackKeys,
                                    onToggleFavoriteTrack = if (canUseNetwork) ::toggleRemoteFavorite else null,
                                    selectedSearchTab = remoteSearchTab,
                                    onSelectSearchTab = { remoteSearchTab = it },
                                    recentItems = remoteRecentCards,
                                    isLoading = isRemoteBusy,
                                    isSearchActive = isRemoteSearchActive,
                                    errorMessage = if (showingRemoteOffline) null else remoteError,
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
                                        playRemoteTrack(effectiveRecentRemote, idx, toggleIfCurrent = true)
                                    },
                                    onViewAllHistory = { showPlayHistory = true },
                                    remoteSortBar = if (!isRemoteSearchActive) {
                                        {
                                            LibrarySortRow(
                                                countText = strings.formatTracksCount(displayedRemoteTracks.size),
                                                sortLabel = remoteSortOption.label(s4),
                                                options = RemoteSortOption.entries.map { it.id to it.label(s4) },
                                                selectedId = remoteSortOption.id,
                                                onSelectSort = { chosen ->
                                                    val updated = settings.copy(remoteSort = chosen)
                                                    settings = updated
                                                    scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                },
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onTrackClick = { idx ->
                                        playRemoteTrack(displayedRemoteTracks, idx, toggleIfCurrent = true)
                                    },
                                    onAlbumClick = { album ->
                                        detailStack = detailStack + LibraryDetail.RemoteAlbum(album)
                                    },
                                    onTogglePinAlbum = { album -> togglePinRemoteAlbum(album) },
                                    onArtistClick = { artist ->
                                        detailStack = detailStack + LibraryDetail.RemoteArtist(artist)
                                    },
                                    onPlaylistClick = { pl ->
                                        detailStack = detailStack + LibraryDetail.RemotePlaylist(pl)
                                    },
                                    onTogglePinPlaylist = { pl -> togglePinRemotePlaylist(pl) },
                                    onTrackMenuClick = { track -> remoteTrackForMenu = track },
                                    topPadding = topBarHeightDp,
                                )
                            } else if (isSearchFiltering && section == MainSection.Home) {
                                if (!hasAudioPermission) {
                                    PermissionCard(
                                        onGrantClick = { permissionsLauncher.launch(arrayOf(permission)) },
                                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = topBarHeightDp + 12.dp, bottom = 12.dp),
                                    )
                                } else if (filteredTracks.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = topBarHeightDp, bottom = listBottomPadding),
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
                                        contentPadding = PaddingValues(top = topBarHeightDp, bottom = listBottomPadding),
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
                                                onClick = { playQueue(filteredTracks, index, toggleIfCurrent = true) },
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
                                Box(modifier = Modifier.fillMaxSize()) {
                                    HorizontalPager(
                                        state = libraryPagerState,
                                        beyondViewportPageCount = 1,
                                        userScrollEnabled = !isSearchFiltering,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(libraryPagerSync.contentModifier),
                                    ) { page ->
                                        when (LibraryTab.entries[page]) {
                                            LibraryTab.Tracks -> {
                                                if (!hasAudioPermission) {
                                                    Box(modifier = Modifier.fillMaxSize()) {
                                                        PermissionCard(
                                                            onGrantClick = { permissionsLauncher.launch(arrayOf(permission)) },
                                                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = libraryTopPadding + 12.dp, bottom = 12.dp),
                                                        )
                                                    }
                                                } else if (filteredTracks.isEmpty()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(top = libraryTopPadding, bottom = listBottomPadding),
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
                                                        contentPadding = PaddingValues(top = libraryTopPadding, bottom = listBottomPadding),
                                                    ) {
                                                        item(key = "sort_header") {
                                                            Column {
                                                                LibrarySortRow(
                                                                    countText = strings.formatTracksCount(filteredTracks.size),
                                                                    sortLabel = trackSortOption.label(s4),
                                                                    options = TrackSortOption.entries.map { it.id to it.label(s4) },
                                                                    selectedId = trackSortOption.id,
                                                                    onSelectSort = { chosen ->
                                                                        val updated = settings.copy(trackSort = chosen)
                                                                        settings = updated
                                                                        scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                                    },
                                                                )
                                                                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                            }
                                                        }
                                                        if (recentCards.isNotEmpty()) {
                                                            item(key = "recently_played") {
                                                                RecentlyPlayedSection(
                                                                    items = recentCards,
                                                                    nowPlayingId = nowPlaying?.mediaId,
                                                                    onItemClick = { idx -> playQueue(recentTracks, idx, toggleIfCurrent = true) },
                                                                    onViewAllClick = { showPlayHistory = true },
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
                                                                onClick = { playQueue(filteredTracks, index, toggleIfCurrent = true) },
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
                                                            onGrantClick = { permissionsLauncher.launch(arrayOf(permission)) },
                                                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = libraryTopPadding + 12.dp, bottom = 12.dp),
                                                        )
                                                    }
                                                } else {
                                                    AlbumsGrid(
                                                        albums = filteredAlbums,
                                                        bottomPadding = listBottomPadding,
                                                        onAlbumClick = { album -> detailStack = listOf(LibraryDetail.Album(album.key)) },
                                                        topPadding = libraryTopPadding,
                                                        header = {
                                                            Column {
                                                                LibrarySortRow(
                                                                    countText = strings.formatAlbumsCount(filteredAlbums.size),
                                                                    sortLabel = albumSortOption.label(s4),
                                                                    options = AlbumSortOption.entries.map { it.id to it.label(s4) },
                                                                    selectedId = albumSortOption.id,
                                                                    onSelectSort = { chosen ->
                                                                        val updated = settings.copy(albumSort = chosen)
                                                                        settings = updated
                                                                        scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                                    },
                                                                    horizontalPadding = 0.dp,
                                                                )
                                                                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                            }
                                                        },
                                                    )
                                                }
                                            }

                                            LibraryTab.Artists -> {
                                                if (!hasAudioPermission) {
                                                    Box(modifier = Modifier.fillMaxSize()) {
                                                        PermissionCard(
                                                            onGrantClick = { permissionsLauncher.launch(arrayOf(permission)) },
                                                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = libraryTopPadding + 12.dp, bottom = 12.dp),
                                                        )
                                                    }
                                                } else {
                                                    ArtistsList(
                                                        artists = filteredArtists,
                                                        bottomPadding = listBottomPadding,
                                                        onArtistClick = { artist -> detailStack = listOf(LibraryDetail.Artist(artist.key)) },
                                                        topPadding = libraryTopPadding,
                                                        header = {
                                                            Column {
                                                                LibrarySortRow(
                                                                    countText = "${filteredArtists.size} ${strings.libraryTabArtists}",
                                                                    sortLabel = artistSortOption.label(s4),
                                                                    options = ArtistSortOption.entries.map { it.id to it.label(s4) },
                                                                    selectedId = artistSortOption.id,
                                                                    onSelectSort = { chosen ->
                                                                        val updated = settings.copy(artistSort = chosen)
                                                                        settings = updated
                                                                        scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                                    },
                                                                )
                                                                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                            }
                                                        },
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
                                                    onPlaylistClick = { pl -> detailStack = listOf(LibraryDetail.Playlist(pl.id)) },
                                                    onDeleteClick = { pl ->
                                                        scope.launch {
                                                            val updatedPins = withContext(Dispatchers.IO) {
                                                                if (deletePlaylist(dataDir, pl.id)) {
                                                                    PinnedPlaylistsStore.removeLocal(context, pl.id)
                                                                } else {
                                                                    null
                                                                }
                                                            }
                                                            if (updatedPins != null) {
                                                                pinnedLocalIds = updatedPins
                                                            }
                                                            refreshPlaylists()
                                                        }
                                                    },
                                                    smartPlaylists = smartPlaylists,
                                                    allTracks = visibleTracks,
                                                    playCounts = playCounts,
                                                    onCreateSmartClick = {
                                                        editingSmartPlaylist = null
                                                        showSmartPlaylistEditor = true
                                                    },
                                                    onSmartPlaylistClick = { sm ->
                                                        detailStack = listOf(LibraryDetail.SmartPlaylist(sm.id))
                                                    },
                                                    onEditSmartClick = { sm ->
                                                        editingSmartPlaylist = sm
                                                        showSmartPlaylistEditor = true
                                                    },
                                                    onDeleteSmartClick = { sm ->
                                                        scope.launch {
                                                            smartPlaylists = withContext(Dispatchers.IO) {
                                                                SmartPlaylistsStore.delete(context, sm.id)
                                                            }
                                                        }
                                                    },
                                                    topPadding = libraryTopPadding,
                                                    header = {
                                                        Column {
                                                            LibrarySortRow(
                                                                countText = "${filteredPlaylists.size + smartPlaylists.size} ${strings.libraryTabPlaylists}",
                                                                sortLabel = playlistSortOption.label(s4),
                                                                options = PlaylistSortOption.entries.map { it.id to it.label(s4) },
                                                                selectedId = playlistSortOption.id,
                                                                onSelectSort = { chosen ->
                                                                    val updated = settings.copy(playlistSort = chosen)
                                                                    settings = updated
                                                                    scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                                                                },
                                                            )
                                                            HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }

                                    if (!isSearchFiltering) {
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth()
                                                .onSizeChanged {
                                                    if (it.height > 0) tabStripHeightPx = it.height.toFloat()
                                                }
                                                .graphicsLayer {
                                                    translationY = topBarHeightPx + headerOffsetPx
                                                    val extra = (headerOffsetPx + topBarHeightPx).coerceAtMost(0f)
                                                    alpha = if (tabStripHeightPx > 0f) {
                                                        (1f + extra / tabStripHeightPx).coerceIn(0f, 1f)
                                                    } else {
                                                        1f
                                                    }
                                                }
                                                .background(SonoraBg),
                                        ) {
                                            LibraryTabStrip(
                                                selectedTab = selectedTab,
                                                onSelectTab = { tab ->
                                                    selectedTab = tab
                                                    detailStack = emptyList()
                                                },
                                                pageProgressProvider = libraryPagerSync.progressProvider,
                                                modifier = Modifier.padding(
                                                    start = 14.dp,
                                                    end = 10.dp,
                                                    top = 10.dp,
                                                    bottom = 10.dp,
                                                ),
                                            )
                                            HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .onSizeChanged {
                                if (it.height > 0) topBarHeightPx = it.height.toFloat()
                            }
                            .graphicsLayer {
                                translationY = headerOffsetPx
                                alpha = if (topBarHeightPx > 0f) {
                                    (1f + headerOffsetPx / topBarHeightPx).coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                            }
                            .background(SonoraBg),
                    ) {
                        LibraryTopBar(
                            searchQuery = searchQuery,
                            searchExpanded = searchExpanded,
                            onExpandSearch = { searchExpanded = true },
                            onCollapseSearch = {
                                searchQuery = ""
                                searchExpanded = false
                            },
                            onSearchQueryChange = { searchQuery = it },
                            searchPlaceholder = if (isRemoteMode) {
                                strings.searchProviderPlaceholder(activeProvider.displayName)
                            } else {
                                strings.searchPlaceholder
                            },
                            isRefreshing = isRefreshing,
                            hasUpdateAvailable = updateStatus is AppUpdateStatus.Available ||
                                updateStatus is AppUpdateStatus.ReadyToInstall,
                            activeDownloadCount = activeDownloads.size,
                            onDownloadsClick = { showDownloadsManager = true },
                            onRefreshClick = {
                                if (isRemoteMode) {
                                    if (canUseNetwork && !isRemoteBusy && !remotePlaylistsLoading) {
                                        if (isRemoteSearchActive) {
                                            remoteSearchNonce++
                                        } else {
                                            pendingFavoriteRemoval?.let { pending ->
                                                pendingFavoriteRemoval = null
                                                scope.launch { commitFavoriteRemoval(pending, restoreOnFailure = false) }
                                            }
                                            remoteRefreshNonce++
                                        }
                                    }
                                } else if (isOnlineAuthorized && !settings.offlineMode && isNetworkOnline) {
                                    isLocalFallback = false
                                } else if (!isLocalRefreshing) {
                                    if (hasAudioPermission) {
                                        localRefreshNonce++
                                    } else {
                                        permissionsLauncher.launch(arrayOf(permission))
                                    }
                                }
                            },
                            onSettingsClick = { showSettings = true },
                        )
                        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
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
                        MiniPlayer(
                            state = current,
                            isPlaying = isPlaying,
                            progressProvider = {
                                if (durationMs > 0L) {
                                    (positionMsState.longValue.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            },
                            artworkAlphaProvider = {
                                val hide = isNowPlayingMounted &&
                                    !showNowPlayingLyrics &&
                                    miniPlayerArtBounds != null &&
                                    playerExpandAnim.value > 0.005f
                                if (hide) 0f else 1f
                            },
                            onArtworkBoundsChanged = { bounds ->
                                if (bounds.width > 1f && bounds.height > 1f) {
                                    miniPlayerArtBounds = bounds
                                }
                            },
                            onOpenNowPlaying = { showNowPlaying = true },
                            onDismiss = ::dismissActiveTrack,
                            onPrevious = ::skipPreviousTrack,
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
                            if (section != mainSection || detailStack.isNotEmpty() || searchQuery.isNotEmpty() || searchExpanded) {
                                mainSection = section
                                detailStack = emptyList()
                                searchQuery = ""
                                searchExpanded = false
                            }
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
                    val normChanged = updated.normalizeLoudness != settings.normalizeLoudness
                    val cacheChanged = updated.keepTracks != settings.keepTracks || updated.cacheGb != settings.cacheGb
                    val noisyChanged = updated.pauseOnNoisy != settings.pauseOnNoisy
                    val turnedKeepTracksOff = settings.keepTracks && !updated.keepTracks
                    settings = updated
                    scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                    if (noisyChanged) {
                        PlaybackService.setHandleAudioBecomingNoisy(updated.pauseOnNoisy)
                    }
                    if (cacheChanged) {
                        scope.launch(Dispatchers.IO) {
                            SonoraMediaCache.configure(updated.keepTracks, updated.cacheGb)
                        }
                    }
                    if (turnedKeepTracksOff) {
                        scope.launch(Dispatchers.IO) {
                            SonoraMediaCache.clear(context, updated.cacheGb)
                        }
                    }
                    if (normChanged) {
                        scope.launch(Dispatchers.IO) {
                            runCatching { eqSetNormalisation(dataDir, updated.normalizeLoudness) }
                        }
                    }
                },
                trackCount = visibleTracks.size,
                appVersion = appVersion,
                updateStatus = updateStatus,
                onCheckUpdates = { checkForUpdates(force = true) },
                onInstallUpdate = ::installOrDownloadUpdate,
                onRescanLibrary = {
                    if (hasAudioPermission) {
                        localRefreshNonce++
                    } else {
                        permissionsLauncher.launch(arrayOf(permission))
                    }
                },
                onBack = { showSettings = false },
                onSessionsChanged = ::refreshSignedInProviders,
                eqEnabled = eqEnabled,
                onOpenEqualizer = { showEqualizer = true },
                onClearCache = {
                    scope.launch(Dispatchers.IO) {
                        SonoraMediaCache.clear(context, settings.cacheGb)
                    }
                },
                onRemoveAllDownloads = {
                    scope.launch(Dispatchers.IO) {
                        OfflineDownloadsStore.removeAll(context)
                    }
                },
                onOpenDownloadsManager = { showDownloadsManager = true },
                discoveredFolders = discoveredFolders,
            )
        }

        AnimatedVisibility(
            visible = showPlayHistory,
            enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
        ) {
            PlayHistoryScreen(
                entries = playHistory,
                trackByUri = trackByUri,
                trackById = trackById,
                nowPlayingId = nowPlaying?.mediaId,
                isPlaying = isPlaying,
                onPlayLocal = { list, idx ->
                    showPlayHistory = false
                    playQueue(list, idx, toggleIfCurrent = true)
                },
                onPlayRemote = { list, idx ->
                    showPlayHistory = false
                    playRemoteTrack(list, idx, toggleIfCurrent = true)
                },
                onClearHistory = {
                    scope.launch {
                        playHistory = withContext(Dispatchers.IO) {
                            PlayHistoryStore.clear(context)
                        }
                    }
                },
                onBack = { showPlayHistory = false },
            )
        }

        val effectiveShuffle = if (activeRemoteQueue.isNotEmpty()) remoteShuffleEnabled else shuffleEnabled

        if (isNowPlayingMounted) {
            nowPlaying?.let { current ->
                val activeRemote = activeRemoteQueue.getOrNull(activeRemoteIndex)
                val localTrack = if (activeRemote == null) {
                    trackById[current.mediaId] ?: trackByUri[current.mediaId]
                } else {
                    null
                }
                val activeFavoriteRemote = activeRemote?.takeIf { it.provider in FAVORITE_PROVIDERS }
                NowPlayingScreen(
                    state = current,
                    isPlaying = isPlaying,
                    positionMsProvider = { positionMsState.longValue },
                    durationMs = durationMs,
                    shuffleEnabled = effectiveShuffle,
                    repeatMode = repeatMode,
                    ambientBackdrop = settings.ambientBackdrop,
                    dynamicAccent = settings.dynamicAccent,
                    showTimeLeft = settings.showTimeLeft,
                    keepScreenOn = settings.keepScreenOn,
                    coverTint = activeCoverTint,
                    trackId = activeRemote?.id ?: current.mediaId,
                    trackProvider = activeRemote?.provider ?: "offline",
                    localContentUri = localTrack?.contentUri,
                    lyricsEnabled = settings.lyricsEnabled,
                    karaokeLyrics = settings.karaokeLyrics,
                    blurLyrics = settings.blurLyrics,
                    scrollPlainLyrics = settings.scrollPlainLyrics,
                    romanizedLyrics = settings.romanizedLyrics,
                    romanizationScripts = settings.romanizationScripts,
                    fullscreenLyricsScale = settings.fullscreenLyricsScale,
                    lyricsForLocalFiles = settings.lyricsForLocalFiles,
                    lyricsWordSyncedFirst = settings.lyricsWordSyncedFirst,
                    lyricsProviderOrder = settings.lyricsProviderOrder,
                    enabledLyricsProviders = settings.enabledLyricsProviders,
                    isOpen = showNowPlaying,
                    isObscured = showQueue || showEqualizer || showDownloadsManager || showSettings || showPlayHistory,
                    expandProgressProvider = { playerExpandAnim.value },
                    miniArtBounds = miniPlayerArtBounds,
                    showLyrics = showNowPlayingLyrics && settings.lyricsEnabled,
                    onShowLyricsChange = { showNowPlayingLyrics = it },
                    onDismiss = { showNowPlaying = false },
                    onTogglePlayPause = {
                        val mc = controller ?: return@NowPlayingScreen
                        if (mc.isPlaying) mc.pause() else mc.play()
                    },
                    onPrevious = ::skipPreviousTrack,
                    onNext = ::skipNextTrack,
                    onSeekTo = { targetMs ->
                        controller?.seekTo(targetMs)
                        positionMsState.longValue = targetMs
                    },
                    onToggleShuffle = ::toggleShuffle,
                    onCycleRepeat = ::cycleRepeat,
                    onOpenQueue = { showQueue = true },
                    eqEnabled = eqEnabled,
                    onOpenEqualizer = { showEqualizer = true },
                    sleepTimerActive = sleepTimerMode != SleepTimerMode.Off,
                    onOpenSleepTimer = { showSleepTimerDialog = true },
                    outputDevice = audioCurrentDevice,
                    outputOverrideActive = audioPreferredDeviceId != null,
                    onOpenOutputPicker = { showOutputPicker = true },
                    dataDir = dataDir,
                    visualizerStyle = settings.visualizerStyle,
                    skipRanges = sponsorSkipRanges,
                    isFavorite = activeFavoriteRemote != null &&
                        favoriteTrackKey(activeFavoriteRemote.provider, activeFavoriteRemote.id) in favoriteTrackKeys,
                    onToggleFavorite = if (activeFavoriteRemote != null && canUseNetwork) {
                        { toggleRemoteFavorite(activeFavoriteRemote) }
                    } else {
                        null
                    },
                    onArtistClick = if (current.artist.isNotBlank() && current.artist != "Unknown Artist") {
                        {
                            showNowPlaying = false
                            val remoteTrack = activeRemoteQueue.getOrNull(activeRemoteIndex)
                            if (remoteTrack != null) {
                                openRemoteArtist(remoteTrack.artist, remoteTrack.provider)
                            } else {
                                val localTrack = trackById[current.mediaId] ?: trackByUri[current.mediaId]
                                openLocalArtist(localTrack?.artist ?: current.artist)
                            }
                        }
                    } else {
                        null
                    },
                    onAlbumClick = if (current.album.isNotBlank()) {
                        {
                            showNowPlaying = false
                            val remoteTrack = activeRemoteQueue.getOrNull(activeRemoteIndex)
                            if (remoteTrack != null) {
                                openRemoteAlbum(
                                    remoteTrack.album.ifBlank { current.album },
                                    remoteTrack.artist,
                                    remoteTrack.provider,
                                )
                            } else {
                                val localTrack = trackById[current.mediaId] ?: trackByUri[current.mediaId]
                                openLocalAlbum(
                                    localTrack?.album?.ifBlank { current.album } ?: current.album,
                                    localTrack?.artist ?: current.artist,
                                    localTrack?.albumArtUri?.toString(),
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showQueue && nowPlaying != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            val queueVersion = localQueueVersionState.intValue
            val upcomingQueueItems = remember(
                activeRemoteQueue,
                activeRemoteIndex,
                controller,
                queueVersion,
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
                            localQueueVersionState.intValue++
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
                        localQueueVersionState.intValue++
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
                            localQueueVersionState.intValue++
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

        AnimatedVisibility(
            visible = showDownloadsManager,
            enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
        ) {
            val cachedTracksList by produceState(
                initialValue = emptyList<SonoraMediaCache.CachedTrackEntry>(),
                showDownloadsManager,
                cacheRevision,
                settings.keepTracks,
                settings.cacheGb,
            ) {
                value = if (showDownloadsManager) {
                    withContext(Dispatchers.IO) {
                        SonoraMediaCache.listCachedTracks(context, settings.cacheGb)
                    }
                } else {
                    emptyList()
                }
            }
            val cacheUsedBytes by produceState(
                initialValue = 0L,
                showDownloadsManager,
                cacheRevision,
                settings.keepTracks,
                settings.cacheGb,
            ) {
                value = if (showDownloadsManager) {
                    withContext(Dispatchers.IO) {
                        SonoraMediaCache.usedBytes(context, settings.cacheGb)
                    }
                } else {
                    0L
                }
            }
            val sortedDownloadedEntries = remember(downloadedEntries) {
                downloadedEntries.values.toList().reversed()
            }
            DownloadsOverlay(
                activeDownloads = activeDownloads.values.toList(),
                downloadedEntries = sortedDownloadedEntries,
                cachedTracks = cachedTracksList,
                cacheUsedBytes = cacheUsedBytes,
                cacheLimitGb = settings.cacheGb,
                remoteTrackByKey = remoteTrackByKey,
                onCancelDownload = { key -> OfflineDownloadsStore.cancelDownload(key) },
                onCancelAllDownloads = { OfflineDownloadsStore.cancelAllDownloads() },
                onPlayDownloaded = { queue, idx -> playRemoteTrack(queue, idx, toggleIfCurrent = true) },
                onRemoveDownloaded = { entry ->
                    scope.launch(Dispatchers.IO) {
                        OfflineDownloadsStore.removeDownload(context, entry.provider, entry.id)
                    }
                },
                onRemoveAllDownloads = {
                    scope.launch(Dispatchers.IO) {
                        OfflineDownloadsStore.removeAll(context)
                    }
                },
                onRemoveCached = { key ->
                    scope.launch(Dispatchers.IO) {
                        SonoraMediaCache.removeCachedTrack(context, key, settings.cacheGb)
                    }
                },
                onClearCache = {
                    scope.launch(Dispatchers.IO) {
                        SonoraMediaCache.clear(context, settings.cacheGb)
                    }
                },
                onDismiss = { showDownloadsManager = false },
            )
        }

        if (showSleepTimerDialog) {
            SleepTimerDialog(
                mode = sleepTimerMode,
                onDismiss = { showSleepTimerDialog = false },
                onSelectMinutes = { mins -> PlaybackService.startSleepCountdown(mins) },
                onSelectEndOfTrack = { PlaybackService.startSleepEndOfTrack() },
                onCancelTimer = { PlaybackService.cancelSleepTimer() },
            )
        }

        if (showOutputPicker) {
            AudioOutputDialog(
                devices = audioConnectedDevices,
                currentDevice = audioCurrentDevice,
                preferredDeviceId = audioPreferredDeviceId,
                onSelectDevice = { id -> PlaybackService.setPreferredOutputDevice(id) },
                onDismiss = { showOutputPicker = false },
            )
        }

        AnimatedVisibility(
            visible = showEqualizer,
            enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
        ) {
            EqualizerScreen(
                dataDir = dataDir,
                onBack = { showEqualizer = false },
                onStateUpdated = { eqEnabled = it },
                isPlaying = isPlaying,
            )
        }

        val remoteMenuTrack = remoteTrackForMenu
        if (remoteMenuTrack != null) {
            val menuKey = OfflineDownloadsStore.trackKey(remoteMenuTrack.provider, remoteMenuTrack.id)
            RemoteTrackActionsDialog(
                track = remoteMenuTrack,
                isDownloaded = menuKey in downloadedEntries,
                isDownloading = menuKey in downloadingKeys,
                isFavorite = favoriteTrackKey(remoteMenuTrack.provider, remoteMenuTrack.id) in favoriteTrackKeys,
                onDismiss = { remoteTrackForMenu = null },
                onToggleFavorite = if (canUseNetwork && remoteMenuTrack.provider in FAVORITE_PROVIDERS) {
                    {
                        val target = remoteMenuTrack
                        remoteTrackForMenu = null
                        toggleRemoteFavorite(target)
                    }
                } else {
                    null
                },
                onPlayNext = {
                    remoteTrackForMenu = null
                    playNextRemote(remoteMenuTrack)
                },
                onAddToQueue = {
                    remoteTrackForMenu = null
                    addToQueueRemote(remoteMenuTrack)
                },
                onDownload = if (canUseNetwork) {
                    {
                        remoteTrackForMenu = null
                        downloadRemoteTrack(remoteMenuTrack)
                    }
                } else {
                    null
                },
                onRemoveDownload = {
                    remoteTrackForMenu = null
                    scope.launch(Dispatchers.IO) {
                        OfflineDownloadsStore.removeDownload(context, remoteMenuTrack.provider, remoteMenuTrack.id)
                    }
                },
                onStartRadio = if (remoteMenuTrack.provider == "youtube") {
                    {
                        remoteTrackForMenu = null
                        startRadioFromRemote(remoteMenuTrack)
                    }
                } else {
                    null
                },
                onGoToArtist = if (remoteMenuTrack.artist.isNotBlank()) {
                    {
                        remoteTrackForMenu = null
                        openRemoteArtist(remoteMenuTrack.artist, remoteMenuTrack.provider)
                    }
                } else {
                    null
                },
                onGoToAlbum = if (remoteMenuTrack.album.isNotBlank()) {
                    {
                        remoteTrackForMenu = null
                        openRemoteAlbum(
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
                onGoToArtist = if (addTrack.artist.isNotBlank()) {
                    {
                        trackForPlaylistDialog = null
                        openLocalArtist(addTrack.artist)
                    }
                } else {
                    null
                },
                onGoToAlbum = if (addTrack.album.isNotBlank()) {
                    {
                        trackForPlaylistDialog = null
                        openLocalAlbum(
                            addTrack.album,
                            addTrack.artist,
                            addTrack.albumArtUri.toString(),
                        )
                    }
                } else {
                    null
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
                onEditTags = {
                    trackForPlaylistDialog = null
                    trackForTagEditor = addTrack
                },
                onCreateNewClick = {
                    pendingTrackForNewPlaylist = addTrack
                    trackForPlaylistDialog = null
                    showCreatePlaylistDialog = true
                },
            )
        }

        val editTagTrack = trackForTagEditor
        if (editTagTrack != null) {
            AudioTagEditorDialog(
                track = editTagTrack,
                onDismiss = { trackForTagEditor = null },
                onSave = { track, tags -> persistEditedTags(track, tags, true) },
            )
        }

        if (showSmartPlaylistEditor) {
            SmartPlaylistEditorDialog(
                initial = editingSmartPlaylist,
                onDismiss = {
                    showSmartPlaylistEditor = false
                    editingSmartPlaylist = null
                },
                onSave = { saved ->
                    showSmartPlaylistEditor = false
                    editingSmartPlaylist = null
                    scope.launch {
                        smartPlaylists = withContext(Dispatchers.IO) {
                            SmartPlaylistsStore.upsert(context, saved)
                        }
                    }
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

        var lastToastTitle by remember { mutableStateOf("") }
        pendingFavoriteRemoval?.track?.title?.let { lastToastTitle = it }
        var lastLikeDestName by remember { mutableStateOf("") }
        var lastLikeAlreadyPresent by remember { mutableStateOf(false) }
        likeToast?.let {
            lastLikeDestName = it.destinationName
            lastLikeAlreadyPresent = it.alreadyPresent
        }
        val toastNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val toastBottomPad = toastNavInset + when {
            showQueue || showNowPlaying -> 16.dp
            activeDetail == null && nowPlaying != null -> 112.dp
            activeDetail == null -> 56.dp
            nowPlaying != null -> 76.dp
            else -> 16.dp
        }
        AnimatedVisibility(
            visible = pendingFavoriteRemoval != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 14.dp, end = 14.dp, bottom = toastBottomPad)
                .widthIn(max = 520.dp),
        ) {
            FavoriteUndoToast(
                trackTitle = lastToastTitle,
                onUndo = ::undoPendingFavoriteRemoval,
            )
        }
        AnimatedVisibility(
            visible = pendingFavoriteRemoval == null && likeToast != null,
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
                    likeToast?.let { current ->
                        likeDestDialogTrack = current.track to current.addedToStandardLikes
                        likeToast = null
                    }
                },
            )
        }
        val destDialogPair = likeDestDialogTrack
        if (destDialogPair != null) {
            LikeDestinationDialog(
                playlists = remotePlaylists,
                selectedPlaylistId = defaultLikePlaylist?.first,
                onSelect = { chosen ->
                    applyDefaultLikeDestination(destDialogPair.first, destDialogPair.second, chosen)
                },
                onDismiss = { likeDestDialogTrack = null },
            )
        }
    }
    }
    }
}

