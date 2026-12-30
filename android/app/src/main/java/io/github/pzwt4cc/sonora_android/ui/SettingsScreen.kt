package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.AppUpdateStatus
import io.github.pzwt4cc.sonora_android.data.UPDATE_CHANNEL_NIGHTLY
import io.github.pzwt4cc.sonora_android.data.UPDATE_CHANNEL_STABLE
import io.github.pzwt4cc.sonora_android.data.OfflineDownloadsStore
import io.github.pzwt4cc.sonora_android.i18n.AppLanguage
import io.github.pzwt4cc.sonora_android.i18n.AppStrings
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.EqStrings
import io.github.pzwt4cc.sonora_android.i18n.Stage2Strings
import io.github.pzwt4cc.sonora_android.i18n.Stage3Strings
import io.github.pzwt4cc.sonora_android.i18n.eqStringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage2StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage3StringsFor
import io.github.pzwt4cc.sonora_android.player.SonoraMediaCache

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.github.pzwt4cc.sonora_android.data.LocalMusicScanner
import io.github.pzwt4cc.sonora_android.i18n.Stage4Strings
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import uniffi.sonora_ffi.ProviderSessionSummary
import kotlin.math.roundToInt

private const val PREFS_NAME = "sonora_settings"
private const val KEY_HIDE_SHORT = "hide_short_tracks"
private const val KEY_TRACK_NUMBERS = "show_track_numbers"
private const val KEY_COMPACT_LIST = "compact_track_list"
private const val KEY_SHOW_LIST_COVERS = "show_list_covers"
private const val KEY_SETTINGS_SCHEMA_VERSION = "settings_schema_version"
private const val CURRENT_SETTINGS_SCHEMA_VERSION = 4
private const val KEY_AMBIENT_BACKDROP = "ambient_backdrop"
private const val KEY_DYNAMIC_ACCENT = "dynamic_accent"
private const val KEY_SHOW_TIME_LEFT = "show_time_left"
private const val KEY_PLAYER_BAR_ISLAND = "player_bar_island"
private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
private const val KEY_PAUSE_ON_NOISY = "pause_on_noisy"
private const val KEY_GAPLESS_PLAYBACK = "gapless_playback"
private const val KEY_MUSIC_PROVIDER = "music_provider"
private const val KEY_APP_LANGUAGE = "app_language"
private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
private const val KEY_PERMISSIONS_PROMPTED = "permissions_prompted"
private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
private const val KEY_UPDATE_CHANNEL = "update_channel"
private const val KEY_LIKE_DEST_ID_PREFIX = "like_dest_id_"
private const val KEY_LIKE_DEST_TITLE_PREFIX = "like_dest_title_"
private const val KEY_VISUALIZER_STYLE = "visualizer_style"
private const val KEY_VISUALIZER_SCREENS = "visualizer_screens"
private const val KEY_NORMALIZE_LOUDNESS = "normalize_loudness"
private const val KEY_SPONSORBLOCK = "sponsorblock"
private const val KEY_STREAM_QUALITY = "stream_quality"
private const val KEY_SUBSONIC_FORMAT = "subsonic_format"
private const val KEY_SUBSONIC_BITRATE = "subsonic_bitrate"
private const val KEY_KEEP_TRACKS = "keep_tracks"
private const val KEY_CACHE_GB = "cache_gb"
private const val KEY_OFFLINE_MODE = "offline_mode"
private const val KEY_THEME_ID = "theme_id"
private const val KEY_ADAPTIVE_THEME = "adaptive_theme"
private const val KEY_LYRICS_ENABLED = "lyrics_enabled"
private const val KEY_KARAOKE_LYRICS = "karaoke_lyrics"
private const val KEY_BLUR_LYRICS = "blur_lyrics"
private const val KEY_SCROLL_PLAIN_LYRICS = "scroll_plain_lyrics"
private const val KEY_ROMANIZED_LYRICS = "romanized_lyrics"
private const val KEY_ROMANIZED_FIRST = "romanized_first"
private const val KEY_ROMANIZATION_SCRIPTS = "romanization_scripts"
private const val KEY_REDUCE_ANIMATIONS = "reduce_animations"
private const val KEY_FULLSCREEN_LYRICS_SCALE = "fullscreen_lyrics_scale"
private const val KEY_LYRICS_FOR_LOCAL_FILES = "lyrics_for_local_files"
private const val KEY_LYRICS_WORD_SYNCED_FIRST = "lyrics_word_synced_first"
private const val KEY_LYRICS_PROVIDER_ORDER = "lyrics_provider_order"
private const val KEY_ENABLED_LYRICS_PROVIDERS = "enabled_lyrics_providers"
private const val KEY_INCLUDED_FOLDERS = "included_folders"
private const val KEY_SCROBBLE_PROVIDERS_DISABLED = "scrobble_providers_disabled"
private const val KEY_TRACK_SORT = "track_sort"
private const val KEY_ALBUM_SORT = "album_sort"
private const val KEY_ARTIST_SORT = "artist_sort"
private const val KEY_PLAYLIST_SORT = "playlist_sort"
private const val KEY_REMOTE_SORT = "remote_sort"

internal val DEFAULT_LYRICS_PROVIDERS: List<String> = listOf(
    "Local",
    "Subsonic",
    "Jellyfin",
    "Plex",
    "Unison",
    "Apple Music",
    "YouTube Music",
    "LrcLib",
    "Kugou",
    "NetEase",
    "Genius",
)

// Match desktop default: Kugou, NetEase, and Genius start switched off.
internal val DEFAULT_ENABLED_LYRICS_PROVIDERS: Set<String> =
    DEFAULT_LYRICS_PROVIDERS.dropLast(3).toSet()

internal val DEFAULT_VISUALIZER_SCREENS: Set<String> = setOf("cover")

internal val DEFAULT_ROMANIZATION_SCRIPTS: Set<String> = setOf(
    "Japanese",
    "Chinese",
    "Korean",
)

internal const val MIN_LYRICS_SCALE = 0.6f
internal const val MAX_LYRICS_SCALE = 2.0f

internal const val PROVIDER_OFFLINE = "offline"

internal val DEFAULT_SCROBBLE_PROVIDERS_DISABLED: Set<String> = setOf(
    "local",
    "youtube",
    "tidal",
    "deezer",
    "subsonic",
    "jellyfin",
    "plex",
    "soundcloud",
)

internal enum class RomanizationScriptOption(val id: String) {
    Japanese("Japanese"),
    Chinese("Chinese"),
    Korean("Korean"),
    Cyrillic("Cyrillic"),
    Greek("Greek"),
    Arabic("Arabic"),
    Other("Other");

    fun label(s3: Stage3Strings): String = when (this) {
        Japanese -> s3.scriptJapanese
        Chinese -> s3.scriptChinese
        Korean -> s3.scriptKorean
        Cyrillic -> s3.scriptCyrillic
        Greek -> s3.scriptGreek
        Arabic -> s3.scriptArabic
        Other -> s3.scriptOther
    }
}

internal fun lyricsProviderLabel(provider: String, s3: Stage3Strings): String = when (provider) {
    "Local" -> s3.providerLocal
    "Subsonic" -> s3.providerSubsonic
    "Jellyfin" -> s3.providerJellyfin
    "Plex" -> s3.providerPlex
    "YouTube Music" -> s3.providerYoutube
    "Apple Music" -> s3.providerLrcRed
    "Unison" -> "Unison"
    "LrcLib" -> s3.providerLrclib
    "Kugou" -> s3.providerKugou
    "NetEase" -> s3.providerNetease
    "Genius" -> "Genius"
    else -> provider
}

internal const val SOURCE_URL = "https://github.com/sonorahq/sonora"
internal const val FORK_URL = "https://github.com/pzwt4cc/sonora-android"
internal const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

internal enum class VisualizerStyleOption(val id: String) {
    None("none"),
    Bars("bars"),
    Wave("wave"),
    Both("both");

    fun label(strings: EqStrings): String = when (this) {
        None -> strings.visualizerNone
        Bars -> strings.visualizerBars
        Wave -> strings.visualizerWave
        Both -> strings.visualizerBoth
    }

    companion object {
        fun fromId(id: String?): VisualizerStyleOption =
            entries.firstOrNull { it.id == id } ?: Wave
    }
}

internal enum class MusicProviderOption(val slug: String, val displayName: String) {
    Offline(PROVIDER_OFFLINE, "Offline"),
    YouTubeMusic("youtube", "YouTube Music"),
    Spotify("spotify", "Spotify"),
    Tidal("tidal", "TIDAL"),
    Deezer("deezer", "Deezer"),
    SoundCloud("soundcloud", "SoundCloud"),
    Subsonic("subsonic", "Subsonic"),
    Jellyfin("jellyfin", "Jellyfin"),
    Plex("plex", "Plex");

    fun label(strings: AppStrings): String =
        if (this == Offline) strings.providerOfflineLabel else displayName

    @DrawableRes
    fun iconRes(): Int = when (this) {
        Offline -> R.drawable.ic_sonora_music_note
        YouTubeMusic -> R.drawable.ic_provider_youtube
        Spotify -> R.drawable.ic_provider_spotify
        Tidal -> R.drawable.ic_provider_tidal
        Deezer -> R.drawable.ic_provider_deezer
        SoundCloud -> R.drawable.ic_provider_soundcloud
        Subsonic -> R.drawable.ic_provider_subsonic
        Jellyfin -> R.drawable.ic_provider_jellyfin
        Plex -> R.drawable.ic_provider_plex
    }

    fun brandColor(): Color = when (this) {
        Offline -> SonoraTextPrimary
        YouTubeMusic -> Color(0xFFFF0033)
        Spotify -> Color(0xFF1DB954)
        Tidal -> SonoraTextPrimary
        Deezer -> Color(0xFFA238FF)
        SoundCloud -> Color(0xFFFF5500)
        Subsonic -> Color(0xFFFFA31A)
        Jellyfin -> Color(0xFF00A4DC)
        Plex -> Color(0xFFE5A00D)
    }

    companion object {
        fun fromSlug(slug: String?): MusicProviderOption =
            entries.firstOrNull { it.slug == slug } ?: Offline
    }
}

internal data class SonoraSettingsState(
    val hideShortTracks: Boolean = true,
    val showTrackNumbers: Boolean = true,
    val compactTrackList: Boolean = false,
    val showListCovers: Boolean = true,
    val ambientBackdrop: Boolean = true,
    val dynamicAccent: Boolean = true,
    val showTimeLeft: Boolean = false,
    val playerBarIsland: Boolean = false,
    val keepScreenOn: Boolean = false,
    val pauseOnNoisy: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val musicProvider: String = PROVIDER_OFFLINE,
    val appLanguage: String = AppLanguage.System.id,
    val onboardingCompleted: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val updateChannel: String = UPDATE_CHANNEL_STABLE,
    val visualizerStyle: String = VisualizerStyleOption.Wave.id,
    val visualizerScreens: Set<String> = DEFAULT_VISUALIZER_SCREENS,
    val normalizeLoudness: Boolean = false,
    val sponsorblock: Boolean = false,
    val streamQuality: String = "hi-res",
    val subsonicFormat: String = "",
    val subsonicBitrate: Int = 0,
    val keepTracks: Boolean = true,
    val cacheGb: Int = 2,
    val offlineMode: Boolean = false,
    val themeId: String = ThemeKindOption.Dark.id,
    val adaptiveTheme: Boolean = false,
    val lyricsEnabled: Boolean = true,
    val karaokeLyrics: Boolean = true,
    val blurLyrics: Boolean = true,
    val scrollPlainLyrics: Boolean = true,
    val romanizedLyrics: Boolean = true,
    val romanizedFirst: Boolean = false,
    val romanizationScripts: Set<String> = DEFAULT_ROMANIZATION_SCRIPTS,
    val reduceAnimations: Boolean = false,
    val fullscreenLyricsScale: Float = 1.0f,
    val lyricsForLocalFiles: Boolean = true,
    val lyricsWordSyncedFirst: Boolean = true,
    val lyricsProviderOrder: List<String> = DEFAULT_LYRICS_PROVIDERS,
    val enabledLyricsProviders: Set<String> = DEFAULT_ENABLED_LYRICS_PROVIDERS,
    val includedFolders: Set<String> = emptySet(),
    val scrobbleProvidersDisabled: Set<String> = DEFAULT_SCROBBLE_PROVIDERS_DISABLED,
    val trackSort: String = "title_asc",
    val albumSort: String = "title_asc",
    val artistSort: String = "name_asc",
    val playlistSort: String = "name_asc",
    val remoteSort: String = "default",
)

internal object SonoraPrefs {
    fun load(context: Context): SonoraSettingsState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val provider = prefs.getString(KEY_MUSIC_PROVIDER, PROVIDER_OFFLINE)
            ?.takeIf { it.isNotBlank() }
            ?: PROVIDER_OFFLINE
        val language = prefs.getString(KEY_APP_LANGUAGE, AppLanguage.System.id)
            ?.takeIf { it.isNotBlank() }
            ?: AppLanguage.System.id
        val hasExistingPrefs = prefs.all.isNotEmpty()
        val onboardingCompleted = if (prefs.contains(KEY_ONBOARDING_COMPLETED)) {
            prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        } else {
            hasExistingPrefs
        }
        val schemaVersion = prefs.getInt(KEY_SETTINGS_SCHEMA_VERSION, 1)
        val upgradeV2 = schemaVersion < 2
        val upgradeV3 = schemaVersion < 3
        val upgradeV4 = schemaVersion < 4
        val ambientBackdrop = if (upgradeV2) true else prefs.getBoolean(KEY_AMBIENT_BACKDROP, true)
        val dynamicAccent = if (upgradeV2) true else prefs.getBoolean(KEY_DYNAMIC_ACCENT, true)
        val rawEnabledLyrics = prefs.getStringSet(KEY_ENABLED_LYRICS_PROVIDERS, null)
        val migratedEnabledLyrics = if (rawEnabledLyrics != null && (upgradeV3 || upgradeV4)) {
            val additions = buildSet {
                if (upgradeV3) add("Unison")
                if (upgradeV4) add("Genius")
            }
            normalizeEnabledProviders(rawEnabledLyrics + additions)
        } else {
            normalizeEnabledProviders(rawEnabledLyrics)
        }
        if (hasExistingPrefs && (upgradeV2 || upgradeV3 || upgradeV4)) {
            val editor = prefs.edit()
                .putInt(KEY_SETTINGS_SCHEMA_VERSION, CURRENT_SETTINGS_SCHEMA_VERSION)
                .putBoolean(KEY_AMBIENT_BACKDROP, ambientBackdrop)
                .putBoolean(KEY_DYNAMIC_ACCENT, dynamicAccent)
            if (rawEnabledLyrics != null && (upgradeV3 || upgradeV4)) {
                editor.putStringSet(KEY_ENABLED_LYRICS_PROVIDERS, migratedEnabledLyrics)
            }
            editor.apply()
        }
        return SonoraSettingsState(
            hideShortTracks = prefs.getBoolean(KEY_HIDE_SHORT, true),
            showTrackNumbers = prefs.getBoolean(KEY_TRACK_NUMBERS, true),
            compactTrackList = prefs.getBoolean(KEY_COMPACT_LIST, false),
            showListCovers = prefs.getBoolean(KEY_SHOW_LIST_COVERS, true),
            ambientBackdrop = ambientBackdrop,
            dynamicAccent = dynamicAccent,
            showTimeLeft = prefs.getBoolean(KEY_SHOW_TIME_LEFT, false),
            playerBarIsland = prefs.getBoolean(KEY_PLAYER_BAR_ISLAND, false),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false),
            pauseOnNoisy = prefs.getBoolean(KEY_PAUSE_ON_NOISY, true),
            gaplessPlayback = prefs.getBoolean(KEY_GAPLESS_PLAYBACK, true),
            musicProvider = MusicProviderOption.fromSlug(provider).slug,
            appLanguage = AppLanguage.fromId(language).id,
            onboardingCompleted = onboardingCompleted,
            autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
            updateChannel = if (prefs.getString(KEY_UPDATE_CHANNEL, UPDATE_CHANNEL_STABLE) == UPDATE_CHANNEL_NIGHTLY) UPDATE_CHANNEL_NIGHTLY else UPDATE_CHANNEL_STABLE,
            visualizerStyle = VisualizerStyleOption.fromId(prefs.getString(KEY_VISUALIZER_STYLE, VisualizerStyleOption.Wave.id)).id,
            visualizerScreens = prefs.getStringSet(KEY_VISUALIZER_SCREENS, null)?.toSet() ?: DEFAULT_VISUALIZER_SCREENS,
            normalizeLoudness = prefs.getBoolean(KEY_NORMALIZE_LOUDNESS, false),
            sponsorblock = prefs.getBoolean(KEY_SPONSORBLOCK, false),
            streamQuality = normalizeQualityId(prefs.getString(KEY_STREAM_QUALITY, "hi-res")),
            subsonicFormat = normalizeTranscodeFormat(prefs.getString(KEY_SUBSONIC_FORMAT, "")),
            subsonicBitrate = normalizeTranscodeBitrate(prefs.getInt(KEY_SUBSONIC_BITRATE, 0)),
            keepTracks = prefs.getBoolean(KEY_KEEP_TRACKS, true),
            cacheGb = prefs.getInt(KEY_CACHE_GB, 2).coerceIn(1, 64),
            offlineMode = prefs.getBoolean(KEY_OFFLINE_MODE, false),
            themeId = normalizeThemeId(prefs.getString(KEY_THEME_ID, ThemeKindOption.Dark.id)),
            adaptiveTheme = prefs.getBoolean(KEY_ADAPTIVE_THEME, false),
            lyricsEnabled = prefs.getBoolean(KEY_LYRICS_ENABLED, true),
            karaokeLyrics = prefs.getBoolean(KEY_KARAOKE_LYRICS, true),
            blurLyrics = prefs.getBoolean(KEY_BLUR_LYRICS, true),
            scrollPlainLyrics = prefs.getBoolean(KEY_SCROLL_PLAIN_LYRICS, true),
            romanizedLyrics = prefs.getBoolean(KEY_ROMANIZED_LYRICS, true),
            romanizedFirst = prefs.getBoolean(KEY_ROMANIZED_FIRST, false),
            romanizationScripts = normalizeRomanizationScripts(prefs.getStringSet(KEY_ROMANIZATION_SCRIPTS, null)),
            reduceAnimations = prefs.getBoolean(KEY_REDUCE_ANIMATIONS, false),
            fullscreenLyricsScale = normalizeLyricsScale(prefs.getFloat(KEY_FULLSCREEN_LYRICS_SCALE, 1.0f)),
            lyricsForLocalFiles = prefs.getBoolean(KEY_LYRICS_FOR_LOCAL_FILES, true),
            lyricsWordSyncedFirst = prefs.getBoolean(KEY_LYRICS_WORD_SYNCED_FIRST, true),
            lyricsProviderOrder = normalizeProviderOrder(prefs.getString(KEY_LYRICS_PROVIDER_ORDER, null)),
            enabledLyricsProviders = migratedEnabledLyrics,
            includedFolders = (prefs.getStringSet(KEY_INCLUDED_FOLDERS, null) ?: emptySet())
                .mapNotNull { LocalMusicScanner.normalizeFolderPath(it).takeIf(String::isNotEmpty) }
                .toSet(),
            scrobbleProvidersDisabled = prefs.getStringSet(KEY_SCROBBLE_PROVIDERS_DISABLED, null)?.toSet() ?: DEFAULT_SCROBBLE_PROVIDERS_DISABLED,
            trackSort = prefs.getString(KEY_TRACK_SORT, "title_asc") ?: "title_asc",
            albumSort = prefs.getString(KEY_ALBUM_SORT, "title_asc") ?: "title_asc",
            artistSort = prefs.getString(KEY_ARTIST_SORT, "name_asc") ?: "name_asc",
            playlistSort = prefs.getString(KEY_PLAYLIST_SORT, "name_asc") ?: "name_asc",
            remoteSort = prefs.getString(KEY_REMOTE_SORT, "default") ?: "default",
        )
    }

    fun save(context: Context, state: SonoraSettingsState) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SETTINGS_SCHEMA_VERSION, CURRENT_SETTINGS_SCHEMA_VERSION)
            .putBoolean(KEY_HIDE_SHORT, state.hideShortTracks)
            .putBoolean(KEY_TRACK_NUMBERS, state.showTrackNumbers)
            .putBoolean(KEY_COMPACT_LIST, state.compactTrackList)
            .putBoolean(KEY_SHOW_LIST_COVERS, state.showListCovers)
            .putBoolean(KEY_AMBIENT_BACKDROP, state.ambientBackdrop)
            .putBoolean(KEY_DYNAMIC_ACCENT, state.dynamicAccent)
            .putBoolean(KEY_SHOW_TIME_LEFT, state.showTimeLeft)
            .putBoolean(KEY_PLAYER_BAR_ISLAND, state.playerBarIsland)
            .putBoolean(KEY_KEEP_SCREEN_ON, state.keepScreenOn)
            .putBoolean(KEY_PAUSE_ON_NOISY, state.pauseOnNoisy)
            .putBoolean(KEY_GAPLESS_PLAYBACK, state.gaplessPlayback)
            .putString(KEY_MUSIC_PROVIDER, state.musicProvider)
            .putString(KEY_APP_LANGUAGE, state.appLanguage)
            .putBoolean(KEY_ONBOARDING_COMPLETED, state.onboardingCompleted)
            .putBoolean(KEY_AUTO_CHECK_UPDATES, state.autoCheckUpdates)
            .putString(KEY_UPDATE_CHANNEL, state.updateChannel)
            .putString(KEY_VISUALIZER_STYLE, state.visualizerStyle)
            .putStringSet(KEY_VISUALIZER_SCREENS, state.visualizerScreens)
            .putBoolean(KEY_NORMALIZE_LOUDNESS, state.normalizeLoudness)
            .putBoolean(KEY_SPONSORBLOCK, state.sponsorblock)
            .putString(KEY_STREAM_QUALITY, state.streamQuality)
            .putString(KEY_SUBSONIC_FORMAT, state.subsonicFormat)
            .putInt(KEY_SUBSONIC_BITRATE, state.subsonicBitrate)
            .putBoolean(KEY_KEEP_TRACKS, state.keepTracks)
            .putInt(KEY_CACHE_GB, state.cacheGb.coerceIn(1, 64))
            .putBoolean(KEY_OFFLINE_MODE, state.offlineMode)
            .putString(KEY_THEME_ID, normalizeThemeId(state.themeId))
            .putBoolean(KEY_ADAPTIVE_THEME, state.adaptiveTheme)
            .putBoolean(KEY_LYRICS_ENABLED, state.lyricsEnabled)
            .putBoolean(KEY_KARAOKE_LYRICS, state.karaokeLyrics)
            .putBoolean(KEY_BLUR_LYRICS, state.blurLyrics)
            .putBoolean(KEY_SCROLL_PLAIN_LYRICS, state.scrollPlainLyrics)
            .putBoolean(KEY_ROMANIZED_LYRICS, state.romanizedLyrics)
            .putBoolean(KEY_ROMANIZED_FIRST, state.romanizedFirst)
            .putStringSet(KEY_ROMANIZATION_SCRIPTS, normalizeRomanizationScripts(state.romanizationScripts))
            .putBoolean(KEY_REDUCE_ANIMATIONS, state.reduceAnimations)
            .putFloat(KEY_FULLSCREEN_LYRICS_SCALE, normalizeLyricsScale(state.fullscreenLyricsScale))
            .putBoolean(KEY_LYRICS_FOR_LOCAL_FILES, state.lyricsForLocalFiles)
            .putBoolean(KEY_LYRICS_WORD_SYNCED_FIRST, state.lyricsWordSyncedFirst)
            .putString(KEY_LYRICS_PROVIDER_ORDER, normalizeProviderOrder(state.lyricsProviderOrder).joinToString(","))
            .putStringSet(KEY_ENABLED_LYRICS_PROVIDERS, normalizeEnabledProviders(state.enabledLyricsProviders))
            .putStringSet(KEY_INCLUDED_FOLDERS, state.includedFolders)
            .putStringSet(KEY_SCROBBLE_PROVIDERS_DISABLED, state.scrobbleProvidersDisabled)
            .putString(KEY_TRACK_SORT, state.trackSort)
            .putString(KEY_ALBUM_SORT, state.albumSort)
            .putString(KEY_ARTIST_SORT, state.artistSort)
            .putString(KEY_PLAYLIST_SORT, state.playlistSort)
            .putString(KEY_REMOTE_SORT, state.remoteSort)
            .apply()
    }

    fun getDefaultLikePlaylist(context: Context, provider: String): Pair<String, String>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getString("$KEY_LIKE_DEST_ID_PREFIX$provider", null)?.takeIf { it.isNotBlank() }
            ?: return null
        val title = prefs.getString("$KEY_LIKE_DEST_TITLE_PREFIX$provider", null)?.takeIf { it.isNotBlank() }
            ?: id
        return id to title
    }

    fun setDefaultLikePlaylist(context: Context, provider: String, playlistId: String?, playlistTitle: String?) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (playlistId.isNullOrBlank()) {
            editor.remove("$KEY_LIKE_DEST_ID_PREFIX$provider")
            editor.remove("$KEY_LIKE_DEST_TITLE_PREFIX$provider")
        } else {
            editor.putString("$KEY_LIKE_DEST_ID_PREFIX$provider", playlistId)
            editor.putString("$KEY_LIKE_DEST_TITLE_PREFIX$provider", playlistTitle ?: playlistId)
        }
        editor.apply()
    }

    fun hasPromptedPermissions(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERMISSIONS_PROMPTED, false)

    fun markPermissionsPrompted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMISSIONS_PROMPTED, true)
            .apply()
    }

    fun isYoutubeGuestModalShown(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("youtube_guest_modal_shown", false)

    fun setYoutubeGuestModalShown(context: Context, shown: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("youtube_guest_modal_shown", shown)
            .apply()
    }
}

private enum class SettingsTabItem {
    General,
    Appearance,
    Lyrics,
    Playback,
    About,
}

private fun SettingsTabItem.title(strings: AppStrings): String = when (this) {
    SettingsTabItem.General -> strings.tabGeneral
    SettingsTabItem.Appearance -> strings.tabAppearance
    SettingsTabItem.Playback -> strings.tabPlayback
    SettingsTabItem.Lyrics -> strings.tabLyrics
    SettingsTabItem.About -> strings.tabAbout
}

@DrawableRes
private fun SettingsTabItem.iconRes(): Int = when (this) {
    SettingsTabItem.General -> R.drawable.ic_sonora_settings
    SettingsTabItem.Appearance -> R.drawable.ic_sonora_palette
    SettingsTabItem.Playback -> R.drawable.ic_sonora_play
    SettingsTabItem.Lyrics -> R.drawable.ic_sonora_lyrics
    SettingsTabItem.About -> R.drawable.ic_sonora_info
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(
    settings: SonoraSettingsState,
    onSettingsChange: (SonoraSettingsState) -> Unit,
    trackCount: Int,
    appVersion: String,
    updateStatus: AppUpdateStatus,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onRescanLibrary: () -> Unit,
    onBack: () -> Unit,
    providerSessions: Map<String, ProviderSessionSummary> = emptyMap(),
    onOpenServices: () -> Unit = {},
    eqEnabled: Boolean = false,
    onOpenEqualizer: () -> Unit = {},
    onClearCache: () -> Unit = {},
    onRemoveAllDownloads: () -> Unit = {},
    onOpenDownloadsManager: (() -> Unit)? = null,
    discoveredFolders: List<String> = emptyList(),
    onOpenRadio: () -> Unit = {},
    onOpenLogs: () -> Unit = {},
    openAboutInitially: Boolean = false,
    openAboutNonce: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataDir = remember(context) { context.filesDir.absolutePath }
    val strings = LocalAppStrings.current
    val eqStrings = remember(strings.localeTag) { eqStringsFor(strings.localeTag) }
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    val s3 = remember(strings.localeTag) { stage3StringsFor(strings.localeTag) }
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    var settingsQuery by remember { mutableStateOf("") }
    var showUpdateChannelPicker by remember { mutableStateOf(false) }
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val rel = uri?.let { LocalMusicScanner.treeUriToRelativePath(it) } ?: return@rememberLauncherForActivityResult
        onSettingsChange(settings.copy(includedFolders = settings.includedFolders + rel))
        onRescanLibrary()
    }
    val initialTabIndex = if (openAboutInitially) SettingsTabItem.About.ordinal else 0
    val pagerState = rememberPagerState(initialPage = initialTabIndex) { SettingsTabItem.entries.size }
    var pagerBeyondCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        delay(200L)
        pagerBeyondCount = 1
    }
    var selectedTabIndex by remember { mutableIntStateOf(initialTabIndex) }
    var handledAboutNonce by remember { mutableIntStateOf(openAboutNonce) }
    LaunchedEffect(openAboutNonce) {
        if (openAboutNonce != handledAboutNonce) {
            handledAboutNonce = openAboutNonce
            val target = SettingsTabItem.About.ordinal
            selectedTabIndex = target
            pagerState.scrollToPage(target)
        }
    }
    val pagerSync = rememberSmoothPagerTabSync(
        pagerState = pagerState,
        selectedIndex = selectedTabIndex,
        attached = true,
        onSettledIndex = { selectedTabIndex = it },
        adjacentAnimationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
    )
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tabRowHorizontalPaddingPx = remember(density) { with(density) { 14.dp.toPx() } }
    val tabScrollState = rememberScrollState()
    var tabViewportWidthPx by remember { mutableIntStateOf(0) }
    val tabBounds = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }

    LaunchedEffect(pagerState, tabScrollState, isRtl) {
        snapshotFlow {
            val pos = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (SettingsTabItem.entries.size - 1).toFloat())
            val maxScroll = tabScrollState.maxValue
            val viewport = tabViewportWidthPx
            if (viewport <= 0 || maxScroll <= 0) {
                null
            } else {
                val i0 = floor(pos).toInt()
                val i1 = ceil(pos).toInt()
                val b0 = tabBounds[i0]
                val b1 = tabBounds[i1]
                if (b0 != null && b1 != null) {
                    val c0 = b0.first + b0.second / 2f
                    val c1 = b1.first + b1.second / 2f
                    val center = c0 + (c1 - c0) * (pos - i0)
                    val target = if (isRtl) {
                        maxScroll + viewport / 2f - tabRowHorizontalPaddingPx - center
                    } else {
                        tabRowHorizontalPaddingPx + center - viewport / 2f
                    }
                    target.roundToInt().coerceIn(0, maxScroll) to pagerState.isScrollInProgress
                } else {
                    null
                }
            }
        }
            .distinctUntilChanged()
            .collectLatest { pair ->
                if (pair != null && !tabScrollState.isScrollInProgress) {
                    val (target, pagerScrolling) = pair
                    val delta = abs(tabScrollState.value - target)
                    if (pagerScrolling && delta < 240) {
                        tabScrollState.scrollTo(target)
                    } else if (!pagerScrolling && delta > 2) {
                        tabScrollState.animateScrollTo(
                            value = target,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }
    }

    var showVisualizerPicker by remember { mutableStateOf(false) }
    var showQualityPicker by remember { mutableStateOf(false) }
    var showFormatPicker by remember { mutableStateOf(false) }
    var showBitratePicker by remember { mutableStateOf(false) }
    var confirmRemoveDownloads by remember { mutableStateOf(false) }
    var variantPickerFamily by remember { mutableStateOf<BundledThemeFamily?>(null) }
    var showWritingSystemsPicker by remember { mutableStateOf(false) }
    var showLyricsSourcesDialog by remember { mutableStateOf(false) }
    var cacheUsedBytes by remember { mutableStateOf<Long?>(null) }
    var downloadsUsedBytes by remember { mutableStateOf<Long?>(null) }
    var usageRefreshNonce by remember { mutableIntStateOf(0) }
    val liveDownloadedEntries by OfflineDownloadsStore.entries.collectAsState()
    val liveActiveDownloads by OfflineDownloadsStore.activeDownloads.collectAsState()
    val liveCacheVersion by SonoraMediaCache.cacheVersion.collectAsState()

    LaunchedEffect(pagerState.settledPage, usageRefreshNonce, settings.keepTracks, settings.cacheGb, liveDownloadedEntries, liveCacheVersion) {
        if (pagerState.settledPage == SettingsTabItem.Playback.ordinal) {
            val (cBytes, dBytes) = withContext(Dispatchers.IO) {
                SonoraMediaCache.usedBytes(context, settings.cacheGb) to OfflineDownloadsStore.totalBytes(context)
            }
            cacheUsedBytes = cBytes
            downloadsUsedBytes = dBytes
        }
    }

    fun openUrl(url: String) = openWebUrl(context, url)

    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fallbackSheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
    var rootHeightPx by remember { mutableIntStateOf(0) }
    var searchBottomPx by remember { mutableIntStateOf(0) }
    val sheetMaxHeight = if (rootHeightPx > 0 && searchBottomPx > 0 && searchBottomPx < rootHeightPx) {
        (with(density) { (rootHeightPx - searchBottomPx).toDp() } - navBarInset - 8.dp).coerceAtLeast(320.dp)
    } else {
        fallbackSheetMaxHeight
    }

    BackHandler(onBack = onBack)

    CompositionLocalProvider(LocalSettingsSheetMaxHeight provides sheetMaxHeight) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootHeightPx = it.size.height }
            .background(SonoraBg)
            .clickable(enabled = false, onClick = {}),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_chevron_left),
                        contentDescription = strings.back,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = strings.settingsTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                    color = SonoraTextPrimary,
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { searchBottomPx = (it.positionInRoot().y + it.size.height).roundToInt() }
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_search),
                        contentDescription = null,
                        tint = SonoraTextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (settingsQuery.isEmpty()) {
                            Text(
                                text = s5.searchSettingsPlaceholder,
                                fontSize = 14.sp,
                                color = SonoraTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = settingsQuery,
                            onValueChange = { settingsQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                color = SonoraTextPrimary,
                            ),
                            cursorBrush = SolidColor(SonoraPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (settingsQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { settingsQuery = "" },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_close),
                                contentDescription = null,
                                tint = SonoraTextMuted,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            if (settingsQuery.isNotBlank()) {
                val q = settingsQuery.trim()
                val searchItems = remember(strings, s2, s3, s4, s5, eqStrings) {
                    listOf(
                        Triple(strings.languageGroup, strings.tabGeneral, SettingsTabItem.General to null as (() -> Unit)?),
                        Triple(s4.streamingServicesTitle, s4.servicesTitle, SettingsTabItem.General to onOpenServices),
                        Triple(s5.internetRadioTitle, s5.internetRadioSub, SettingsTabItem.General to onOpenRadio),
                        Triple(s5.logsTitle, s5.logsSub, SettingsTabItem.General to onOpenLogs),
                        Triple(strings.hideShortClips, strings.hideShortClipsSub, SettingsTabItem.General to null),
                        Triple(strings.rescanLibrary, strings.libraryGroup, SettingsTabItem.General to onRescanLibrary),
                        Triple(s4.musicFoldersTitle, strings.libraryGroup, SettingsTabItem.General to null),
                        Triple(s4.scrobblingGroup, "${s4.scrobbleLastfm} · ${s4.scrobbleListenbrainz}", SettingsTabItem.General to null),
                        Triple(s3.themeTitle, strings.tabAppearance, SettingsTabItem.Appearance to null),
                        Triple(strings.ambientBackdrop, strings.ambientBackdropSub, SettingsTabItem.Appearance to null),
                        Triple(strings.dynamicAccent, strings.dynamicAccentSub, SettingsTabItem.Appearance to null),
                        Triple(strings.compactTrackList, strings.compactTrackListSub, SettingsTabItem.Appearance to null),
                        Triple(s3.reduceAnimations, s3.reduceAnimationsDetail, SettingsTabItem.Appearance to null),
                        Triple(strings.pauseOnDisconnect, strings.pauseOnDisconnectSub, SettingsTabItem.Playback to null),
                        Triple(s5.gaplessPlayback, s5.gaplessPlaybackSub, SettingsTabItem.Playback to null),
                        Triple(s2.sponsorblock, s2.sponsorblockDetail, SettingsTabItem.Playback to null),
                        Triple(eqStrings.title, eqStrings.subtitle, SettingsTabItem.Playback to onOpenEqualizer),
                        Triple(eqStrings.normalisationTitle, eqStrings.normalisationDetail, SettingsTabItem.Playback to null),
                        Triple(s2.streamQuality, s2.streamQualityDetail, SettingsTabItem.Playback to { showQualityPicker = true }),
                        Triple(s2.groupCache, s2.keepTracksDetail, SettingsTabItem.Playback to null),
                        Triple(s2.groupDownloads, s2.offlineModeDetail, SettingsTabItem.Playback to onOpenDownloadsManager),
                        Triple(s3.lyricsShow, s3.lyricsShowDetail, SettingsTabItem.Lyrics to null),
                        Triple(s3.karaokeLyrics, s3.karaokeLyricsDetail, SettingsTabItem.Lyrics to null),
                        Triple(s3.romanizedLyrics, s3.romanizedLyricsDetail, SettingsTabItem.Lyrics to null),
                        Triple(s3.romanizedFirst, s3.romanizedFirstDetail, SettingsTabItem.Lyrics to null),
                        Triple(s3.lyricsSources, s3.lyricsProvidersDetail, SettingsTabItem.Lyrics to { showLyricsSourcesDialog = true }),
                        Triple(s5.updateChannelTitle, strings.updatesCoreGroup, SettingsTabItem.About to { showUpdateChannelPicker = true }),
                        Triple(strings.autoCheckUpdatesTitle, strings.updatesCoreGroup, SettingsTabItem.About to null),
                    )
                }
                val filtered = searchItems.filter { (title, sub, meta) ->
                    title.contains(q, ignoreCase = true) ||
                        sub.contains(q, ignoreCase = true) ||
                        meta.first.title(strings).contains(q, ignoreCase = true)
                }
                HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp, modifier = Modifier.padding(top = 6.dp))
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = s5.settingsNoMatches,
                            fontSize = 14.sp,
                            color = SonoraTextMuted,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.first + "_" + it.third.first.name }) { (title, sub, meta) ->
                            val (tab, directAction) = meta
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (directAction != null) {
                                            directAction()
                                        } else {
                                            selectedTabIndex = tab.ordinal
                                            settingsQuery = ""
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = SonoraTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = sub,
                                            fontSize = 12.sp,
                                            color = SonoraTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = tab.title(strings),
                                        fontSize = 11.sp,
                                        color = SonoraTextMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { tabViewportWidthPx = it.width }
                    .horizontalScroll(tabScrollState)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsTabItem.entries.forEachIndexed { index, tab ->
                    val selected = index == pagerState.currentPage
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) SonoraTableActive else SonoraPopover,
                        animationSpec = tween(durationMillis = 200),
                        label = "settings_tab_bg",
                    )
                    val pillBorder by animateColorAsState(
                        targetValue = if (selected) SonoraPrimary.copy(alpha = 0.55f) else SonoraBorder,
                        animationSpec = tween(durationMillis = 200),
                        label = "settings_tab_border",
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) SonoraPrimary else SonoraTextSecondary,
                        animationSpec = tween(durationMillis = 200),
                        label = "settings_tab_icon",
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                        animationSpec = tween(durationMillis = 200),
                        label = "settings_tab_text",
                    )
                    Row(
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                tabBounds[index] = coords.positionInParent().x.roundToInt() to coords.size.width
                            }
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(pillBg)
                            .border(
                                width = 1.dp,
                                color = pillBorder,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                selectedTabIndex = index
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes()),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = tab.title(strings),
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = pagerBeyondCount,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(pagerSync.contentModifier),
            ) { page ->
                val pageTab = SettingsTabItem.entries[page]
                when (pageTab) {
                    SettingsTabItem.General -> SettingsGeneralTabPage(
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        trackCount = trackCount,
                        dataDir = dataDir,
                        strings = strings,
                        s4 = s4,
                        s5 = s5,
                        providerSessions = providerSessions,
                        discoveredFolders = discoveredFolders,
                        onOpenServices = onOpenServices,
                        onRescanLibrary = onRescanLibrary,
                        onPickMusicFolder = { folderPickerLauncher.launch(null) },
                        onOpenRadio = onOpenRadio,
                        onOpenLogs = onOpenLogs,
                    )
                    SettingsTabItem.Appearance -> SettingsAppearanceTabPage(
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        strings = strings,
                        eqStrings = eqStrings,
                        s3 = s3,
                        onOpenVariantPicker = { variantPickerFamily = it },
                        onOpenVisualizerPicker = { showVisualizerPicker = true },
                    )
                    SettingsTabItem.Playback -> SettingsPlaybackTabPage(
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        strings = strings,
                        eqStrings = eqStrings,
                        s2 = s2,
                        s5 = s5,
                        eqEnabled = eqEnabled,
                        cacheUsedBytes = cacheUsedBytes,
                        downloadsUsedBytes = downloadsUsedBytes,
                        liveDownloadedCount = liveDownloadedEntries.size,
                        liveActiveDownloadsCount = liveActiveDownloads.size,
                        onOpenEqualizer = onOpenEqualizer,
                        onOpenQualityPicker = { showQualityPicker = true },
                        onOpenFormatPicker = { showFormatPicker = true },
                        onOpenBitratePicker = { showBitratePicker = true },
                        onBumpUsageRefresh = { usageRefreshNonce++ },
                        onClearCache = {
                            onClearCache()
                            cacheUsedBytes = 0L
                            usageRefreshNonce++
                        },
                        onOpenDownloadsManager = onOpenDownloadsManager,
                        onConfirmRemoveDownloads = { confirmRemoveDownloads = true },
                    )
                    SettingsTabItem.Lyrics -> SettingsLyricsTabPage(
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        strings = strings,
                        s3 = s3,
                        onOpenWritingSystems = { showWritingSystemsPicker = true },
                        onOpenLyricsSources = { showLyricsSourcesDialog = true },
                    )
                    SettingsTabItem.About -> SettingsAboutTabPage(
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        appVersion = appVersion,
                        updateStatus = updateStatus,
                        strings = strings,
                        s5 = s5,
                        onCheckUpdates = onCheckUpdates,
                        onInstallUpdate = onInstallUpdate,
                        onOpenUpdateChannelPicker = { showUpdateChannelPicker = true },
                        onOpenUrl = ::openUrl,
                    )
                }
            }
            }
        }

    }

    if (showVisualizerPicker) {
        val currentStyle = VisualizerStyleOption.fromId(settings.visualizerStyle)
        SettingsPickerSheet(
            title = eqStrings.visualizerTitle,
            onDismiss = { showVisualizerPicker = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VisualizerStyleOption.entries.forEach { option ->
                    val selected = option == currentStyle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) SonoraTableActive else SonoraSurface)
                            .border(
                                width = 1.dp,
                                color = if (selected) SonoraPrimary.copy(alpha = 0.55f) else SonoraBorder,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                showVisualizerPicker = false
                                onSettingsChange(settings.copy(visualizerStyle = option.id))
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = option.label(eqStrings),
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        SettingsRadioIndicator(selected = selected)
                    }
                }
            }
        }
    }

    if (showQualityPicker) {
        val activeProvider = MusicProviderOption.fromSlug(settings.musicProvider)
        val qualityOptions = qualityOptionsFor(activeProvider, s2)
        val effective = effectiveQualityId(settings.streamQuality, activeProvider)
        RadioOptionSheet(
            title = s2.streamQuality,
            options = qualityOptions.map { (id, label) -> Triple(id, label, null as String?) },
            selectedId = effective,
            onSelect = { id ->
                showQualityPicker = false
                onSettingsChange(settings.copy(streamQuality = id))
            },
            onDismiss = { showQualityPicker = false },
        )
    }

    if (showFormatPicker) {
        val formatOptions = listOf(
            Triple("", s2.formatOriginal, null as String?),
            Triple("mp3", s2.formatMp3, null),
            Triple("opus", s2.formatOpus, null),
            Triple("aac", s2.formatAac, null),
        )
        RadioOptionSheet(
            title = s2.streamFormat,
            options = formatOptions,
            selectedId = settings.subsonicFormat,
            onSelect = { id ->
                showFormatPicker = false
                onSettingsChange(settings.copy(subsonicFormat = id))
            },
            onDismiss = { showFormatPicker = false },
        )
    }

    if (showBitratePicker) {
        val bitrates = listOf(0, 320, 256, 192, 160, 128, 96, 64)
        val options = bitrates.map { rate ->
            val label = streamBitrateLabel(rate, s2)
            val detail = if (rate == 0) {
                s2.bitrateUnlimitedDetail
            } else {
                s2.formatHourlyMb((rate * 3600) / 8000)
            }
            Triple(rate.toString(), label, detail)
        }
        RadioOptionSheet(
            title = s2.streamBitrate,
            options = options,
            selectedId = settings.subsonicBitrate.toString(),
            onSelect = { id ->
                showBitratePicker = false
                onSettingsChange(settings.copy(subsonicBitrate = normalizeTranscodeBitrate(id.toIntOrNull() ?: 0)))
            },
            onDismiss = { showBitratePicker = false },
        )
    }

    val targetFamily = variantPickerFamily
    if (targetFamily != null) {
        val currentPalette = SonoraThemeState.palette
        SettingsPickerSheet(
            title = targetFamily.name,
            onDismiss = { variantPickerFamily = null },
        ) {
            val maxListHeight = (LocalSettingsSheetMaxHeight.current - SETTINGS_SHEET_CHROME_DP).coerceAtLeast(280.dp)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight)
                    .nestedScroll(rememberConsumeSheetScroll()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(targetFamily.variants, key = { it.id }) { variant ->
                    val selected = settings.themeId == variant.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) SonoraTableActive else SonoraSurface)
                            .border(
                                width = 1.dp,
                                color = if (selected) SonoraPrimary.copy(alpha = 0.55f) else SonoraBorder,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                variantPickerFamily = null
                                onSettingsChange(settings.copy(themeId = variant.id))
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(variant.palette.background)
                                .border(1.dp, currentPalette.border, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(variant.palette.primary),
                            )
                        }
                        Text(
                            text = variant.title,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        SettingsRadioIndicator(selected = selected)
                    }
                }
            }
        }
    }

    if (showWritingSystemsPicker) {
        WritingSystemsSheet(
            selectedScripts = settings.romanizationScripts,
            s3 = s3,
            onToggleScript = { scriptId ->
                val next = settings.romanizationScripts.toMutableSet()
                if (!next.add(scriptId)) {
                    next.remove(scriptId)
                }
                onSettingsChange(settings.copy(romanizationScripts = next))
            },
            onDismiss = { showWritingSystemsPicker = false },
        )
    }

    if (showLyricsSourcesDialog) {
        LyricsSourcesSheet(
            providerOrder = settings.lyricsProviderOrder,
            enabledProviders = settings.enabledLyricsProviders,
            wordSyncedFirst = settings.lyricsWordSyncedFirst,
            s3 = s3,
            onWordSyncedFirstChange = { on ->
                onSettingsChange(settings.copy(lyricsWordSyncedFirst = on))
            },
            onToggleProvider = { provider, enabled ->
                val nextEnabled = settings.enabledLyricsProviders.toMutableSet()
                if (enabled) nextEnabled.add(provider) else nextEnabled.remove(provider)
                val baseOrder = normalizeProviderOrder(settings.lyricsProviderOrder).toMutableList()
                if (enabled && provider !in baseOrder) {
                    baseOrder.add(provider)
                }
                onSettingsChange(
                    settings.copy(
                        enabledLyricsProviders = nextEnabled,
                        lyricsProviderOrder = baseOrder,
                    ),
                )
            },
            onMoveEnabledProvider = { provider, delta ->
                val ordered = normalizeProviderOrder(settings.lyricsProviderOrder)
                val enabledList = ordered.filter { it in settings.enabledLyricsProviders }.toMutableList()
                val disabledList = ordered.filter { it !in settings.enabledLyricsProviders }
                val idx = enabledList.indexOf(provider)
                val target = idx + delta
                if (idx >= 0 && target in enabledList.indices) {
                    val moved = enabledList.removeAt(idx)
                    enabledList.add(target, moved)
                    onSettingsChange(settings.copy(lyricsProviderOrder = enabledList + disabledList))
                }
            },
            onDismiss = { showLyricsSourcesDialog = false },
        )
    }

    if (showUpdateChannelPicker) {
        RadioOptionSheet(
            title = s5.updateChannelTitle,
            options = listOf(
                Triple(UPDATE_CHANNEL_STABLE, s5.updateChannelStable, null as String?),
                Triple(UPDATE_CHANNEL_NIGHTLY, s5.updateChannelNightly, null),
            ),
            selectedId = settings.updateChannel,
            onSelect = { ch ->
                showUpdateChannelPicker = false
                if (ch != settings.updateChannel) {
                    onSettingsChange(settings.copy(updateChannel = ch))
                }
            },
            onDismiss = { showUpdateChannelPicker = false },
        )
    }

    if (confirmRemoveDownloads) {
        SonoraModalDialog(
            onDismissRequest = { confirmRemoveDownloads = false },
            containerColor = SonoraPopover,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
            title = {
                Text(
                    text = s2.confirmRemoveDownloadsTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                )
            },
            text = {
                Text(
                    text = s2.confirmRemoveDownloadsDetail,
                    fontSize = 13.sp,
                    color = SonoraTextSecondary,
                )
            },
            confirmButton = {
                SonoraDialogButtonRow(
                    dismissLabel = strings.cancelAction,
                    onDismiss = { confirmRemoveDownloads = false },
                    confirmLabel = s2.confirmContinue,
                    confirmColor = SonoraDanger,
                    onConfirm = {
                        confirmRemoveDownloads = false
                        onRemoveAllDownloads()
                        downloadsUsedBytes = 0L
                        usageRefreshNonce++
                    },
                )
            },
        )
    }
    }
}

