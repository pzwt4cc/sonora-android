package io.github.pzwt4cc.sonora_android

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val PREFS_NAME = "sonora_settings"
private const val KEY_HIDE_SHORT = "hide_short_tracks"
private const val KEY_TRACK_NUMBERS = "show_track_numbers"
private const val KEY_AMBIENT_BACKDROP = "ambient_backdrop"
private const val KEY_DYNAMIC_ACCENT = "dynamic_accent"
private const val KEY_SHOW_TIME_LEFT = "show_time_left"
private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
private const val KEY_PAUSE_ON_NOISY = "pause_on_noisy"
private const val KEY_MUSIC_PROVIDER = "music_provider"

internal const val PROVIDER_OFFLINE = "offline"

private const val SOURCE_URL = "https://github.com/sonorahq/sonora"
private const val FORK_URL = "https://github.com/pzwt4cc/sonora-android"
private const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

internal enum class MusicProviderOption(val slug: String, val label: String) {
    Offline(PROVIDER_OFFLINE, "Офлайн (Локальная библиотека)"),
    YouTubeMusic("youtube", "YouTube Music"),
    Spotify("spotify", "Spotify"),
    AppleMusic("apple", "Apple Music"),
    Tidal("tidal", "TIDAL"),
    Deezer("deezer", "Deezer"),
    Subsonic("subsonic", "Subsonic"),
    Jellyfin("jellyfin", "Jellyfin"),
    Plex("plex", "Plex");

    companion object {
        fun fromSlug(slug: String?): MusicProviderOption =
            entries.firstOrNull { it.slug == slug } ?: Offline
    }
}

internal data class SonoraSettingsState(
    val hideShortTracks: Boolean = false,
    val showTrackNumbers: Boolean = true,
    val ambientBackdrop: Boolean = true,
    val dynamicAccent: Boolean = true,
    val showTimeLeft: Boolean = false,
    val keepScreenOn: Boolean = false,
    val pauseOnNoisy: Boolean = true,
    val musicProvider: String = PROVIDER_OFFLINE,
)

internal object SonoraPrefs {
    fun load(context: Context): SonoraSettingsState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val provider = prefs.getString(KEY_MUSIC_PROVIDER, PROVIDER_OFFLINE)
            ?.takeIf { it.isNotBlank() }
            ?: PROVIDER_OFFLINE
        return SonoraSettingsState(
            hideShortTracks = prefs.getBoolean(KEY_HIDE_SHORT, false),
            showTrackNumbers = prefs.getBoolean(KEY_TRACK_NUMBERS, true),
            ambientBackdrop = prefs.getBoolean(KEY_AMBIENT_BACKDROP, true),
            dynamicAccent = prefs.getBoolean(KEY_DYNAMIC_ACCENT, true),
            showTimeLeft = prefs.getBoolean(KEY_SHOW_TIME_LEFT, false),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false),
            pauseOnNoisy = prefs.getBoolean(KEY_PAUSE_ON_NOISY, true),
            musicProvider = MusicProviderOption.fromSlug(provider).slug,
        )
    }

    fun save(context: Context, state: SonoraSettingsState) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HIDE_SHORT, state.hideShortTracks)
            .putBoolean(KEY_TRACK_NUMBERS, state.showTrackNumbers)
            .putBoolean(KEY_AMBIENT_BACKDROP, state.ambientBackdrop)
            .putBoolean(KEY_DYNAMIC_ACCENT, state.dynamicAccent)
            .putBoolean(KEY_SHOW_TIME_LEFT, state.showTimeLeft)
            .putBoolean(KEY_KEEP_SCREEN_ON, state.keepScreenOn)
            .putBoolean(KEY_PAUSE_ON_NOISY, state.pauseOnNoisy)
            .putString(KEY_MUSIC_PROVIDER, state.musicProvider)
            .apply()
    }
}

private enum class SettingsTabItem(val title: String) {
    General("General"),
    Appearance("Appearance"),
    Playback("Playback"),
    Lyrics("Lyrics"),
    About("About"),
}

@DrawableRes
private fun SettingsTabItem.iconRes(): Int = when (this) {
    SettingsTabItem.General -> R.drawable.ic_sonora_settings
    SettingsTabItem.Appearance -> R.drawable.ic_sonora_palette
    SettingsTabItem.Playback -> R.drawable.ic_sonora_play
    SettingsTabItem.Lyrics -> R.drawable.ic_sonora_lyrics
    SettingsTabItem.About -> R.drawable.ic_sonora_info
}

@Composable
internal fun SettingsScreen(
    settings: SonoraSettingsState,
    onSettingsChange: (SonoraSettingsState) -> Unit,
    trackCount: Int,
    coreVersion: String,
    storageStatus: String,
    onRescanLibrary: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTabItem.General) }
    val appVersion = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.51.1"
        }.getOrDefault("0.51.1")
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
                        contentDescription = "Back",
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Settings",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                    color = SonoraTextPrimary,
                )
            }

            // Sonora pill TabBar strip matching crates/views/src/screens/settings/header.rs.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SonoraPopover)
                    .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SettingsTabItem.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    Row(
                        modifier = Modifier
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
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes()),
                            contentDescription = null,
                            tint = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = tab.title,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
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
                        SettingsGroup(title = "Provider") {
                            ProviderSelectorSection(
                                selectedProvider = MusicProviderOption.fromSlug(settings.musicProvider),
                                onSelectProvider = { option ->
                                    onSettingsChange(settings.copy(musicProvider = option.slug))
                                },
                            )
                        }

                        SettingsGroup(title = "Library") {
                            SettingsSwitchRow(
                                title = "Hide short clips",
                                subtitle = "Filter out audio shorter than 30 seconds",
                                checked = settings.hideShortTracks,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(hideShortTracks = it))
                                },
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = "Rescan local library",
                                subtitle = "$trackCount tracks indexed from MediaStore",
                                actionLabel = "Rescan",
                                onClick = onRescanLibrary,
                            )
                        }

                        SettingsGroup(title = "Interface") {
                            SettingsSwitchRow(
                                title = "Show track numbers",
                                subtitle = "Display tabular row indices in library list",
                                checked = settings.showTrackNumbers,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(showTrackNumbers = it))
                                },
                            )
                        }
                    }

                    SettingsTabItem.Appearance -> {
                        SettingsGroup(title = "Now playing") {
                            SettingsSwitchRow(
                                title = "Ambient blurred cover",
                                subtitle = "Show blurred album art backdrop behind controls",
                                checked = settings.ambientBackdrop,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(ambientBackdrop = it))
                                },
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = "Dynamic cover accent",
                                subtitle = "Tint seek bar and active icons from artwork hue",
                                checked = settings.dynamicAccent,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(dynamicAccent = it))
                                },
                            )
                        }

                        SettingsGroup(title = "Player bar") {
                            SettingsSwitchRow(
                                title = "Show remaining time",
                                subtitle = "Display time left instead of total track length",
                                checked = settings.showTimeLeft,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(showTimeLeft = it))
                                },
                            )
                        }
                    }

                    SettingsTabItem.Playback -> {
                        SettingsGroup(title = "Playing") {
                            SettingsSwitchRow(
                                title = "Pause when audio device disconnects",
                                subtitle = "Stop playback if headphones or Bluetooth unplug",
                                checked = settings.pauseOnNoisy,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(pauseOnNoisy = it))
                                },
                            )
                            SettingsDivider()
                            SettingsSwitchRow(
                                title = "Keep screen awake",
                                subtitle = "Prevent screen timeout while Now Playing is open",
                                checked = settings.keepScreenOn,
                                onCheckedChange = {
                                    onSettingsChange(settings.copy(keepScreenOn = it))
                                },
                            )
                        }
                    }

                    SettingsTabItem.Lyrics -> {
                        SettingsGroup(title = "Lyrics") {
                            SettingsSwitchRow(
                                title = "Synced lyrics",
                                subtitle = "Fetched from LRCLIB and cached locally via Rust core",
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
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_music_note),
                                contentDescription = "Sonora",
                                tint = SonoraTextPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Sonora",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary,
                                )
                                Text(
                                    text = "Unofficial Android Port",
                                    fontSize = 13.sp,
                                    color = SonoraTextSecondary,
                                )
                            }
                        }

                        SettingsGroup(title = "Updates & Core") {
                            SettingsValueRow(
                                label = "App version",
                                value = appVersion,
                                tabular = true,
                            )
                            SettingsDivider()
                            SettingsValueRow(
                                label = "Rust core",
                                value = coreVersion,
                                tabular = false,
                            )
                            SettingsDivider()
                            SettingsValueRow(
                                label = "SQLite storage",
                                value = storageStatus,
                                tabular = false,
                            )
                        }

                        SettingsGroup(title = "Project") {
                            SettingsLinkRow(
                                title = "Source code",
                                subtitle = "github.com/sonorahq/sonora",
                                onClick = { openUrl(SOURCE_URL) },
                            )
                            SettingsDivider()
                            SettingsLinkRow(
                                title = "Android fork",
                                subtitle = "github.com/pzwt4cc/sonora-android",
                                onClick = { openUrl(FORK_URL) },
                            )
                            SettingsDivider()
                            SettingsLinkRow(
                                title = "License",
                                subtitle = "GNU General Public License v3.0 or later (GPL-3.0-or-later)",
                                onClick = { openUrl(LICENSE_URL) },
                            )
                        }

                        Text(
                            text = "Copyright © 2026 Sonora Contributors. Sonora comes with absolutely no warranty. It is free software, and you are welcome to redistribute it under the terms of the GNU General Public License version 3 or later. Unofficial Android client.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = SonoraTextMuted,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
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
    subtitle: String,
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
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = if (enabled) SonoraTextSecondary else SonoraTextMuted,
            )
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
private fun SettingsValueRow(
    label: String,
    value: String,
    tabular: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = SonoraTextMuted,
        )
        Text(
            text = value,
            style = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = if (tabular) "tnum" else null,
            ),
            color = SonoraTextPrimary,
        )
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


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderSelectorSection(
    selectedProvider: MusicProviderOption,
    onSelectProvider: (MusicProviderOption) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Источник музыки",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
            Text(
                text = "Активный режим: ${selectedProvider.label}",
                fontSize = 12.sp,
                color = SonoraTextSecondary,
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MusicProviderOption.entries.forEach { option ->
                val selected = option == selectedProvider
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (selected) SonoraTextPrimary else SonoraSurface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) SonoraTextPrimary else SonoraBorder,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { onSelectProvider(option) },
                ) {
                    Text(
                        text = option.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) SonoraBg else SonoraTextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (selectedProvider != MusicProviderOption.Offline) {
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Выбран ${selectedProvider.label}. Будет использован для онлайн-поиска и потока на следующем этапе.",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = SonoraTextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}
