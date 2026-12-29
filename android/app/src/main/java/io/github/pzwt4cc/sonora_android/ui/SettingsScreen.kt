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
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.AlertDialog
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
private const val KEY_ROMANIZATION_SCRIPTS = "romanization_scripts"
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
    "YouTube Music",
    "Apple Music",
    "Unison",
    "LrcLib",
    "Kugou",
    "NetEase",
    "Genius",
)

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

private const val SOURCE_URL = "https://github.com/sonorahq/sonora"
private const val FORK_URL = "https://github.com/pzwt4cc/sonora-android"
private const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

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
            entries.firstOrNull { it.id == id } ?: None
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
    val hideShortTracks: Boolean = false,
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
    val visualizerStyle: String = VisualizerStyleOption.None.id,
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
    val romanizedLyrics: Boolean = false,
    val romanizationScripts: Set<String> = DEFAULT_ROMANIZATION_SCRIPTS,
    val fullscreenLyricsScale: Float = 1.0f,
    val lyricsForLocalFiles: Boolean = true,
    val lyricsWordSyncedFirst: Boolean = false,
    val lyricsProviderOrder: List<String> = DEFAULT_LYRICS_PROVIDERS,
    val enabledLyricsProviders: Set<String> = DEFAULT_LYRICS_PROVIDERS.toSet(),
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
            hideShortTracks = prefs.getBoolean(KEY_HIDE_SHORT, false),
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
            visualizerStyle = VisualizerStyleOption.fromId(prefs.getString(KEY_VISUALIZER_STYLE, VisualizerStyleOption.None.id)).id,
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
            romanizedLyrics = prefs.getBoolean(KEY_ROMANIZED_LYRICS, false),
            romanizationScripts = normalizeRomanizationScripts(prefs.getStringSet(KEY_ROMANIZATION_SCRIPTS, null)),
            fullscreenLyricsScale = normalizeLyricsScale(prefs.getFloat(KEY_FULLSCREEN_LYRICS_SCALE, 1.0f)),
            lyricsForLocalFiles = prefs.getBoolean(KEY_LYRICS_FOR_LOCAL_FILES, true),
            lyricsWordSyncedFirst = prefs.getBoolean(KEY_LYRICS_WORD_SYNCED_FIRST, false),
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
            .putStringSet(KEY_ROMANIZATION_SCRIPTS, normalizeRomanizationScripts(state.romanizationScripts))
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
    Playback,
    Lyrics,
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
    val pagerState = rememberPagerState(initialPage = 0) { SettingsTabItem.entries.size }
    var pagerBeyondCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        delay(200L)
        pagerBeyondCount = 1
    }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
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

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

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
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (pageTab) {
                    SettingsTabItem.General -> {
                        item(key = "lang") {
                        SettingsGroup(title = strings.languageGroup) {
                            LanguageSelectorSection(
                                selectedLanguage = AppLanguage.fromId(settings.appLanguage),
                                strings = strings,
                                onSelectLanguage = { lang ->
                                    onSettingsChange(settings.copy(appLanguage = lang.id))
                                },
                            )
                        }

                        }
                        item(key = "services") {
                        val activeProvider = MusicProviderOption.fromSlug(settings.musicProvider)
                        val activeSession = providerSessions[activeProvider.slug]
                        val effectiveProvider = if (activeProvider != MusicProviderOption.Offline && activeSession == null) {
                            MusicProviderOption.Offline
                        } else {
                            activeProvider
                        }
                        val serviceSubtitle = if (effectiveProvider == MusicProviderOption.Offline) {
                            strings.providerOfflineLabel
                        } else {
                            listOfNotNull(
                                effectiveProvider.label(strings),
                                activeSession?.accountDetail?.takeIf { it.isNotBlank() }
                                    ?: activeSession?.accountLabel?.takeIf { it.isNotBlank() && it != effectiveProvider.displayName },
                            ).joinToString(" · ")
                        }
                        SettingsGroup(title = s4.servicesTitle) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 58.dp)
                                    .clickable(onClick = onOpenServices)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(effectiveProvider.iconRes()),
                                    contentDescription = null,
                                    tint = if (effectiveProvider == MusicProviderOption.Offline) {
                                        SonoraTextSecondary
                                    } else {
                                        effectiveProvider.brandColor()
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = s4.streamingServicesTitle,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SonoraTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = serviceSubtitle,
                                        fontSize = 13.sp,
                                        color = SonoraTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_chevron_right),
                                    contentDescription = null,
                                    tint = SonoraTextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        }
                        item(key = "library") {
                        SettingsGroup(title = strings.libraryGroup) {
                            SettingsSwitchRow(
                                title = strings.hideShortClips,
                                subtitle = strings.hideShortClipsSub,
                                checked = settings.hideShortTracks,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(hideShortTracks = it))
                                },
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = strings.rescanLibrary,
                                subtitle = strings.tracksIndexedSub(trackCount),
                                actionLabel = strings.rescanAction,
                                onClick = onRescanLibrary,
                            )
                            SettingsDivider()
                            MusicFoldersRow(
                                includedFolders = settings.includedFolders,
                                discoveredFolders = discoveredFolders,
                                s4 = s4,
                                onAddFolder = { folderPickerLauncher.launch(null) },
                                onToggleFolder = { folder ->
                                    val norm = LocalMusicScanner.normalizeFolderPath(folder)
                                    val next = if (norm in settings.includedFolders) {
                                        settings.includedFolders - norm
                                    } else {
                                        settings.includedFolders + norm
                                    }
                                    onSettingsChange(settings.copy(includedFolders = next))
                                    onRescanLibrary()
                                },
                                onClearFolders = {
                                    onSettingsChange(settings.copy(includedFolders = emptySet()))
                                    onRescanLibrary()
                                },
                            )
                        }

                        }
                        item(key = "scrobbling") {
                        ScrobblingSection(
                            dataDir = dataDir,
                            strings = strings,
                            s4 = s4,
                            scrobbleProvidersDisabled = settings.scrobbleProvidersDisabled,
                            onToggleProviderDisabled = { slug, disabled ->
                                val next = if (disabled) {
                                    settings.scrobbleProvidersDisabled + slug
                                } else {
                                    settings.scrobbleProvidersDisabled - slug
                                }
                                onSettingsChange(settings.copy(scrobbleProvidersDisabled = next))
                            },
                        )
                    }
                        item(key = "extras") {
                        SettingsGroup(title = s5.internetRadioTitle) {
                            SettingsActionRow(
                                title = s5.internetRadioTitle,
                                subtitle = s5.internetRadioSub,
                                actionLabel = s5.manageRadioAction,
                                onClick = onOpenRadio,
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = s5.logsTitle,
                                subtitle = s5.logsSub,
                                actionLabel = s5.exportLogsAction,
                                onClick = onOpenLogs,
                            )
                        }
                    }

                    }

                    SettingsTabItem.Appearance -> {
                        item(key = "theme") {
                        SettingsGroup(title = s3.themeTitle) {
                            ThemeSelectorRow(
                                selectedThemeId = settings.themeId,
                                adaptiveTheme = settings.adaptiveTheme,
                                s3 = s3,
                                onSelectThemeId = { newThemeId ->
                                    onSettingsChange(settings.copy(themeId = newThemeId))
                                },
                                onPickFamily = { family ->
                                    if (family.variants.size == 1) {
                                        onSettingsChange(settings.copy(themeId = family.variants.first().id))
                                    } else {
                                        variantPickerFamily = family
                                    }
                                },
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = s3.adaptiveTheme,
                                subtitle = s3.adaptiveThemeDetail,
                                checked = settings.adaptiveTheme,
                                onCheckedChange = { adaptive ->
                                    val updatedTheme = if (adaptive && !isNeutralThemeId(settings.themeId)) {
                                        ThemeKindOption.Dark.id
                                    } else {
                                        settings.themeId
                                    }
                                    onSettingsChange(
                                        settings.copy(
                                            adaptiveTheme = adaptive,
                                            themeId = updatedTheme,
                                        ),
                                    )
                                },
                            )
                        }

                        }
                        item(key = "interface") {
                        SettingsGroup(title = strings.interfaceGroup) {
                            SettingsSwitchRow(
                                title = strings.compactTrackList,
                                subtitle = strings.compactTrackListSub,
                                checked = settings.compactTrackList,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(compactTrackList = it))
                                },
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = strings.showListCovers,
                                subtitle = strings.showListCoversSub,
                                checked = settings.showListCovers,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(showListCovers = it))
                                },
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = strings.showTrackNumbers,
                                subtitle = strings.showTrackNumbersSub,
                                checked = settings.showTrackNumbers,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(showTrackNumbers = it))
                                },
                            )
                        }

                        }
                        item(key = "now_playing") {
                        SettingsGroup(title = strings.nowPlayingGroup) {
                            SettingsSwitchRow(
                                title = strings.ambientBackdrop,
                                subtitle = strings.ambientBackdropSub,
                                checked = settings.ambientBackdrop,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(ambientBackdrop = it))
                                },
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = strings.dynamicAccent,
                                subtitle = strings.dynamicAccentSub,
                                checked = settings.dynamicAccent,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(dynamicAccent = it))
                                },
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = eqStrings.visualizerTitle,
                                subtitle = eqStrings.visualizerDetail,
                                actionLabel = VisualizerStyleOption.fromId(settings.visualizerStyle).label(eqStrings),
                                onClick = { showVisualizerPicker = true },
                            )
                        }

                        }
                        item(key = "player_bar") {
                        SettingsGroup(title = strings.playerBarGroup) {
                            SettingsSwitchRow(
                                title = strings.playerBarIsland,
                                subtitle = strings.playerBarIslandSub,
                                checked = settings.playerBarIsland,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(playerBarIsland = it))
                                },
                            )
                            SettingsSwitchRow(
                                title = strings.showRemainingTime,
                                subtitle = strings.showRemainingTimeSub,
                                checked = settings.showTimeLeft,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(showTimeLeft = it))
                                },
                            )
                        }
                    }

                    }

                    SettingsTabItem.Playback -> {
                        val activeProvider = MusicProviderOption.fromSlug(settings.musicProvider)
                        item(key = "playing") {
                        SettingsGroup(title = strings.playingGroup) {
                            SettingsSwitchRow(
                                title = strings.pauseOnDisconnect,
                                subtitle = strings.pauseOnDisconnectSub,
                                checked = settings.pauseOnNoisy,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(pauseOnNoisy = it))
                                },
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = s5.gaplessPlayback,
                                subtitle = s5.gaplessPlaybackSub,
                                checked = settings.gaplessPlayback,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(gaplessPlayback = it))
                                },
                            )
                            if (activeProvider == MusicProviderOption.YouTubeMusic) {
                                SettingsDivider()
                                SettingsSwitchRow(
                                    title = s2.sponsorblock,
                                    subtitle = s2.sponsorblockDetail,
                                    checked = settings.sponsorblock,
                                    onCheckedChange = {
                                        onSettingsChange(settings.copy(sponsorblock = it))
                                    },
                                )
                            }
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = strings.keepScreenAwake,
                                subtitle = strings.keepScreenAwakeSub,
                                checked = settings.keepScreenOn,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(keepScreenOn = it))
                                },
                            )
                        }

                        }
                        item(key = "sound") {
                        SettingsGroup(title = eqStrings.sound) {
                            SettingsEqualizerRow(
                                title = eqStrings.title,
                                subtitle = eqStrings.subtitle,
                                enabled = eqEnabled,
                                onClick = onOpenEqualizer,
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = eqStrings.normalisationTitle,
                                subtitle = eqStrings.normalisationDetail,
                                checked = settings.normalizeLoudness,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(normalizeLoudness = it))
                                },
                            )
                        }

                        }
                        if (activeProvider == MusicProviderOption.YouTubeMusic || activeProvider == MusicProviderOption.Spotify || activeProvider == MusicProviderOption.Tidal || activeProvider == MusicProviderOption.Deezer || activeProvider == MusicProviderOption.SoundCloud) {
                        item(key = "quality") {
                            SettingsGroup(title = s2.streamQuality) {
                                SettingsActionRow(
                                    title = s2.streamQuality,
                                    subtitle = s2.streamQualityDetail,
                                    actionLabel = streamQualityLabel(settings.streamQuality, activeProvider, s2),
                                    onClick = { showQualityPicker = true },
                                )
                            }
                        }

                        }
                        if (activeProvider == MusicProviderOption.Subsonic || activeProvider == MusicProviderOption.Jellyfin) {
                        item(key = "subsonic_stream") {
                            SettingsGroup(title = s2.groupStreaming) {
                                SettingsActionRow(
                                    title = s2.streamFormat,
                                    subtitle = s2.streamFormatDetail,
                                    actionLabel = streamFormatLabel(settings.subsonicFormat, s2),
                                    onClick = { showFormatPicker = true },
                                )
                                SettingsDivider()
                                SettingsActionRow(
                                    title = s2.streamBitrate,
                                    subtitle = s2.streamBitrateDetail,
                                    actionLabel = streamBitrateLabel(settings.subsonicBitrate, s2),
                                    onClick = { showBitratePicker = true },
                                )
                            }
                        }

                        }
                        item(key = "cache") {
                        SettingsGroup(title = s2.groupCache) {
                            SettingsSwitchRow(
                                title = s2.keepTracks,
                                subtitle = s2.keepTracksDetail,
                                checked = settings.keepTracks,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(keepTracks = it))
                                    usageRefreshNonce++
                                },
                            )
                            if (settings.keepTracks) {
                                SettingsDivider()
                                CacheSizeSliderRow(
                                    title = s2.cacheSize,
                                    subtitle = s2.cacheSizeDetail,
                                    valueGb = settings.cacheGb,
                                    valueLabel = s2.formatGb(settings.cacheGb.toString()),
                                    onValueChange = { gb ->
                                        onSettingsChange(settings.copy(cacheGb = gb))
                                    },
                                )
                            }
                            SettingsDivider()
                            val cacheUsedLabel = cacheUsedBytes?.let(s2::formatSizeBytes) ?: s2.sizeMeasuring
                            SettingsActionRow(
                                title = s2.spaceUsed,
                                subtitle = "$cacheUsedLabel · ${s2.cacheUsedDetail}",
                                actionLabel = s2.cacheClear,
                                enabled = (cacheUsedBytes ?: 0L) > 0L,
                                onClick = {
                                    onClearCache()
                                    cacheUsedBytes = 0L
                                    usageRefreshNonce++
                                },
                            )
                        }

                        }
                        item(key = "downloads") {
                        SettingsGroup(title = s2.groupDownloads) {
                            SettingsSwitchRow(
                                title = s2.offlineMode,
                                subtitle = s2.offlineModeDetail,
                                checked = settings.offlineMode,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(offlineMode = it))
                                },
                            )
                            SettingsDivider()
                            val downloadsUsedLabel = downloadsUsedBytes?.let(s2::formatSizeBytes) ?: s2.sizeMeasuring
                            SettingsActionRow(
                                title = s2.spaceUsed,
                                subtitle = "$downloadsUsedLabel · ${s2.downloadsUsedDetail}",
                                actionLabel = s2.downloadsRemove,
                                enabled = (downloadsUsedBytes ?: 0L) > 0L,
                                onClick = { confirmRemoveDownloads = true },
                            )
                            if (onOpenDownloadsManager != null) {
                                SettingsDivider()
                                SettingsActionRow(
                                    title = s2.groupDownloads,
                                    subtitle = if (liveActiveDownloads.isNotEmpty()) {
                                        "${s2.activeDownloadsTitle}: ${liveActiveDownloads.size}"
                                    } else {
                                        "${liveDownloadedEntries.size} · $downloadsUsedLabel"
                                    },
                                    actionLabel = s2.downloadsManageAction,
                                    onClick = onOpenDownloadsManager,
                                )
                            }
                        }
                    }

                    }

                    SettingsTabItem.Lyrics -> {
                        item(key = "lyrics_toggle") {
                        SettingsGroup(title = strings.lyricsTitle) {
                            SettingsSwitchRow(
                                title = s3.lyricsShow,
                                subtitle = s3.lyricsShowDetail,
                                checked = settings.lyricsEnabled,
                                onCheckedChange = { enabled ->
                                    onSettingsChange(settings.copy(lyricsEnabled = enabled))
                                },
                            )
                        }

                        }
                        if (settings.lyricsEnabled) {
                            item(key = "lyrics_display") {
                            SettingsGroup(title = s3.groupDisplay) {
                                SettingsSwitchRow(
                                    title = s3.karaokeLyrics,
                                    subtitle = s3.karaokeLyricsDetail,
                                    checked = settings.karaokeLyrics,
                                    onCheckedChange = { on ->
                                        onSettingsChange(settings.copy(karaokeLyrics = on))
                                    },
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    title = s3.blurLyrics,
                                    subtitle = s3.blurLyricsDetail,
                                    checked = settings.blurLyrics,
                                    onCheckedChange = { on ->
                                        onSettingsChange(settings.copy(blurLyrics = on))
                                    },
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    title = s3.scrollPlainLyrics,
                                    subtitle = s3.scrollPlainLyricsDetail,
                                    checked = settings.scrollPlainLyrics,
                                    onCheckedChange = { on ->
                                        onSettingsChange(settings.copy(scrollPlainLyrics = on))
                                    },
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    title = s3.romanizedLyrics,
                                    subtitle = s3.romanizedLyricsDetail,
                                    checked = settings.romanizedLyrics,
                                    onCheckedChange = { on ->
                                        onSettingsChange(settings.copy(romanizedLyrics = on))
                                    },
                                )
                                if (settings.romanizedLyrics) {
                                    SettingsDivider()
                                    val selectedScriptsSummary = RomanizationScriptOption.entries
                                        .filter { it.id in settings.romanizationScripts }
                                        .joinToString(", ") { it.label(s3) }
                                        .ifEmpty { "—" }
                                    SettingsActionRow(
                                        title = s3.romanizationWritingSystems,
                                        subtitle = selectedScriptsSummary,
                                        actionLabel = s3.formatProvidersSelected(settings.romanizationScripts.size),
                                        onClick = { showWritingSystemsPicker = true },
                                    )
                                }
                                SettingsDivider()
                                LyricsScaleStepperRow(
                                    title = s3.fullscreenLyricsSize,
                                    subtitle = s3.fullscreenLyricsSizeDetail,
                                    scale = settings.fullscreenLyricsScale,
                                    smallerDesc = s3.fontSmaller,
                                    largerDesc = s3.fontLarger,
                                    valueLabel = s3.formatPercent((settings.fullscreenLyricsScale * 100f).roundToInt()),
                                    onScaleChange = { newScale ->
                                        onSettingsChange(settings.copy(fullscreenLyricsScale = newScale))
                                    },
                                )
                            }

                            }
                            item(key = "lyrics_sources") {
                            SettingsGroup(title = s3.groupSources) {
                                val enabledCount = DEFAULT_LYRICS_PROVIDERS.count { it in settings.enabledLyricsProviders }
                                SettingsActionRow(
                                    title = s3.lyricsSources,
                                    subtitle = s3.lyricsProvidersDetail,
                                    actionLabel = s3.formatProvidersSelected(enabledCount),
                                    onClick = { showLyricsSourcesDialog = true },
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    title = s3.lyricsForLocalFiles,
                                    subtitle = s3.lyricsForLocalFilesDetail,
                                    checked = settings.lyricsForLocalFiles,
                                    onCheckedChange = { on ->
                                        onSettingsChange(settings.copy(lyricsForLocalFiles = on))
                                    },
                                )
                            }
                            }
                        }
                    }

                    SettingsTabItem.About -> {
                        item(key = "about_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFAFAFA)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = "Sonora",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(scaleX = 1.5f, scaleY = 1.5f),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Sonora",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary,
                                )
                                Text(
                                    text = strings.unofficialPort,
                                    fontSize = 13.sp,
                                    color = SonoraTextSecondary,
                                )
                            }
                        }

                        }
                        item(key = "updates") {
                        SettingsGroup(title = strings.updatesCoreGroup) {
                            UpdateVersionRow(
                                appVersion = appVersion,
                                status = updateStatus,
                                strings = strings,
                                onCheckUpdates = onCheckUpdates,
                                onInstallUpdate = onInstallUpdate,
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = strings.autoCheckUpdatesTitle,
                                subtitle = null,
                                checked = settings.autoCheckUpdates,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(autoCheckUpdates = it))
                                },
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = s5.updateChannelTitle,
                                subtitle = if (settings.updateChannel == UPDATE_CHANNEL_NIGHTLY) s5.updateChannelNightly else s5.updateChannelStable,
                                actionLabel = if (settings.updateChannel == UPDATE_CHANNEL_NIGHTLY) s5.updateChannelNightly else s5.updateChannelStable,
                                onClick = { showUpdateChannelPicker = true },
                            )
                        }

                        }
                        item(key = "project") {
                        SettingsGroup(title = strings.projectGroup) {
                            SettingsLinkRow(
                                title = strings.sourceCodeTitle,
                                subtitle = "github.com/sonorahq/sonora",
                                onClick = { openUrl(SOURCE_URL) },
                            )
                            SettingsDivider()
                            SettingsLinkRow(
                                title = strings.androidForkTitle,
                                subtitle = "github.com/pzwt4cc/sonora-android",
                                onClick = { openUrl(FORK_URL) },
                            )
                            SettingsDivider()
                            SettingsLinkRow(
                                title = strings.licenseTitle,
                                subtitle = "GNU General Public License v3.0 or later (GPL-3.0-or-later)",
                                onClick = { openUrl(LICENSE_URL) },
                            )
                        }

                        }
                        item(key = "copyright") {
                        Text(
                            text = strings.copyrightNotice,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = SonoraTextMuted,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                        }
                    }
                }
                item(key = "nav_pad") {
                    Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
                }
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
        AlertDialog(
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

@Composable
private fun LanguageSelectorSection(
    selectedLanguage: AppLanguage,
    strings: AppStrings,
    onSelectLanguage: (AppLanguage) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    val resolvedSystem = remember(selectedLanguage) {
        AppLanguage.resolveEffective(AppLanguage.System.id)
    }
    val currentTitle = if (selectedLanguage == AppLanguage.System) {
        strings.languageSystem
    } else {
        selectedLanguage.nativeLabel
    }
    val currentSubtitle = if (selectedLanguage == AppLanguage.System) {
        resolvedSystem.nativeLabel
    } else {
        null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable { showPicker = true }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = currentTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (currentSubtitle != null) {
                Text(
                    text = currentSubtitle,
                    fontSize = 13.sp,
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_sonora_chevron_right),
            contentDescription = null,
            tint = SonoraTextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }

    if (showPicker) {
        LanguagePickerSheet(
            selectedLanguage = selectedLanguage,
            resolvedSystem = resolvedSystem,
            strings = strings,
            onSelectLanguage = { lang ->
                showPicker = false
                onSelectLanguage(lang)
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun LanguagePickerSheet(
    selectedLanguage: AppLanguage,
    resolvedSystem: AppLanguage,
    strings: AppStrings,
    onSelectLanguage: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val allEntries = remember(strings.languageSystem, resolvedSystem) {
        listOf(AppLanguage.System) + AppLanguage.SHIPPED
    }
    val filteredEntries = remember(query, allEntries, strings.languageSystem, resolvedSystem) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            allEntries
        } else {
            allEntries.filter { lang ->
                val label = if (lang == AppLanguage.System) strings.languageSystem else lang.nativeLabel
                label.contains(trimmed, ignoreCase = true) ||
                    lang.id.contains(trimmed, ignoreCase = true) ||
                    (lang == AppLanguage.System && resolvedSystem.nativeLabel.contains(trimmed, ignoreCase = true))
            }
        }
    }

    SettingsPickerSheet(
        title = strings.languageGroup,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_search),
                        contentDescription = null,
                        tint = SonoraTextMuted,
                        modifier = Modifier.size(17.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = strings.languageSearchHint,
                                fontSize = 14.sp,
                                color = SonoraTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = SonoraTextPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(SonoraPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_close),
                                contentDescription = strings.clearSearch,
                                tint = SonoraTextSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            val listHeight = (LocalSettingsSheetMaxHeight.current - SETTINGS_SHEET_CHROME_DP - 60.dp)
                .coerceAtLeast(240.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .height(listHeight)
                    .nestedScroll(rememberConsumeSheetScroll()),
            ) {
                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 24.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Text(
                            text = strings.languageNoneFound,
                            fontSize = 14.sp,
                            color = SonoraTextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                    items(filteredEntries, key = { it.id }) { lang ->
                        val isSelected = lang == selectedLanguage
                        val label = if (lang == AppLanguage.System) {
                            "${strings.languageSystem} (${resolvedSystem.nativeLabel})"
                        } else {
                            lang.nativeLabel
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) SonoraTableActive else SonoraSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) SonoraPrimary.copy(alpha = 0.55f) else SonoraBorder,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { onSelectLanguage(lang) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) SonoraTextPrimary else SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            SettingsRadioIndicator(selected = isSelected)
                        }
                    }
                }
                }
            }
        }
    }
}

private val SETTINGS_SHEET_CHROME_DP = 92.dp
private val LocalSettingsSheetMaxHeight = compositionLocalOf<Dp> { 560.dp }

@Composable
private fun rememberConsumeSheetScroll(): NestedScrollConnection = remember {
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset = Offset(0f, available.y)

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity,
        ): Velocity = Velocity(0f, available.y)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPickerSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SonoraPopover,
        contentColor = SonoraTextPrimary,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(SonoraTextMuted.copy(alpha = 0.45f)),
                )
            }
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            content()
        }
    }
}

@Composable
private fun SettingsRadioIndicator(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(
                width = 1.8.dp,
                color = if (selected) SonoraPrimary else SonoraTextMuted.copy(alpha = 0.5f),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(SonoraPrimary),
            )
        }
    }
}

@Composable
internal fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = SonoraTextMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = SonoraPopover,
            border = BorderStroke(1.dp, SonoraBorder),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
        }
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        color = SonoraRowDivider,
        thickness = 0.5.dp,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .then(
                if (enabled) {
                    Modifier.clickable { onCheckedChange(!checked) }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) SonoraTextPrimary else SonoraTextSecondary,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = if (enabled) SonoraTextSecondary else SonoraTextMuted,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SonoraOnPrimary,
                checkedTrackColor = SonoraPrimary,
                checkedBorderColor = SonoraPrimary,
                uncheckedThumbColor = SonoraTextSecondary,
                uncheckedTrackColor = SonoraMuted,
                uncheckedBorderColor = SonoraBorder,
                disabledCheckedThumbColor = SonoraTextMuted,
                disabledCheckedTrackColor = SonoraMuted,
                disabledUncheckedThumbColor = SonoraTextMuted,
                disabledUncheckedTrackColor = SonoraSurface,
                disabledUncheckedBorderColor = SonoraBorder,
            ),
        )
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = SonoraTextSecondary,
            )
        }
        Box(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SonoraSurface)
                .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) SonoraTextPrimary else SonoraTextMuted,
            )
        }
    }
}

@Composable
private fun CacheSizeSliderRow(
    title: String,
    subtitle: String,
    valueGb: Int,
    valueLabel: String,
    onValueChange: (Int) -> Unit,
) {
    var sliderValue by remember(valueGb) { mutableFloatStateOf(valueGb.toFloat()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = SonoraTextSecondary,
                )
            }
            Text(
                text = valueLabel,
                style = TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = SonoraTextPrimary,
            )
        }
        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = {
                onValueChange(sliderValue.toInt().coerceIn(1, 64))
            },
            valueRange = 1f..64f,
            colors = SliderDefaults.colors(
                thumbColor = SonoraPrimary,
                activeTrackColor = SonoraProgressBar,
                inactiveTrackColor = SonoraMuted,
            ),
        )
    }
}

@Composable
private fun RadioOptionSheet(
    title: String,
    options: List<Triple<String, String, String?>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    SettingsPickerSheet(
        title = title,
        onDismiss = onDismiss,
    ) {
        val maxListHeight = (LocalSettingsSheetMaxHeight.current - SETTINGS_SHEET_CHROME_DP).coerceAtLeast(280.dp)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxListHeight)
                .nestedScroll(rememberConsumeSheetScroll()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(options, key = { it.first }) { (id, label, detail) ->
                val selected = id == selectedId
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
                        .clickable { onSelect(id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                        )
                        if (!detail.isNullOrBlank()) {
                            Text(
                                text = detail,
                                fontSize = 13.sp,
                                color = SonoraTextMuted,
                            )
                        }
                    }
                    SettingsRadioIndicator(selected = selected)
                }
            }
        }
    }
}

private fun normalizeQualityId(raw: String?): String = when (raw) {
    "hi-res", "lossless", "high", "normal", "low" -> raw
    else -> "hi-res"
}

private fun normalizeTranscodeFormat(raw: String?): String = when (raw) {
    "mp3", "opus", "aac" -> raw
    else -> ""
}

private fun normalizeTranscodeBitrate(raw: Int): Int = when (raw) {
    0, 320, 256, 192, 160, 128, 96, 64 -> raw
    else -> 0
}

private fun effectiveQualityId(id: String, provider: MusicProviderOption): String = when (provider) {
    MusicProviderOption.YouTubeMusic, MusicProviderOption.Spotify, MusicProviderOption.SoundCloud -> when (id) {
        "hi-res", "lossless", "high" -> "high"
        "normal" -> "normal"
        "low" -> "low"
        else -> "high"
    }
    else -> normalizeQualityId(id)
}

private fun qualityOptionsFor(provider: MusicProviderOption, s2: Stage2Strings): List<Pair<String, String>> =
    when (provider) {
        MusicProviderOption.YouTubeMusic, MusicProviderOption.Spotify, MusicProviderOption.SoundCloud -> listOf(
            "high" to s2.qualityHigh,
            "normal" to s2.qualityNormal,
            "low" to s2.qualityLow,
        )
        else -> listOf(
            "hi-res" to s2.qualityHiRes,
            "lossless" to s2.qualityLossless,
            "high" to s2.qualityHigh,
            "normal" to s2.qualityNormal,
            "low" to s2.qualityLow,
        )
    }

private fun streamQualityLabel(id: String, provider: MusicProviderOption, s2: Stage2Strings): String =
    when (effectiveQualityId(id, provider)) {
        "hi-res" -> s2.qualityHiRes
        "lossless" -> s2.qualityLossless
        "high" -> s2.qualityHigh
        "normal" -> s2.qualityNormal
        else -> s2.qualityLow
    }

private fun streamFormatLabel(format: String, s2: Stage2Strings): String = when (format) {
    "mp3" -> s2.formatMp3
    "opus" -> s2.formatOpus
    "aac" -> s2.formatAac
    else -> s2.formatOriginal
}

private fun streamBitrateLabel(bitrate: Int, s2: Stage2Strings): String =
    if (bitrate <= 0) s2.bitrateUnlimited else s2.formatKbps(bitrate)


@Composable
private fun SettingsEqualizerRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sonora_equalizer),
            contentDescription = null,
            tint = if (enabled) SonoraPrimary else SonoraTextSecondary,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = SonoraTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (enabled) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(SonoraPrimary),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_sonora_chevron_right),
            contentDescription = null,
            tint = SonoraTextMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun UpdateVersionRow(
    appVersion: String,
    status: AppUpdateStatus,
    strings: AppStrings,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val statusText = when (status) {
        AppUpdateStatus.Idle -> strings.updateStatusNever
        AppUpdateStatus.Checking -> strings.updateStatusChecking
        is AppUpdateStatus.UpToDate -> strings.updateStatusLatest(status.currentVersion)
        is AppUpdateStatus.Available -> strings.updateStatusFound(status.release.version)
        is AppUpdateStatus.Downloading -> {
            val base = strings.updateDownloading(status.release.version)
            val pct = status.progress?.let { (it * 100f).toInt().coerceIn(0, 100) }
            if (pct != null) "$base ($pct%)" else base
        }
        is AppUpdateStatus.ReadyToInstall -> strings.updateReady(status.release.version)
        AppUpdateStatus.Failed -> strings.updateStatusFailed
    }
    val hasInstallable = status is AppUpdateStatus.Available || status is AppUpdateStatus.ReadyToInstall
    val isBusy = status is AppUpdateStatus.Checking || status is AppUpdateStatus.Downloading
    val actionLabel = if (hasInstallable) strings.updateNowAction else strings.checkUpdatesAction

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = strings.versionTitle(appVersion),
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = SonoraTextPrimary,
                )
                Text(
                    text = statusText,
                    fontSize = 13.sp,
                    color = if (hasInstallable) SonoraTextPrimary.copy(alpha = 0.85f) else SonoraTextSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hasInstallable) SonoraPrimary else SonoraSurface)
                    .then(
                        if (hasInstallable) {
                            Modifier
                        } else {
                            Modifier.border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                        },
                    )
                    .clickable(enabled = !isBusy) {
                        if (hasInstallable) onInstallUpdate() else onCheckUpdates()
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 13.sp,
                    fontWeight = if (hasInstallable) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        hasInstallable -> SonoraOnPrimary
                        isBusy -> SonoraTextMuted
                        else -> SonoraTextPrimary
                    },
                )
            }
        }
        if (status is AppUpdateStatus.Downloading) {
            val progress = status.progress
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = SonoraPrimary,
                    trackColor = SonoraMuted,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = SonoraPrimary,
                    trackColor = SonoraMuted,
                )
            }
        }
    }
}

@Composable
private fun SettingsLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = SonoraTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_sonora_external_link),
            contentDescription = null,
            tint = SonoraTextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}


private fun normalizeLyricsScale(raw: Float): Float {
    val clamped = if (raw.isFinite()) raw.coerceIn(MIN_LYRICS_SCALE, MAX_LYRICS_SCALE) else 1.0f
    return (clamped * 10f).roundToInt() / 10f
}

private fun normalizeRomanizationScripts(raw: Set<String>?): Set<String> {
    if (raw == null) return DEFAULT_ROMANIZATION_SCRIPTS
    val allowed = RomanizationScriptOption.entries.mapTo(HashSet()) { it.id }
    return raw.filterTo(LinkedHashSet()) { it in allowed }
}

private fun normalizeProviderOrder(raw: String?): List<String> {
    val parts = raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    return normalizeProviderOrder(parts)
}

private fun normalizeProviderOrder(raw: List<String>): List<String> {
    val seen = LinkedHashSet<String>()
    for (p in raw) {
        if (p in DEFAULT_LYRICS_PROVIDERS) {
            seen.add(p)
        }
    }
    for (p in DEFAULT_LYRICS_PROVIDERS) {
        seen.add(p)
    }
    return seen.toList()
}

private fun normalizeEnabledProviders(raw: Set<String>?): Set<String> {
    if (raw == null) return DEFAULT_LYRICS_PROVIDERS.toSet()
    return raw.filterTo(LinkedHashSet()) { it in DEFAULT_LYRICS_PROVIDERS }
}

@Composable
private fun ThemeSelectorRow(
    selectedThemeId: String,
    adaptiveTheme: Boolean,
    s3: Stage3Strings,
    onSelectThemeId: (String) -> Unit,
    onPickFamily: (BundledThemeFamily) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ThemeKindOption.entries.forEach { kind ->
                val selected = selectedThemeId == kind.id
                val previewPalettes = when (kind) {
                    ThemeKindOption.System -> listOf(SonoraDarkPalette, SonoraLightPalette)
                    ThemeKindOption.Dark -> listOf(SonoraDarkPalette)
                    ThemeKindOption.Light -> listOf(SonoraLightPalette)
                }
                ThemePreviewCard(
                    label = kind.label(s3),
                    palettes = previewPalettes,
                    selected = selected,
                    enabled = true,
                    onClick = { onSelectThemeId(kind.id) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        BUNDLED_THEME_FAMILIES.chunked(2).forEach { rowFamilies ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowFamilies.forEach { family ->
                    val activeVariant = family.variants.firstOrNull { it.id == selectedThemeId }
                    val selected = activeVariant != null
                    val label = if (activeVariant != null && family.variants.size > 1) {
                        "${family.name} · ${activeVariant.name}"
                    } else {
                        family.name
                    }
                    ThemePreviewCard(
                        label = label,
                        palettes = family.variants.take(4).map { it.palette },
                        selected = selected,
                        enabled = !adaptiveTheme,
                        onClick = { onPickFamily(family) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(2 - rowFamilies.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    label: String,
    palettes: List<SonoraPalette>,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .clip(RoundedCornerShape(10.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) SonoraPrimary else SonoraBorder,
                    shape = RoundedCornerShape(8.dp),
                ),
        ) {
            val count = palettes.size.coerceAtLeast(1)
            val sliceW = size.width / count
            val pad = 5.dp.toPx()
            val h1 = 5.dp.toPx()
            val h2 = 10.dp.toPx()
            val h3 = 4.dp.toPx()
            val r2 = CornerRadius(2.dp.toPx())
            val r3 = CornerRadius(3.dp.toPx())
            val midY = pad + h1 + ((size.height - pad * 2f - h1 - h2 - h3).coerceAtLeast(0f)) / 2f
            palettes.forEachIndexed { idx, pal ->
                val x0 = idx * sliceW
                val innerW = (sliceW - pad * 2f).coerceAtLeast(0f)
                drawRect(
                    color = pal.background,
                    topLeft = Offset(x0, 0f),
                    size = Size(sliceW + 0.5f, size.height),
                )
                drawRoundRect(
                    color = pal.textPrimary.copy(alpha = 0.85f),
                    topLeft = Offset(x0 + pad, pad),
                    size = Size(innerW * 0.75f, h1),
                    cornerRadius = r2,
                )
                drawRoundRect(
                    color = pal.surface,
                    topLeft = Offset(x0 + pad, midY),
                    size = Size(innerW, h2),
                    cornerRadius = r3,
                )
                drawRoundRect(
                    color = pal.primary,
                    topLeft = Offset(x0 + pad, size.height - pad - h3),
                    size = Size(innerW * 0.55f, h3),
                    cornerRadius = r2,
                )
            }
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LyricsScaleStepperRow(
    title: String,
    subtitle: String,
    scale: Float,
    smallerDesc: String,
    largerDesc: String,
    valueLabel: String,
    onScaleChange: (Float) -> Unit,
) {
    val downScale = normalizeLyricsScale(scale - 0.1f)
    val upScale = normalizeLyricsScale(scale + 0.1f)
    val canDecrease = scale > MIN_LYRICS_SCALE + 0.01f
    val canIncrease = scale < MAX_LYRICS_SCALE - 0.01f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = SonoraTextSecondary,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (canDecrease) Modifier.clickable { onScaleChange(downScale) } else Modifier),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "\u2212",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (canDecrease) SonoraTextPrimary else SonoraTextMuted,
                    )
                }
            }
            Text(
                text = valueLabel,
                style = TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = SonoraTextPrimary,
                modifier = Modifier.width(48.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (canIncrease) Modifier.clickable { onScaleChange(upScale) } else Modifier),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (canIncrease) SonoraTextPrimary else SonoraTextMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun WritingSystemsSheet(
    selectedScripts: Set<String>,
    s3: Stage3Strings,
    onToggleScript: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    SettingsPickerSheet(
        title = s3.romanizationWritingSystems,
        onDismiss = onDismiss,
    ) {
        val maxListHeight = (LocalSettingsSheetMaxHeight.current - SETTINGS_SHEET_CHROME_DP).coerceAtLeast(280.dp)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxListHeight)
                .nestedScroll(rememberConsumeSheetScroll()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(RomanizationScriptOption.entries, key = { it.id }) { script ->
                val checked = script.id in selectedScripts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (checked) SonoraTableActive else SonoraSurface)
                        .border(
                            width = 1.dp,
                            color = if (checked) SonoraPrimary.copy(alpha = 0.55f) else SonoraBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onToggleScript(script.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = script.label(s3),
                        fontSize = 15.sp,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (checked) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (checked) SonoraPrimary else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (checked) SonoraPrimary else SonoraTextMuted.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(6.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (checked) {
                            Text(
                                text = "\u2713",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = SonoraOnPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsSourcesSheet(
    providerOrder: List<String>,
    enabledProviders: Set<String>,
    wordSyncedFirst: Boolean,
    s3: Stage3Strings,
    onWordSyncedFirstChange: (Boolean) -> Unit,
    onToggleProvider: (String, Boolean) -> Unit,
    onMoveEnabledProvider: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val ordered = normalizeProviderOrder(providerOrder)
    val enabledList = ordered.filter { it in enabledProviders }
    val disabledList = ordered.filter { it !in enabledProviders }

    val sheetListHeight = (LocalSettingsSheetMaxHeight.current - SETTINGS_SHEET_CHROME_DP).coerceAtLeast(280.dp)
    val consumeSheetScroll = rememberConsumeSheetScroll()

    SettingsPickerSheet(
        title = s3.lyricsSources,
        onDismiss = onDismiss,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetListHeight)
                .nestedScroll(consumeSheetScroll),
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "word_synced_first") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                ) {
                    SettingsSwitchRow(
                        title = s3.wordSyncedFirst,
                        subtitle = s3.wordSyncedFirstDetail,
                        checked = wordSyncedFirst,
                        onCheckedChange = onWordSyncedFirstChange,
                    )
                }
            }
            item(key = "priority_header") {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = s3.groupPriority,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextMuted,
                    )
                    Text(
                        text = s3.lyricsPriorityDetail,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                    )
                }
            }
            itemsIndexed(enabledList, key = { _, p -> "en_" + p }) { index, provider ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SonoraSurface)
                        .border(1.dp, SonoraBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = (index + 1).toString(),
                        style = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = SonoraTextMuted,
                        modifier = Modifier.width(18.dp),
                    )
                    Text(
                        text = lyricsProviderLabel(provider, s3),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (enabledList.size > 1) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SonoraMuted)
                                .then(
                                    if (index > 0) {
                                        Modifier.clickable { onMoveEnabledProvider(provider, -1) }
                                    } else {
                                        Modifier.alpha(0.35f)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "\u2191",
                                fontSize = 16.sp,
                                color = SonoraTextPrimary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SonoraMuted)
                                .then(
                                    if (index < enabledList.lastIndex) {
                                        Modifier.clickable { onMoveEnabledProvider(provider, 1) }
                                    } else {
                                        Modifier.alpha(0.35f)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "\u2193",
                                fontSize = 16.sp,
                                color = SonoraTextPrimary,
                            )
                        }
                    }
                    Switch(
                        checked = true,
                        onCheckedChange = { onToggleProvider(provider, false) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SonoraOnPrimary,
                            checkedTrackColor = SonoraPrimary,
                            checkedBorderColor = SonoraPrimary,
                        ),
                    )
                }
            }
            items(disabledList, key = { p -> "dis_" + p }) { provider ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SonoraSurface.copy(alpha = 0.6f))
                        .border(1.dp, SonoraBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = lyricsProviderLabel(provider, s3),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = false,
                        onCheckedChange = { onToggleProvider(provider, true) },
                        colors = SwitchDefaults.colors(
                            uncheckedThumbColor = SonoraTextSecondary,
                            uncheckedTrackColor = SonoraMuted,
                            uncheckedBorderColor = SonoraBorder,
                        ),
                    )
                }
            }
        }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MusicFoldersRow(
    includedFolders: Set<String>,
    discoveredFolders: List<String>,
    s4: Stage4Strings,
    onAddFolder: () -> Unit,
    onToggleFolder: (String) -> Unit,
    onClearFolders: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = s4.musicFoldersTitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                )
                Text(
                    text = if (includedFolders.isEmpty()) s4.localFolderEmpty else includedFolders.sorted().joinToString(", "),
                    fontSize = 13.sp,
                    color = SonoraTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (includedFolders.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SonoraSurface)
                        .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onClearFolders)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = s4.clearAction,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextSecondary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SonoraSurface)
                    .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                    .clickable(onClick = onAddFolder)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = s4.addFolder,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                )
            }
        }
        val allChips = (discoveredFolders + includedFolders).distinct().sortedBy { it.lowercase() }
        if (allChips.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allChips.forEach { folder ->
                    val active = folder in includedFolders
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) SonoraPrimary else SonoraSurface,
                        border = BorderStroke(1.dp, if (active) SonoraPrimary else SonoraBorder),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleFolder(folder) },
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = folder.trimEnd('/'),
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) SonoraOnPrimary else SonoraTextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
