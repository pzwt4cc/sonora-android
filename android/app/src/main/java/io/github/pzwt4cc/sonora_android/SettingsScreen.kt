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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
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

private const val SOURCE_URL = "https://github.com/sonorahq/sonora"
private const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

internal data class SonoraSettingsState(
    val hideShortTracks: Boolean = false,
    val showTrackNumbers: Boolean = true,
    val ambientBackdrop: Boolean = true,
    val dynamicAccent: Boolean = true,
    val showTimeLeft: Boolean = false,
    val keepScreenOn: Boolean = false,
    val pauseOnNoisy: Boolean = true,
)

internal object SonoraPrefs {
    fun load(context: Context): SonoraSettingsState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SonoraSettingsState(
            hideShortTracks = prefs.getBoolean(KEY_HIDE_SHORT, false),
            showTrackNumbers = prefs.getBoolean(KEY_TRACK_NUMBERS, true),
            ambientBackdrop = prefs.getBoolean(KEY_AMBIENT_BACKDROP, true),
            dynamicAccent = prefs.getBoolean(KEY_DYNAMIC_ACCENT, true),
            showTimeLeft = prefs.getBoolean(KEY_SHOW_TIME_LEFT, false),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false),
            pauseOnNoisy = prefs.getBoolean(KEY_PAUSE_ON_NOISY, true),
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

private val ChevronLeftIcon: ImageVector by lazy {
    vectorIcon("ChevronLeft") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(15.41f, 7.41f)
            lineTo(14f, 6f)
            lineTo(8f, 12f)
            lineTo(14f, 18f)
            lineTo(15.41f, 16.59f)
            lineTo(10.83f, 12f)
            close()
        }
    }
}

private val PaletteIcon: ImageVector by lazy {
    vectorIcon("Palette") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(12f, 3f)
            curveTo(7.03f, 3f, 3f, 6.58f, 3f, 11f)
            curveTo(3f, 15.42f, 7.03f, 19f, 12f, 19f)
            horizontalLineTo(13.5f)
            curveTo(14.33f, 19f, 15f, 19.67f, 15f, 20.5f)
            curveTo(15f, 20.89f, 15.15f, 21.25f, 15.41f, 21.52f)
            curveTo(15.68f, 21.79f, 16.05f, 21.95f, 16.5f, 21.95f)
            curveTo(19.54f, 21.95f, 21f, 18.88f, 21f, 13f)
            curveTo(21f, 7.48f, 16.97f, 3f, 12f, 3f)
            close()
            moveTo(7.5f, 11.5f)
            curveTo(6.67f, 11.5f, 6f, 10.83f, 6f, 10f)
            reflectiveCurveTo(6.67f, 8.5f, 7.5f, 8.5f)
            reflectiveCurveTo(9f, 9.17f, 9f, 10f)
            reflectiveCurveTo(8.33f, 11.5f, 7.5f, 11.5f)
            close()
            moveTo(10.5f, 7.5f)
            curveTo(9.67f, 7.5f, 9f, 6.83f, 9f, 6f)
            reflectiveCurveTo(9.67f, 4.5f, 10.5f, 4.5f)
            reflectiveCurveTo(12f, 5.17f, 12f, 6f)
            reflectiveCurveTo(11.33f, 7.5f, 10.5f, 7.5f)
            close()
            moveTo(15.5f, 7.5f)
            curveTo(14.67f, 7.5f, 14f, 6.83f, 14f, 6f)
            reflectiveCurveTo(14.67f, 4.5f, 15.5f, 4.5f)
            reflectiveCurveTo(17f, 5.17f, 17f, 6f)
            reflectiveCurveTo(16.33f, 7.5f, 15.5f, 7.5f)
            close()
            moveTo(17.5f, 11.5f)
            curveTo(16.67f, 11.5f, 16f, 10.83f, 16f, 10f)
            reflectiveCurveTo(16.67f, 8.5f, 17.5f, 8.5f)
            reflectiveCurveTo(19f, 9.17f, 19f, 10f)
            reflectiveCurveTo(18.33f, 11.5f, 17.5f, 11.5f)
            close()
        }
    }
}

private val LyricsIcon: ImageVector by lazy {
    vectorIcon("Lyrics") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            verticalLineTo(5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            reflectiveCurveTo(9f, 3.34f, 9f, 5f)
            verticalLineTo(11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            close()
            moveTo(17f, 11f)
            curveTo(17f, 13.76f, 14.76f, 16f, 12f, 16f)
            reflectiveCurveTo(7f, 13.76f, 7f, 11f)
            horizontalLineTo(5f)
            curveTo(5f, 14.53f, 7.61f, 17.43f, 11f, 17.92f)
            verticalLineTo(21f)
            horizontalLineTo(13f)
            verticalLineTo(17.92f)
            curveTo(16.39f, 17.43f, 19f, 14.53f, 19f, 11f)
            close()
        }
    }
}

private val InfoOutlineIcon: ImageVector by lazy {
    vectorIcon("InfoOutline") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(11f, 7f)
            horizontalLineTo(13f)
            verticalLineTo(9f)
            horizontalLineTo(11f)
            close()
            moveTo(11f, 11f)
            horizontalLineTo(13f)
            verticalLineTo(17f)
            horizontalLineTo(11f)
            close()
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveTo(6.48f, 22f, 12f, 22f)
            reflectiveCurveTo(22f, 17.52f, 22f, 12f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(12f, 20f)
            curveTo(7.59f, 20f, 4f, 16.41f, 4f, 12f)
            reflectiveCurveTo(7.59f, 4f, 12f, 4f)
            reflectiveCurveTo(20f, 7.59f, 20f, 12f)
            reflectiveCurveTo(16.41f, 20f, 12f, 20f)
            close()
        }
    }
}

private val ExternalLinkIcon: ImageVector by lazy {
    vectorIcon("ExternalLink") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(14f, 3f)
            verticalLineTo(5f)
            horizontalLineTo(17.59f)
            lineTo(7.76f, 14.83f)
            lineTo(9.17f, 16.24f)
            lineTo(19f, 6.41f)
            verticalLineTo(10f)
            horizontalLineTo(21f)
            verticalLineTo(3f)
            close()
            moveTo(19f, 19f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineTo(12f)
            verticalLineTo(3f)
            horizontalLineTo(5f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineTo(19f)
            curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
            horizontalLineTo(19f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
            verticalLineTo(12f)
            horizontalLineTo(19f)
            close()
        }
    }
}

private fun SettingsTabItem.icon(): ImageVector = when (this) {
    SettingsTabItem.General -> SettingsIcon
    SettingsTabItem.Appearance -> PaletteIcon
    SettingsTabItem.Playback -> PlayIcon
    SettingsTabItem.Lyrics -> LyricsIcon
    SettingsTabItem.About -> InfoOutlineIcon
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
                        imageVector = ChevronLeftIcon,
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
                            imageVector = tab.icon(),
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
                                subtitle = "Local playback mode — online lyrics providers are not enabled yet",
                                checked = false,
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
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SonoraSurface)
                                    .border(1.dp, SonoraBorder, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MusicNoteIcon,
                                    contentDescription = "Sonora",
                                    tint = SonoraTextPrimary,
                                    modifier = Modifier.size(28.dp),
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
            imageVector = ExternalLinkIcon,
            contentDescription = null,
            tint = SonoraTextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}
