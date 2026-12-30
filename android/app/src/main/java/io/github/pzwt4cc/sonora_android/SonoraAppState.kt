package io.github.pzwt4cc.sonora_android

import android.content.Context
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import io.github.pzwt4cc.sonora_android.data.ActiveDownloadItem
import io.github.pzwt4cc.sonora_android.data.AppUpdateStatus
import io.github.pzwt4cc.sonora_android.data.DownloadedTrackEntry
import io.github.pzwt4cc.sonora_android.data.LocalMusicScanner
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.data.PlayHistoryEntry
import io.github.pzwt4cc.sonora_android.data.PlaylistTransfer
import io.github.pzwt4cc.sonora_android.data.RadioStationItem
import io.github.pzwt4cc.sonora_android.data.SmartPlaylist
import io.github.pzwt4cc.sonora_android.data.remoteAlbumPinKey
import io.github.pzwt4cc.sonora_android.data.remotePlaylistPinKey
import io.github.pzwt4cc.sonora_android.i18n.AppLanguage
import io.github.pzwt4cc.sonora_android.i18n.AppStrings
import io.github.pzwt4cc.sonora_android.i18n.Stage2Strings
import io.github.pzwt4cc.sonora_android.i18n.Stage4Strings
import io.github.pzwt4cc.sonora_android.i18n.Stage5Strings
import io.github.pzwt4cc.sonora_android.i18n.stage2StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stringsForLanguage
import io.github.pzwt4cc.sonora_android.player.AudioRouteDevice
import io.github.pzwt4cc.sonora_android.player.AudioRouteMonitor
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import io.github.pzwt4cc.sonora_android.player.SleepTimerMode
import io.github.pzwt4cc.sonora_android.player.SonoraMediaCache
import io.github.pzwt4cc.sonora_android.ui.AlbumSortOption
import io.github.pzwt4cc.sonora_android.ui.ArtistSortOption
import io.github.pzwt4cc.sonora_android.ui.CoverTint
import io.github.pzwt4cc.sonora_android.ui.LibraryAlbum
import io.github.pzwt4cc.sonora_android.ui.LibraryArtist
import io.github.pzwt4cc.sonora_android.ui.LibraryDetail
import io.github.pzwt4cc.sonora_android.ui.LibraryTab
import io.github.pzwt4cc.sonora_android.ui.MainSection
import io.github.pzwt4cc.sonora_android.ui.MusicProviderOption
import io.github.pzwt4cc.sonora_android.ui.NowPlayingState
import io.github.pzwt4cc.sonora_android.ui.NowPlayingTab
import io.github.pzwt4cc.sonora_android.ui.PlaylistSortOption
import io.github.pzwt4cc.sonora_android.ui.RemoteSearchTab
import io.github.pzwt4cc.sonora_android.ui.RemoteSortOption
import io.github.pzwt4cc.sonora_android.ui.SonoraPalette
import io.github.pzwt4cc.sonora_android.ui.SonoraPrefs
import io.github.pzwt4cc.sonora_android.ui.TrackSortOption
import io.github.pzwt4cc.sonora_android.ui.buildAlbums
import io.github.pzwt4cc.sonora_android.ui.buildArtists
import io.github.pzwt4cc.sonora_android.ui.resolvePalette
import io.github.pzwt4cc.sonora_android.ui.sortLocalAlbums
import io.github.pzwt4cc.sonora_android.ui.sortLocalArtists
import io.github.pzwt4cc.sonora_android.ui.sortLocalPlaylists
import io.github.pzwt4cc.sonora_android.ui.sortLocalTracks
import io.github.pzwt4cc.sonora_android.ui.sortRemoteTracks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.AudioTags
import uniffi.sonora_ffi.EqStateSnapshot
import uniffi.sonora_ffi.PlaylistRecord
import uniffi.sonora_ffi.ProviderSessionSummary
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemoteGenre
import uniffi.sonora_ffi.RemoteGenreSection
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteSearchResults
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.ScrobbleTrackInput
import uniffi.sonora_ffi.ServerSmartPlaylist
import uniffi.sonora_ffi.SponsorBlockSegment
import uniffi.sonora_ffi.addTracksToPlaylist
import uniffi.sonora_ffi.createPlaylist
import kotlin.math.abs

internal sealed interface PendingPlaylistDelete {
    val name: String
    data class Local(val playlist: PlaylistRecord) : PendingPlaylistDelete {
        override val name: String get() = playlist.name
    }
    data class Smart(val playlist: SmartPlaylist) : PendingPlaylistDelete {
        override val name: String get() = playlist.name
    }
    data class ServerSmart(val playlist: ServerSmartPlaylist) : PendingPlaylistDelete {
        override val name: String get() = playlist.name
    }
    data class Remote(val playlist: RemotePlaylist) : PendingPlaylistDelete {
        override val name: String get() = playlist.title
    }
}

internal data class RemotePlaylistAddTarget(
    val provider: String,
    val subtitle: String,
    val trackIds: List<String>,
)

internal data class CopyLinkTarget(
    val provider: String,
    val kind: String,
    val id: String,
    val title: String,
    val artist: String = "",
)

internal class ScrobbleRuntimeState {
    var key: String? = null
    var providerSlug: String = "local"
    var input: ScrobbleTrackInput? = null
    var playedMs: Long = 0L
    var submitted: Boolean = false
}

internal data class PendingFavoriteRemoval(
    val id: Long,
    val track: RemoteTrack,
    val libraryIndex: Int,
)

internal data class InfoToastState(
    val id: Long,
    val message: String,
)

internal class SonoraAppState(
    val context: Context,
    val scope: CoroutineScope,
    val dataDir: String,
    val permission: String,
    val appVersion: String,
    val libraryPagerState: PagerState,
    val playerExpandAnim: Animatable<Float, AnimationVector1D>,
    private val sleepTimerModeState: State<SleepTimerMode>,
    private val downloadedEntriesState: State<Map<String, DownloadedTrackEntry>>,
    private val downloadingKeysState: State<Set<String>>,
    private val activeDownloadsState: State<Map<String, ActiveDownloadItem>>,
    private val cacheRevisionState: State<Int>,
    private val routeAppliedSnapshotState: State<EqStateSnapshot?>,
    private val audioCurrentDeviceState: State<AudioRouteDevice?>,
    private val audioConnectedDevicesState: State<List<AudioRouteDevice>>,
    private val audioPreferredDeviceIdState: State<String?>,
    private val isNetworkOnlineState: State<Boolean>,
    private val systemDarkState: State<Boolean>,
) {
    var onLaunchPermissions: (Array<String>) -> Unit = {}
    var onLaunchWriteRequest: (IntentSenderRequest) -> Unit = {}
    var onLaunchImportPlaylist: () -> Unit = {}
    var onLaunchPlaylistFromFolder: () -> Unit = {}
    var onLaunchExportPlaylist: (String) -> Unit = {}

    var settings by mutableStateOf(SonoraPrefs.load(context))
    var updateStatus by mutableStateOf<AppUpdateStatus>(AppUpdateStatus.Idle)
    var signedInProviders by mutableStateOf<Set<String>>(emptySet())
    var providerSessions by mutableStateOf<Map<String, ProviderSessionSummary>>(emptyMap())
    var showAccountScreen by mutableStateOf(false)
    var authTargetProvider by mutableStateOf<MusicProviderOption?>(null)
    var showYoutubeSignInChoice by mutableStateOf(false)
    var showLocalInRemote by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    var openSettingsOnAbout by mutableStateOf(false)
    var openSettingsAboutNonce by mutableIntStateOf(0)
    var showEqualizer by mutableStateOf(false)
    var showSleepTimerDialog by mutableStateOf(false)
    var showOutputPicker by mutableStateOf(false)
    var showDownloadsManager by mutableStateOf(false)
    var showRadioOverlay by mutableStateOf(false)
    var showLogsDialog by mutableStateOf(false)
    var showSubsonicFoldersDialog by mutableStateOf(false)
    var accountsRefreshNonce by mutableIntStateOf(0)
    var radioRefreshNonce by mutableIntStateOf(0)
    var serverSmartRefreshNonce by mutableIntStateOf(0)
    var radioStations by mutableStateOf<List<RadioStationItem>>(emptyList())
    var remoteGenres by mutableStateOf<List<RemoteGenre>>(emptyList())
    var remoteHomeSections by mutableStateOf<List<RemoteGenreSection>>(emptyList())
    var serverSmartPlaylists by mutableStateOf<List<ServerSmartPlaylist>>(emptyList())
    var serverSmartSupported by mutableStateOf(false)
    var editingServerSmartPlaylist by mutableStateOf<ServerSmartPlaylist?>(null)
    var showServerSmartEditor by mutableStateOf(false)
    var eqEnabled by mutableStateOf(false)
    var showNowPlaying by mutableStateOf(false)
    var nowPlayingTab by mutableStateOf(NowPlayingTab.Artwork)
    var activeCoverTint by mutableStateOf<CoverTint?>(null)
    var miniPlayerArtBounds by mutableStateOf<Rect?>(null)
    var miniPlayerBounds by mutableStateOf<Rect?>(null)
    var searchQuery by mutableStateOf("")
    var searchExpanded by mutableStateOf(false)
    var searchHistory by mutableStateOf<List<String>>(emptyList())
    var coverViewerModel by mutableStateOf<Any?>(null)
    var coverViewerOriginBounds by mutableStateOf<Rect?>(null)
    var coverViewerOriginCornerDp by mutableStateOf(8.dp)
    var mainSection by mutableStateOf(MainSection.Home)
    var selectedTab by mutableStateOf(LibraryTab.Tracks)
    var detailStack by mutableStateOf<List<LibraryDetail>>(emptyList())
    var returnToNowPlayingOnDetailBack by mutableStateOf(false)
    var pendingDropSongDetailAfterExpand by mutableStateOf(false)
    val activeDetail: LibraryDetail? get() = detailStack.lastOrNull()

    var playlists by mutableStateOf<List<PlaylistRecord>>(emptyList())
    var editingPlaylist by mutableStateOf<PlaylistRecord?>(null)
    var pendingPlaylistDelete by mutableStateOf<PendingPlaylistDelete?>(null)
    var pendingExportPlaylist by mutableStateOf<Pair<PlaylistRecord, List<LocalTrack>>?>(null)
    var smartPlaylists by mutableStateOf<List<SmartPlaylist>>(emptyList())
    var editingSmartPlaylist by mutableStateOf<SmartPlaylist?>(null)
    var showSmartPlaylistEditor by mutableStateOf(false)
    var showPlayHistory by mutableStateOf(false)
    var trackForTagEditor by mutableStateOf<LocalTrack?>(null)
    var pendingTagWrite by mutableStateOf<Pair<LocalTrack, AudioTags>?>(null)
    var showCreatePlaylistDialog by mutableStateOf(false)
    var trackForPlaylistDialog by mutableStateOf<LocalTrack?>(null)
    var pendingTrackForNewPlaylist by mutableStateOf<LocalTrack?>(null)
    var pendingTracksForNewPlaylist by mutableStateOf<List<LocalTrack>?>(null)
    var batchAddToPlaylistTracks by mutableStateOf<List<LocalTrack>?>(null)
    var selectedLocalTrackIds by mutableStateOf<Set<Long>>(emptySet())
    var selectedRemoteTracks by mutableStateOf<Map<String, RemoteTrack>>(emptyMap())
    var activeRemoteDetailTracks by mutableStateOf<List<RemoteTrack>>(emptyList())
    val scrobbleRuntime = ScrobbleRuntimeState()
    var scrobbleTransitionNonce by mutableIntStateOf(0)

    var remoteLibraryTracks by mutableStateOf<List<RemoteTrack>>(emptyList())
    var remotePlaylists by mutableStateOf<List<RemotePlaylist>>(emptyList())
    var playedRemoteCache by mutableStateOf<Map<String, RemoteTrack>>(emptyMap())
    var remoteSearchResults by mutableStateOf(RemoteSearchResults(emptyList(), emptyList(), emptyList(), emptyList()))
    var remoteSearchTab by mutableStateOf(RemoteSearchTab.Tracks)
    var remoteLoading by mutableStateOf(false)
    var remotePlaylistsLoading by mutableStateOf(false)
    var remoteSearching by mutableStateOf(false)
    var remoteError by mutableStateOf<String?>(null)
    var remoteRefreshNonce by mutableIntStateOf(0)
    var remoteSearchNonce by mutableIntStateOf(0)
    var localRefreshNonce by mutableIntStateOf(0)
    var isLocalRefreshing by mutableStateOf(false)
    var resolvingRemoteTrackId by mutableStateOf<String?>(null)
    var remotePlayJob: Job? = null
    var localQueueFillJob: Job? = null
    var historyPersistJob: Job? = null
    var loudnessJob: Job? = null
    var resolvingDetailJob: Job? = null
    val preloadedRemoteLoudness = HashMap<String, Pair<Float?, Float?>>()

    var activeRemoteQueue by mutableStateOf<List<RemoteTrack>>(emptyList())
    var remoteBaseQueue by mutableStateOf<List<RemoteTrack>>(emptyList())
    var activeRemoteIndex by mutableIntStateOf(-1)
    var remoteShuffleEnabled by mutableStateOf(false)
    var remoteSmartShuffleEnabled by mutableStateOf(false)
    var remoteSmartPickIds by mutableStateOf<Set<String>>(emptySet())
    var smartShuffleFetchNonce by mutableIntStateOf(0)
    var smartShuffleLastSeedId by mutableStateOf<String?>(null)
    var remoteEndedNonce by mutableIntStateOf(0)
    var remoteRetryNonce by mutableIntStateOf(0)
    var lastAutoRetriedRemoteKey by mutableStateOf<String?>(null)
    var upNextSeedId by mutableStateOf<String?>(null)
    var upNextTracks by mutableStateOf<List<RemoteTrack>>(emptyList())
    var upNextLoading by mutableStateOf(false)
    var providersLoaded by mutableStateOf(false)
    var remoteTrackForMenu by mutableStateOf<RemoteTrack?>(null)
    var remotePlaylistAddTarget by mutableStateOf<RemotePlaylistAddTarget?>(null)
    var showCreateRemotePlaylistDialog by mutableStateOf(false)
    var pendingRemoteTrackIdsForNewPlaylist by mutableStateOf<Pair<String, List<String>>?>(null)
    var editingRemotePlaylist by mutableStateOf<RemotePlaylist?>(null)
    var remotePlaylistIsPublic by mutableStateOf<Map<String, Boolean>>(emptyMap())
    var copyLinkTarget by mutableStateOf<CopyLinkTarget?>(null)
    var incomingDeepLinkUrl by mutableStateOf<String?>(null)
    var hiddenPlaylistTrackKeys by mutableStateOf<Set<String>>(emptySet())
    var favoriteTrackKeys by mutableStateOf<Set<String>>(emptySet())
    var favoriteAlbumKeys by mutableStateOf<Set<String>>(emptySet())
    var favoriteRemoteAlbums by mutableStateOf<List<RemoteAlbum>>(emptyList())
    var favoritesLoaded by mutableStateOf(false)
    var pendingFavoriteRemoval by mutableStateOf<PendingFavoriteRemoval?>(null)
    var pendingRemovalSeq by mutableLongStateOf(0L)
    var infoToast by mutableStateOf<InfoToastState?>(null)
    var infoToastSeq by mutableLongStateOf(0L)
    var youtubeGuestLibraryNoticeShown by mutableStateOf(false)
    var showYoutubeGuestLibraryModal by mutableStateOf(false)

    fun showInfoToast(message: String) {
        infoToastSeq += 1L
        infoToast = InfoToastState(id = infoToastSeq, message = message)
    }
    val localQueueVersionState = mutableIntStateOf(0)

    var hasAudioPermission by mutableStateOf(
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED,
    )
    var tracks by mutableStateOf<List<LocalTrack>>(emptyList())
    var playHistory by mutableStateOf<List<PlayHistoryEntry>>(emptyList())
    var playHistoryLoaded by mutableStateOf(false)
    var syncedPlayHistoryRef by mutableStateOf(playHistory)
    var pinnedRemotePlaylists by mutableStateOf<List<RemotePlaylist>>(emptyList())
    var pinnedRemoteAlbums by mutableStateOf<List<RemoteAlbum>>(emptyList())
    var pinnedLocalIds by mutableStateOf<List<String>>(emptyList())
    var pinnedLocalAlbumKeys by mutableStateOf<List<String>>(emptyList())

    var controller by mutableStateOf<MediaController?>(null)
    var isPlaying by mutableStateOf(false)
    var playWhenReady by mutableStateOf(false)
    var nowPlaying by mutableStateOf<NowPlayingState?>(null)
    val positionMsState = mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var shuffleEnabled by mutableStateOf(false)
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    var bottomChromeHeightPx by mutableIntStateOf(0)

    var isLocalFallback by mutableStateOf(false)
    var cachedTrackKeys by mutableStateOf<Set<String>>(emptySet())
    var sponsorSegments by mutableStateOf<List<SponsorBlockSegment>>(emptyList())
    var lastSkippedSegmentKey by mutableStateOf<String?>(null)

    val sleepTimerMode: SleepTimerMode get() = sleepTimerModeState.value
    val downloadedEntries: Map<String, DownloadedTrackEntry> get() = downloadedEntriesState.value
    val downloadingKeys: Set<String> get() = downloadingKeysState.value
    val activeDownloads: Map<String, ActiveDownloadItem> get() = activeDownloadsState.value
    val cacheRevision: Int get() = cacheRevisionState.value
    val routeAppliedSnapshot: EqStateSnapshot? get() = routeAppliedSnapshotState.value
    val audioCurrentDevice: AudioRouteDevice? get() = audioCurrentDeviceState.value
    val audioConnectedDevices: List<AudioRouteDevice> get() = audioConnectedDevicesState.value
    val audioPreferredDeviceId: String? get() = audioPreferredDeviceIdState.value
    val isNetworkOnline: Boolean get() = isNetworkOnlineState.value
    val systemDark: Boolean get() = systemDarkState.value

    val resolvedPalette: SonoraPalette by derivedStateOf {
        resolvePalette(
            themeId = settings.themeId,
            systemDark = systemDark,
            adaptiveTheme = settings.adaptiveTheme,
            coverTint = activeCoverTint,
        )
    }
    val themeModeKey: Triple<String, Boolean, Boolean>
        get() = Triple(settings.themeId, settings.adaptiveTheme, systemDark)
    var lastThemeModeKey by mutableStateOf(themeModeKey)
    var lastSystemBarDark by mutableStateOf<Boolean?>(null)

    val effectiveLanguage: AppLanguage by derivedStateOf {
        AppLanguage.resolveEffective(settings.appLanguage)
    }
    val strings: AppStrings by derivedStateOf {
        stringsForLanguage(effectiveLanguage)
    }
    val s2: Stage2Strings by derivedStateOf {
        stage2StringsFor(strings.localeTag)
    }
    val s4: Stage4Strings by derivedStateOf {
        stage4StringsFor(strings.localeTag)
    }
    val s5: Stage5Strings by derivedStateOf {
        stage5StringsFor(strings.localeTag)
    }

    val canUseNetwork: Boolean get() = isNetworkOnline && !settings.offlineMode
    val activeProvider: MusicProviderOption by derivedStateOf {
        MusicProviderOption.fromSlug(settings.musicProvider)
    }
    val isOnlineAuthorized: Boolean
        get() = activeProvider != MusicProviderOption.Offline && activeProvider.slug in signedInProviders
    val isRemoteMode: Boolean
        get() = isOnlineAuthorized && (settings.offlineMode || (isNetworkOnline && !isLocalFallback))
    val isYoutubeGuest: Boolean
        get() = activeProvider == MusicProviderOption.YouTubeMusic &&
            providerSessions["youtube"]?.isGuest == true
    val viewingLocalLibrary: Boolean
        get() = !isRemoteMode || (mainSection == MainSection.Library && (showLocalInRemote || isYoutubeGuest))

    val showingOnlineLibrary: Boolean get() = isRemoteMode && canUseNetwork
    val showingRemoteOffline: Boolean get() = isRemoteMode && !canUseNetwork
    val searchHistoryScope: String get() = if (isRemoteMode && !viewingLocalLibrary) activeProvider.slug else "local"
    val hasTrackSelection: Boolean
        get() = selectedLocalTrackIds.isNotEmpty() || selectedRemoteTracks.isNotEmpty()
    val selectedRemoteTrackKeys: Set<String> get() = selectedRemoteTracks.keys

    val downloadedForProvider: List<RemoteTrack> by derivedStateOf {
        downloadedEntries.values
            .filter { it.provider == activeProvider.slug }
            .map { it.toRemoteTrack() }
    }
    val allDownloadedRemote: List<RemoteTrack> by derivedStateOf {
        downloadedEntries.values.map { it.toRemoteTrack() }
    }

    val discoveredFolders: List<String> by derivedStateOf {
        LocalMusicScanner.discoverFolders(tracks)
    }
    val folderFilteredTracks: List<LocalTrack> by derivedStateOf {
        LocalMusicScanner.filterByFolders(tracks, settings.includedFolders)
    }
    val visibleTracks: List<LocalTrack> by derivedStateOf {
        if (settings.hideShortTracks) {
            folderFilteredTracks.filter { it.durationMs >= 30_000L }
        } else {
            folderFilteredTracks
        }
    }
    val trackByUri: Map<String, LocalTrack> by derivedStateOf {
        visibleTracks.associateBy { it.contentUri.toString() }
    }
    val trackById: Map<String, LocalTrack> by derivedStateOf {
        visibleTracks.associateBy { it.id.toString() }
    }
    val playCounts: Map<String, Int> by derivedStateOf {
        buildMap {
            playHistory.forEach { entry ->
                if (entry.uri.isNotBlank()) put(entry.uri, entry.playCount)
                if (entry.provider == "local" && entry.id.isNotBlank()) {
                    put(entry.id, entry.playCount)
                }
            }
        }
    }
    val recentTracks: List<LocalTrack> by derivedStateOf {
        playHistory.mapNotNull { entry ->
            if (entry.uri.startsWith("remote:")) {
                null
            } else {
                trackByUri[entry.uri] ?: trackById[entry.id]
            }
        }.take(20)
    }
    val activeRemoteQueueIds: Set<String> by derivedStateOf {
        activeRemoteQueue.mapTo(HashSet(activeRemoteQueue.size)) { it.id }
    }
    val remoteTrackByKey: Map<String, RemoteTrack> by derivedStateOf {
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
                            explicit = false,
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
    val recentRemoteTracks: List<RemoteTrack> by derivedStateOf {
        playHistory.mapNotNull { remoteTrackByKey[it.uri] }.take(20)
    }

    val albums: List<LibraryAlbum> by derivedStateOf { buildAlbums(visibleTracks) }
    val artists: List<LibraryArtist> by derivedStateOf { buildArtists(visibleTracks) }
    val activePinnedRemote: List<RemotePlaylist> by derivedStateOf {
        pinnedRemotePlaylists.filter { it.provider == activeProvider.slug }
    }
    val pinnedRemoteKeySet: Set<String> by derivedStateOf {
        activePinnedRemote.mapTo(HashSet()) { remotePlaylistPinKey(it) }
    }
    val activePinnedRemoteAlbums: List<RemoteAlbum> by derivedStateOf {
        pinnedRemoteAlbums.filter { it.provider == activeProvider.slug }
    }
    val pinnedRemoteAlbumKeySet: Set<String> by derivedStateOf {
        activePinnedRemoteAlbums.mapTo(HashSet()) { remoteAlbumPinKey(it) }
    }
    val pinnedLocalPlaylists: List<PlaylistRecord> by derivedStateOf {
        val byId = playlists.associateBy { it.id }
        pinnedLocalIds.mapNotNull { byId[it] }
    }
    val pinnedLocalAlbums: List<LibraryAlbum> by derivedStateOf {
        val byKey = albums.associateBy { it.key }
        pinnedLocalAlbumKeys.mapNotNull { byKey[it] }
    }

    val trackSortOption: TrackSortOption by derivedStateOf { TrackSortOption.fromId(settings.trackSort) }
    val albumSortOption: AlbumSortOption by derivedStateOf { AlbumSortOption.fromId(settings.albumSort) }
    val artistSortOption: ArtistSortOption by derivedStateOf { ArtistSortOption.fromId(settings.artistSort) }
    val playlistSortOption: PlaylistSortOption by derivedStateOf { PlaylistSortOption.fromId(settings.playlistSort) }
    val remoteSortOption: RemoteSortOption by derivedStateOf { RemoteSortOption.fromId(settings.remoteSort) }

    val filteredTracks: List<LocalTrack> by derivedStateOf {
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
    val filteredAlbums: List<LibraryAlbum> by derivedStateOf {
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
    val filteredArtists: List<LibraryArtist> by derivedStateOf {
        val query = searchQuery.trim()
        val matching = if (query.isEmpty()) {
            artists
        } else {
            artists.filter { it.name.contains(query, ignoreCase = true) }
        }
        sortLocalArtists(matching, artistSortOption)
    }
    val filteredPlaylists: List<PlaylistRecord> by derivedStateOf {
        val query = searchQuery.trim()
        val matching = if (query.isEmpty()) {
            playlists
        } else {
            playlists.filter { it.name.contains(query, ignoreCase = true) }
        }
        sortLocalPlaylists(matching, playlistSortOption)
    }

    val activeRemoteTrack: RemoteTrack?
        get() = activeRemoteQueue.getOrNull(activeRemoteIndex)

    val validSponsorSegments: List<SponsorBlockSegment> by derivedStateOf {
        if (durationMs <= 0L) {
            emptyList()
        } else {
            sponsorSegments.filter { seg ->
                seg.endMs > seg.startMs &&
                    abs(seg.videoDurationMs.toLong() - durationMs) <= 2_000L
            }
        }
    }
    val sponsorSkipRanges: List<Pair<Float, Float>> by derivedStateOf {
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

    val isSearchFiltering: Boolean get() = searchQuery.trim().isNotEmpty()
    val isRemoteSearchActive: Boolean get() = showingOnlineLibrary && isSearchFiltering
    val showLocalLibraryPager: Boolean
        get() = viewingLocalLibrary &&
            mainSection == MainSection.Library &&
            !searchExpanded &&
            !isSearchFiltering &&
            activeDetail == null

    val baseDisplayedRemoteTracks: List<RemoteTrack> by derivedStateOf {
        when {
            showingRemoteOffline && isSearchFiltering -> {
                val q = searchQuery.trim()
                downloadedForProvider.filter { tr ->
                    tr.title.contains(q, ignoreCase = true) ||
                        tr.artist.contains(q, ignoreCase = true) ||
                        tr.album.contains(q, ignoreCase = true)
                }
            }
            showingRemoteOffline -> downloadedForProvider
            isYoutubeGuest && !isRemoteSearchActive -> downloadedForProvider
            isRemoteSearchActive -> remoteSearchResults.tracks
            else -> remoteLibraryTracks
        }
    }
    val displayedRemoteTracks: List<RemoteTrack> by derivedStateOf {
        if (isRemoteSearchActive) {
            baseDisplayedRemoteTracks
        } else {
            sortRemoteTracks(baseDisplayedRemoteTracks, remoteSortOption)
        }
    }
    val effectiveRemoteTracks: List<RemoteTrack>
        get() = if (showingRemoteOffline) downloadedForProvider else remoteLibraryTracks
    val effectiveRemotePlaylists: List<RemotePlaylist>
        get() = if (showingRemoteOffline) emptyList() else remotePlaylists
    val effectivePinnedRemote: List<RemotePlaylist>
        get() = if (showingRemoteOffline) emptyList() else activePinnedRemote
    val effectivePinnedRemoteAlbums: List<RemoteAlbum>
        get() = if (showingRemoteOffline) emptyList() else activePinnedRemoteAlbums
    val effectiveRecentRemote: List<RemoteTrack> by derivedStateOf {
        if (showingRemoteOffline) {
            val offlineKeys = HashSet<String>().apply {
                downloadedForProvider.forEach { add("${it.provider}:${it.id}") }
                addAll(cachedTrackKeys)
            }
            recentRemoteTracks.filter { "${it.provider}:${it.id}" in offlineKeys }
        } else {
            recentRemoteTracks
        }
    }
    val isRemoteBusy: Boolean
        get() = when {
            showingRemoteOffline -> false
            isRemoteSearchActive -> remoteSearching
            else -> remoteLoading
        }
    val isRefreshing: Boolean
        get() = if (isRemoteMode && !viewingLocalLibrary) {
            isRemoteBusy || (!showingRemoteOffline && mainSection == MainSection.Home && remotePlaylistsLoading)
        } else {
            isLocalRefreshing
        }

    val isNowPlayingMounted: Boolean by derivedStateOf {
        (showNowPlaying || playerExpandAnim.value > 0.001f) && nowPlaying != null
    }
    val isNowPlayingCovering: Boolean by derivedStateOf {
        showNowPlaying && nowPlaying != null && playerExpandAnim.value >= 0.999f
    }
    val isHomeVisible: Boolean
        get() = !searchExpanded &&
            !isSearchFiltering &&
            mainSection == MainSection.Home &&
            activeDetail == null &&
            !isNowPlayingCovering &&
            !showSettings &&
            !showPlayHistory &&
            !showDownloadsManager &&
            !showRadioOverlay &&
            !showEqualizer &&
            !showAccountScreen &&
            authTargetProvider == null

    var homeRecentLocalTracks by mutableStateOf<List<LocalTrack>>(emptyList())
    var homeRecentRemoteTracks by mutableStateOf<List<RemoteTrack>>(emptyList())
    var syncedHomeProvider by mutableStateOf(activeProvider.slug)
    var syncedHomeRemoteMode by mutableStateOf(isRemoteMode)
    var syncedRemoteOffline by mutableStateOf(showingRemoteOffline)
}

@Composable
internal fun rememberSonoraAppState(context: Context): SonoraAppState {
    val scope = rememberCoroutineScope()
    val dataDir = remember(context) { context.filesDir.absolutePath }
    val permission = remember { audioPermission() }
    val appVersion = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0"
        }.getOrDefault("0.1.0")
    }
    val libraryPagerState = rememberPagerState(
        initialPage = LibraryTab.Tracks.ordinal,
        pageCount = { LibraryTab.entries.size },
    )
    val playerExpandAnim = remember { Animatable(0f) }

    val sleepTimerModeState = PlaybackService.sleepTimerMode.collectAsState()
    val downloadedEntriesState = OfflineDownloadsStore.entries.collectAsState()
    val downloadingKeysState = OfflineDownloadsStore.downloadingKeys.collectAsState()
    val activeDownloadsState = OfflineDownloadsStore.activeDownloads.collectAsState()
    val cacheRevisionState = SonoraMediaCache.cacheVersion.collectAsState()
    val routeAppliedSnapshotState = AudioRouteMonitor.appliedSnapshot.collectAsState()
    val audioCurrentDeviceState = AudioRouteMonitor.currentDevice.collectAsState()
    val audioConnectedDevicesState = AudioRouteMonitor.connectedDevices.collectAsState()
    val audioPreferredDeviceIdState = AudioRouteMonitor.preferredDeviceId.collectAsState()
    val isNetworkOnlineState = rememberUpdatedState(rememberIsNetworkOnline(context))
    val systemDarkState = rememberUpdatedState(isSystemInDarkTheme())

    val state = remember(context, dataDir, permission, appVersion, libraryPagerState, playerExpandAnim) {
        SonoraAppState(
            context = context,
            scope = scope,
            dataDir = dataDir,
            permission = permission,
            appVersion = appVersion,
            libraryPagerState = libraryPagerState,
            playerExpandAnim = playerExpandAnim,
            sleepTimerModeState = sleepTimerModeState,
            downloadedEntriesState = downloadedEntriesState,
            downloadingKeysState = downloadingKeysState,
            activeDownloadsState = activeDownloadsState,
            cacheRevisionState = cacheRevisionState,
            routeAppliedSnapshotState = routeAppliedSnapshotState,
            audioCurrentDeviceState = audioCurrentDeviceState,
            audioConnectedDevicesState = audioConnectedDevicesState,
            audioPreferredDeviceIdState = audioPreferredDeviceIdState,
            isNetworkOnlineState = isNetworkOnlineState,
            systemDarkState = systemDarkState,
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        state.hasAudioPermission = ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }
    val writeRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val pending = state.pendingTagWrite
        state.pendingTagWrite = null
        if (result.resultCode == android.app.Activity.RESULT_OK && pending != null) {
            state.persistEditedTags(pending.first, pending.second, false)
        }
    }
    val importPlaylistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val localTracks = state.visibleTracks
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val rawText = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        .orEmpty()
                    val displayName = context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                    val playlistName = displayName
                        ?.substringBeforeLast('.')
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: "Imported playlist"
                    val entries = PlaylistTransfer.parsePlaylistText(rawText)
                    val matched = PlaylistTransfer.matchLocalTracks(entries, localTracks)
                    if (matched.isEmpty()) {
                        Triple<String, Int, Int>(playlistName, 0, entries.size)
                    } else {
                        val created = createPlaylist(dataDir, playlistName)
                        if (created != null) {
                            addTracksToPlaylist(
                                dataDir,
                                created.id,
                                matched.map { it.contentUri.toString() },
                            )
                        }
                        Triple(created?.name ?: playlistName, matched.size, entries.size)
                    }
                }
            }
            result.onSuccess { (name, matchedCount, totalCount) ->
                if (matchedCount == 0) {
                    Toast.makeText(context, state.s5.importNoMatchesToast, Toast.LENGTH_SHORT).show()
                } else {
                    state.refreshPlaylists()
                    Toast.makeText(
                        context,
                        state.s5.importedPlaylistToast(name, matchedCount, totalCount),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.localizedMessage ?: state.s5.importNoMatchesToast,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val exportPlaylistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        val pending = state.pendingExportPlaylist
        state.pendingExportPlaylist = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val content = PlaylistTransfer.exportToM3u8(pending.first.name, pending.second)
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write(content)
                    } ?: error("Cannot open output file")
                }
            }
            outcome.onSuccess {
                Toast.makeText(context, state.s5.exportedPlaylistToast, Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.localizedMessage ?: "Export failed",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    state.onLaunchPermissions = { perms -> permissionsLauncher.launch(perms) }
    state.onLaunchWriteRequest = { req -> writeRequestLauncher.launch(req) }
    val playlistFromFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val rel = uri?.let { LocalMusicScanner.treeUriToRelativePath(it) }
            ?: return@rememberLauncherForActivityResult
        val folderName = rel.trimEnd('/').substringAfterLast('/').ifBlank { "Folder playlist" }
        val localTracks = state.visibleTracks
        scope.launch {
            val matched = localTracks.filter { tr ->
                LocalMusicScanner.normalizeFolderPath(tr.relativePath).startsWith(rel, ignoreCase = true)
            }
            if (matched.isEmpty()) {
                Toast.makeText(context, state.strings.folderNoTracksToast, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val addedCount = withContext(Dispatchers.IO) {
                val created = createPlaylist(dataDir, folderName) ?: return@withContext -1
                addTracksToPlaylist(dataDir, created.id, matched.map { it.contentUri.toString() }).toInt()
            }
            if (addedCount > 0) {
                state.refreshPlaylists()
                Toast.makeText(
                    context,
                    state.s5.importedPlaylistToast(folderName, addedCount, matched.size),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                Toast.makeText(context, state.strings.folderNoTracksToast, Toast.LENGTH_SHORT).show()
            }
        }
    }
    state.onLaunchImportPlaylist = { importPlaylistLauncher.launch(arrayOf("*/*")) }
    state.onLaunchPlaylistFromFolder = { playlistFromFolderLauncher.launch(null) }
    state.onLaunchExportPlaylist = { suggestedName -> exportPlaylistLauncher.launch(suggestedName) }

    return state
}
