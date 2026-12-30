package io.github.pzwt4cc.sonora_android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.github.pzwt4cc.sonora_android.data.LocalMusicScanner
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.ui.NowPlayingState
import io.github.pzwt4cc.sonora_android.ui.PROVIDER_OFFLINE
import io.github.pzwt4cc.sonora_android.ui.SonoraBg
import io.github.pzwt4cc.sonora_android.ui.LocalCoverViewerOrigin
import io.github.pzwt4cc.sonora_android.ui.SonoraPrefs
import io.github.pzwt4cc.sonora_android.ui.SonoraThemeState
import io.github.pzwt4cc.sonora_android.ui.WelcomeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uniffi.sonora_ffi.SonoraException

internal fun hasValidatedInternet(cm: ConnectivityManager?): Boolean {
    cm ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    val notSuspended = Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
        notSuspended
}

internal fun isRemoteConnectivityFailure(err: Throwable): Boolean = when (err) {
    is SonoraException.AuthExpired,
    is SonoraException.NotSignedIn,
    is SonoraException.UnsupportedProvider -> false
    else -> true
}

@Composable
internal fun rememberIsNetworkOnline(context: Context): Boolean {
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
    private var pendingIncomingLink by mutableStateOf<String?>(null)
    private var openNowPlayingNonce by mutableStateOf(0)
    private var openUpdatesNonce by mutableStateOf(0)

    private fun extractIncomingLink(intent: Intent?): String? =
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.dataString?.takeIf { it.isNotBlank() }
        } else {
            null
        }

    private fun handleIntent(intent: Intent?) {
        extractIncomingLink(intent)?.let { pendingIncomingLink = it }
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false) == true) {
            openNowPlayingNonce++
            intent.removeExtra(EXTRA_OPEN_NOW_PLAYING)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_UPDATES, false) == true) {
            openUpdatesNonce++
            intent.removeExtra(EXTRA_OPEN_UPDATES)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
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
                        incomingLink = pendingIncomingLink,
                        onIncomingLinkConsumed = { pendingIncomingLink = null },
                        openNowPlayingNonce = openNowPlayingNonce,
                        openUpdatesNonce = openUpdatesNonce,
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    companion object {
        internal const val EXTRA_OPEN_NOW_PLAYING = "io.github.pzwt4cc.sonora_android.OPEN_NOW_PLAYING"
        internal const val EXTRA_OPEN_UPDATES = "io.github.pzwt4cc.sonora_android.OPEN_UPDATES"
    }
}

internal fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

internal fun requiredPlayerPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

internal fun LocalTrack.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(contentUri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(albumArtUri)
                .setDurationMs(durationMs.takeIf { it > 0L })
                .build(),
        )
        .build()

internal const val EXTRA_TRACK_EXPLICIT = "sonora.track.explicit"

internal fun MediaItem.toNowPlaying(): NowPlayingState =
    NowPlayingState(
        mediaId = mediaId,
        title = mediaMetadata.title?.toString().orEmpty().ifBlank { "Unknown Title" },
        artist = mediaMetadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
        album = mediaMetadata.albumTitle?.toString().orEmpty(),
        artworkUri = mediaMetadata.artworkUri,
        isExplicit = mediaMetadata.extras?.getBoolean(EXTRA_TRACK_EXPLICIT, false) == true,
    )

@Composable
private fun SonoraLibraryScreen(
    incomingLink: String? = null,
    onIncomingLinkConsumed: () -> Unit = {},
    openNowPlayingNonce: Int = 0,
    openUpdatesNonce: Int = 0,
    onSystemBarStyleChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val state = rememberSonoraAppState(context)
    var handledNowPlayingNonce by remember { mutableStateOf(0) }
    var handledUpdatesNonce by remember { mutableStateOf(0) }

    LaunchedEffect(incomingLink) {
        if (!incomingLink.isNullOrBlank()) {
            state.incomingDeepLinkUrl = incomingLink
            onIncomingLinkConsumed()
        }
    }

    LaunchedEffect(openNowPlayingNonce, state.nowPlaying != null) {
        if (openNowPlayingNonce != handledNowPlayingNonce && state.nowPlaying != null) {
            state.openNowPlaying()
            handledNowPlayingNonce = openNowPlayingNonce
        }
    }

    LaunchedEffect(openUpdatesNonce, state.settings.onboardingCompleted) {
        if (openUpdatesNonce != handledUpdatesNonce && state.settings.onboardingCompleted) {
            state.openSettingsOnAbout = true
            state.openSettingsAboutNonce++
            state.showSettings = true
            handledUpdatesNonce = openUpdatesNonce
        }
    }

    SonoraAppEffects(
        state = state,
        onSystemBarStyleChange = onSystemBarStyleChange,
    )

    val layoutDirection = if (state.effectiveLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppStrings provides state.strings,
        LocalLayoutDirection provides layoutDirection,
    ) {
        if (!state.settings.onboardingCompleted) {
            WelcomeScreen(
                dataDir = state.dataDir,
                onSelectOffline = {
                    state.requestAllPlayerPermissionsNow()
                    val updated = state.settings.copy(
                        musicProvider = PROVIDER_OFFLINE,
                        onboardingCompleted = true,
                    )
                    state.settings = updated
                    state.scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                },
                onAuthenticated = { provider ->
                    state.requestAllPlayerPermissionsNow()
                    state.signedInProviders = state.signedInProviders + provider.slug
                    val updated = state.settings.copy(
                        musicProvider = provider.slug,
                        onboardingCompleted = true,
                    )
                    state.settings = updated
                    state.scope.launch(Dispatchers.IO) { SonoraPrefs.save(context, updated) }
                    state.refreshSignedInProviders()
                },
            )
        } else {
            CompositionLocalProvider(
                LocalCoverViewerOrigin provides { rect, cornerDp ->
                    state.coverViewerOriginBounds = rect
                    state.coverViewerOriginCornerDp = cornerDp
                },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SonoraBg),
                ) {
                    SonoraMainContent(state)
                    SonoraOverlays(state)
                    SonoraDialogs(state)
                }
            }
        }
    }
}
