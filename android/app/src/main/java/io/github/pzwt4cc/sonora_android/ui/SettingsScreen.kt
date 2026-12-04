package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.AppUpdateStatus
import io.github.pzwt4cc.sonora_android.i18n.AppLanguage
import io.github.pzwt4cc.sonora_android.i18n.AppStrings
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.EqStrings
import io.github.pzwt4cc.sonora_android.i18n.eqStringsFor

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.ProviderSessionSummary
import uniffi.sonora_ffi.deleteProviderSession
import uniffi.sonora_ffi.getSignedInProviders

private const val PREFS_NAME = "sonora_settings"
private const val KEY_HIDE_SHORT = "hide_short_tracks"
private const val KEY_TRACK_NUMBERS = "show_track_numbers"
private const val KEY_COMPACT_LIST = "compact_track_list"
private const val KEY_SHOW_LIST_COVERS = "show_list_covers"
private const val KEY_AMBIENT_BACKDROP = "ambient_backdrop"
private const val KEY_DYNAMIC_ACCENT = "dynamic_accent"
private const val KEY_SHOW_TIME_LEFT = "show_time_left"
private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
private const val KEY_PAUSE_ON_NOISY = "pause_on_noisy"
private const val KEY_MUSIC_PROVIDER = "music_provider"
private const val KEY_APP_LANGUAGE = "app_language"
private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
private const val KEY_VISUALIZER_STYLE = "visualizer_style"
private const val KEY_NORMALIZE_LOUDNESS = "normalize_loudness"

internal const val PROVIDER_OFFLINE = "offline"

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
    Tidal("tidal", "TIDAL"),
    Subsonic("subsonic", "Subsonic"),
    Jellyfin("jellyfin", "Jellyfin"),
    Plex("plex", "Plex");

    fun label(strings: AppStrings): String =
        if (this == Offline) strings.providerOfflineLabel else displayName

    @DrawableRes
    fun iconRes(): Int = when (this) {
        Offline -> R.drawable.ic_sonora_music_note
        YouTubeMusic -> R.drawable.ic_provider_youtube
        Tidal -> R.drawable.ic_provider_tidal
        Subsonic -> R.drawable.ic_provider_subsonic
        Jellyfin -> R.drawable.ic_provider_jellyfin
        Plex -> R.drawable.ic_provider_plex
    }

    fun brandColor(): Color = when (this) {
        Offline -> SonoraTextPrimary
        YouTubeMusic -> Color(0xFFFF0033)
        Tidal -> SonoraTextPrimary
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
    val keepScreenOn: Boolean = false,
    val pauseOnNoisy: Boolean = true,
    val musicProvider: String = PROVIDER_OFFLINE,
    val appLanguage: String = AppLanguage.System.id,
    val onboardingCompleted: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val visualizerStyle: String = VisualizerStyleOption.None.id,
    val normalizeLoudness: Boolean = false,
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
        val onboardingCompleted = if (prefs.contains(KEY_ONBOARDING_COMPLETED)) {
            prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        } else {
            prefs.all.isNotEmpty()
        }
        return SonoraSettingsState(
            hideShortTracks = prefs.getBoolean(KEY_HIDE_SHORT, false),
            showTrackNumbers = prefs.getBoolean(KEY_TRACK_NUMBERS, true),
            compactTrackList = prefs.getBoolean(KEY_COMPACT_LIST, false),
            showListCovers = prefs.getBoolean(KEY_SHOW_LIST_COVERS, true),
            ambientBackdrop = prefs.getBoolean(KEY_AMBIENT_BACKDROP, true),
            dynamicAccent = prefs.getBoolean(KEY_DYNAMIC_ACCENT, true),
            showTimeLeft = prefs.getBoolean(KEY_SHOW_TIME_LEFT, false),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false),
            pauseOnNoisy = prefs.getBoolean(KEY_PAUSE_ON_NOISY, true),
            musicProvider = MusicProviderOption.fromSlug(provider).slug,
            appLanguage = AppLanguage.fromId(language).id,
            onboardingCompleted = onboardingCompleted,
            autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
            visualizerStyle = VisualizerStyleOption.fromId(prefs.getString(KEY_VISUALIZER_STYLE, VisualizerStyleOption.None.id)).id,
            normalizeLoudness = prefs.getBoolean(KEY_NORMALIZE_LOUDNESS, false),
        )
    }

    fun save(context: Context, state: SonoraSettingsState) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HIDE_SHORT, state.hideShortTracks)
            .putBoolean(KEY_TRACK_NUMBERS, state.showTrackNumbers)
            .putBoolean(KEY_COMPACT_LIST, state.compactTrackList)
            .putBoolean(KEY_SHOW_LIST_COVERS, state.showListCovers)
            .putBoolean(KEY_AMBIENT_BACKDROP, state.ambientBackdrop)
            .putBoolean(KEY_DYNAMIC_ACCENT, state.dynamicAccent)
            .putBoolean(KEY_SHOW_TIME_LEFT, state.showTimeLeft)
            .putBoolean(KEY_KEEP_SCREEN_ON, state.keepScreenOn)
            .putBoolean(KEY_PAUSE_ON_NOISY, state.pauseOnNoisy)
            .putString(KEY_MUSIC_PROVIDER, state.musicProvider)
            .putString(KEY_APP_LANGUAGE, state.appLanguage)
            .putBoolean(KEY_ONBOARDING_COMPLETED, state.onboardingCompleted)
            .putBoolean(KEY_AUTO_CHECK_UPDATES, state.autoCheckUpdates)
            .putString(KEY_VISUALIZER_STYLE, state.visualizerStyle)
            .putBoolean(KEY_NORMALIZE_LOUDNESS, state.normalizeLoudness)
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
    onSessionsChanged: () -> Unit = {},
    eqEnabled: Boolean = false,
    onOpenEqualizer: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataDir = remember(context) { context.filesDir.absolutePath }
    val strings = LocalAppStrings.current
    val eqStrings = remember(strings.localeTag) { eqStringsFor(strings.localeTag) }
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTabItem.General) }
    var signedInProviders by remember { mutableStateOf<Map<String, ProviderSessionSummary>>(emptyMap()) }
    var authTargetProvider by remember { mutableStateOf<MusicProviderOption?>(null) }
    var showVisualizerPicker by remember { mutableStateOf(false) }

    fun reloadSessions() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { getSignedInProviders(dataDir).associateBy { it.provider } }
                    .getOrDefault(emptyMap())
            }
            signedInProviders = loaded
            onSessionsChanged()
        }
    }

    LaunchedEffect(dataDir) {
        signedInProviders = withContext(Dispatchers.IO) {
            runCatching { getSignedInProviders(dataDir).associateBy { it.provider } }
                .getOrDefault(emptyMap())
        }
    }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg)
            .clickable(enabled = false, onClick = {}),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_chevron_left),
                        contentDescription = strings.back,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.settingsTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                    color = SonoraTextPrimary,
                )
            }

            // Wrapped Sonora tab container so all tabs remain accessible without horizontal scrolling.
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SonoraPopover)
                    .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SettingsTabItem.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) SonoraMuted else Color.Transparent)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.08f),
                                        RoundedCornerShape(6.dp),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { selectedTab = tab }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes()),
                            contentDescription = null,
                            tint = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = tab.title(strings),
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when (selectedTab) {
                    SettingsTabItem.General -> {
                        SettingsGroup(title = strings.languageGroup) {
                            LanguageSelectorSection(
                                selectedLanguage = AppLanguage.fromId(settings.appLanguage),
                                strings = strings,
                                onSelectLanguage = { lang ->
                                    onSettingsChange(settings.copy(appLanguage = lang.id))
                                },
                            )
                        }

                        val activeProvider = MusicProviderOption.fromSlug(settings.musicProvider)
                        SettingsGroup(title = strings.providerGroup) {
                            ProviderListSection(
                                selectedProvider = activeProvider,
                                signedInProviders = signedInProviders,
                                strings = strings,
                                onSelectProvider = { option ->
                                    onSettingsChange(settings.copy(musicProvider = option.slug))
                                },
                                onSignInProvider = { option ->
                                    authTargetProvider = option
                                },
                                onSignOutProvider = { option ->
                                    clearSonoraWebViewData()
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            runCatching { deleteProviderSession(dataDir, option.slug) }
                                        }
                                        reloadSessions()
                                    }
                                },
                            )
                        }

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
                        }
                    }

                    SettingsTabItem.Appearance -> {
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

                        SettingsGroup(title = strings.playerBarGroup) {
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

                    SettingsTabItem.Playback -> {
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
                                title = strings.keepScreenAwake,
                                subtitle = strings.keepScreenAwakeSub,
                                checked = settings.keepScreenOn,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(keepScreenOn = it))
                                },
                            )
                        }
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

                    SettingsTabItem.Lyrics -> {
                        SettingsGroup(title = strings.lyricsTitle) {
                            SettingsSwitchRow(
                                title = strings.syncedLyrics,
                                subtitle = strings.syncedLyricsSub,
                                checked = true,
                                enabled = false,
                                onCheckedChange = {},
                            )
                        }
                    }

                    SettingsTabItem.About -> {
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
                        }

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
        }

        AnimatedVisibility(
            visible = authTargetProvider != null,
            enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
        ) {
            authTargetProvider?.let { target ->
                ProviderAuthScreen(
                    provider = target,
                    dataDir = dataDir,
                    onSuccess = {
                        authTargetProvider = null
                        reloadSessions()
                    },
                    onCancel = {
                        authTargetProvider = null
                    },
                )
            }
        }
    }

    if (showVisualizerPicker) {
        val currentStyle = VisualizerStyleOption.fromId(settings.visualizerStyle)
        AlertDialog(
            onDismissRequest = { showVisualizerPicker = false },
            containerColor = SonoraPopover,
            title = {
                Text(
                    text = eqStrings.visualizerTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisualizerStyleOption.entries.forEach { option ->
                        val selected = option == currentStyle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) SonoraMuted else SonoraSurface)
                                .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    showVisualizerPicker = false
                                    onSettingsChange(settings.copy(visualizerStyle = option.id))
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = option.label(eqStrings),
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (selected) SonoraTextPrimary else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(SonoraTextPrimary),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVisualizerPicker = false }) {
                    Text(strings.closeAction, color = SonoraTextPrimary)
                }
            },
        )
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
            .clickable { showPicker = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = currentTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (currentSubtitle != null) {
                Text(
                    text = currentSubtitle,
                    fontSize = 12.sp,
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
            modifier = Modifier.size(16.dp),
        )
    }

    if (showPicker) {
        LanguagePickerDialog(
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
private fun LanguagePickerDialog(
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        title = {
            Text(
                text = strings.languageGroup,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp),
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
                            modifier = Modifier.size(15.dp),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = strings.languageSearchHint,
                                    fontSize = 13.sp,
                                    color = SonoraTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = SonoraTextPrimary, fontSize = 13.sp),
                                cursorBrush = SolidColor(SonoraTextPrimary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.size(22.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_close),
                                    contentDescription = strings.clearSearch,
                                    tint = SonoraTextSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }

                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.languageNoneFound,
                            fontSize = 13.sp,
                            color = SonoraTextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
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
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSelected) SonoraMuted else Color.Transparent)
                                    .clickable { onSelectLanguage(lang) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) SonoraTextPrimary else SonoraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = 1.5.dp,
                                            color = if (isSelected) SonoraTextPrimary else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(SonoraTextPrimary),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.closeAction, color = SonoraTextPrimary)
            }
        },
    )
}

@Composable
private fun ProviderListSection(
    selectedProvider: MusicProviderOption,
    signedInProviders: Map<String, ProviderSessionSummary>,
    strings: AppStrings,
    onSelectProvider: (MusicProviderOption) -> Unit,
    onSignInProvider: (MusicProviderOption) -> Unit,
    onSignOutProvider: (MusicProviderOption) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        MusicProviderOption.entries.forEachIndexed { index, option ->
            val selected = option == selectedProvider
            val session = signedInProviders[option.slug]

            val subtitle = when {
                selected && session != null -> listOfNotNull(
                    strings.providerActiveStatus,
                    strings.providerSignedInStatus,
                    session.accountLabel,
                ).joinToString(" · ")
                selected -> strings.providerActiveStatus
                session != null -> listOfNotNull(
                    strings.providerSignedInStatus,
                    session.accountLabel,
                ).joinToString(" · ")
                option == MusicProviderOption.Offline -> strings.providerOfflineDesc
                else -> strings.providerOnlineDesc
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { onSelectProvider(option) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) SonoraMuted else SonoraSurface)
                        .border(1.dp, SonoraBorder, RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val iconTint = if (option == MusicProviderOption.Offline) {
                        if (selected) SonoraTextPrimary else SonoraTextSecondary
                    } else if (selected || session != null) {
                        option.brandColor()
                    } else {
                        option.brandColor().copy(alpha = 0.78f)
                    }
                    Icon(
                        painter = painterResource(option.iconRes()),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = option.label(strings),
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = if (selected || session != null) {
                            SonoraTextPrimary.copy(alpha = 0.78f)
                        } else {
                            SonoraTextMuted
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(
                            width = 1.5.dp,
                            color = if (selected) SonoraTextPrimary else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(SonoraTextPrimary),
                        )
                    }
                }
            }

            if (selected && option != MusicProviderOption.Offline) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (session != null) {
                                    strings.providerSignedInStatus
                                } else {
                                    strings.providerSignedOutStatus
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = session?.accountLabel ?: option.displayName,
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (session != null) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = SonoraPopover,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { onSignOutProvider(option) },
                            ) {
                                Text(
                                    text = strings.signOutAction,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SonoraTextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = SonoraTextPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { onSignInProvider(option) },
                            ) {
                                Text(
                                    text = strings.signInAction,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraBg,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (index < MusicProviderOption.entries.lastIndex) {
                SettingsDivider()
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = SonoraTextMuted,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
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
private fun SettingsDivider() {
    HorizontalDivider(
        color = SonoraRowDivider,
        thickness = 0.5.dp,
        modifier = Modifier.padding(horizontal = 14.dp),
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (enabled) {
                    Modifier.clickable { onCheckedChange(!checked) }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) SonoraTextPrimary else SonoraTextSecondary,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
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
                checkedTrackColor = SonoraTextPrimary,
                checkedBorderColor = SonoraTextPrimary,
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
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = SonoraTextSecondary,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(SonoraSurface)
                .border(1.dp, SonoraBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = actionLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
        }
    }
}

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
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sonora_equalizer),
            contentDescription = null,
            tint = if (enabled) SonoraTextPrimary else SonoraTextSecondary,
            modifier = Modifier.size(20.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = SonoraTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (enabled) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(SonoraTextPrimary),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_sonora_chevron_right),
            contentDescription = null,
            tint = SonoraTextMuted,
            modifier = Modifier.size(16.dp),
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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = strings.versionTitle(appVersion),
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = SonoraTextPrimary,
                )
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = if (hasInstallable) SonoraTextPrimary.copy(alpha = 0.85f) else SonoraTextSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (hasInstallable) SonoraTextPrimary else SonoraSurface)
                    .then(
                        if (hasInstallable) {
                            Modifier
                        } else {
                            Modifier.border(1.dp, SonoraBorder, RoundedCornerShape(6.dp))
                        },
                    )
                    .clickable(enabled = !isBusy) {
                        if (hasInstallable) onInstallUpdate() else onCheckUpdates()
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 12.sp,
                    fontWeight = if (hasInstallable) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        hasInstallable -> SonoraBg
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
                    color = SonoraTextPrimary,
                    trackColor = SonoraMuted,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = SonoraTextPrimary,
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
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = SonoraTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_sonora_external_link),
            contentDescription = null,
            tint = SonoraTextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}
