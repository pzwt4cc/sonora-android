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


import io.github.pzwt4cc.sonora_android.i18n.Stage5Strings

@Composable
internal fun SettingsGeneralTabPage(
    settings: SonoraSettingsState,
    onSettingsChange: (SonoraSettingsState) -> Unit,
    trackCount: Int,
    dataDir: String,
    strings: AppStrings,
    s4: Stage4Strings,
    s5: Stage5Strings,
    providerSessions: Map<String, ProviderSessionSummary>,
    discoveredFolders: List<String>,
    onOpenServices: () -> Unit,
    onRescanLibrary: () -> Unit,
    onPickMusicFolder: () -> Unit,
    onOpenRadio: () -> Unit,
    onOpenLogs: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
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
                onAddFolder = { onPickMusicFolder() },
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

        item(key = "nav_pad") {
            Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}

@Composable
internal fun SettingsAppearanceTabPage(
    settings: SonoraSettingsState,
    onSettingsChange: (SonoraSettingsState) -> Unit,
    strings: AppStrings,
    eqStrings: EqStrings,
    s3: Stage3Strings,
    onOpenVariantPicker: (BundledThemeFamily) -> Unit,
    onOpenVisualizerPicker: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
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
                        onOpenVariantPicker(family)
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
            SettingsDivider()
            SettingsSwitchRow(
                title = s3.reduceAnimations,
                subtitle = s3.reduceAnimationsDetail,
                checked = settings.reduceAnimations,
                onCheckedChange = {
                    onSettingsChange(settings.copy(reduceAnimations = it))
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
                onClick = { onOpenVisualizerPicker() },
            )
            if (VisualizerStyleOption.fromId(settings.visualizerStyle) != VisualizerStyleOption.None) {
                val screenOptions = listOf(
                    "cover" to s3.visualizerCover,
                    "lyrics" to s3.visualizerLyrics,
                    "queue" to s3.visualizerQueue,
                )
                SettingsDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = s3.visualizerScreens,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        screenOptions.forEach { (id, label) ->
                            val enabled = id in settings.visualizerScreens
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (enabled) SonoraTableActive else SonoraSurface)
                                    .border(
                                        width = 1.dp,
                                        color = if (enabled) SonoraPrimary.copy(alpha = 0.55f) else SonoraBorder,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        val next = if (enabled) {
                                            settings.visualizerScreens - id
                                        } else {
                                            settings.visualizerScreens + id
                                        }
                                        onSettingsChange(settings.copy(visualizerScreens = next))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (enabled) SonoraTextPrimary else SonoraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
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

        item(key = "nav_pad") {
            Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}

@Composable
internal fun SettingsPlaybackTabPage(
    settings: SonoraSettingsState,
    onSettingsChange: (SonoraSettingsState) -> Unit,
    strings: AppStrings,
    eqStrings: EqStrings,
    s2: Stage2Strings,
    s5: Stage5Strings,
    eqEnabled: Boolean,
    cacheUsedBytes: Long?,
    downloadsUsedBytes: Long?,
    liveDownloadedCount: Int,
    liveActiveDownloadsCount: Int,
    onOpenEqualizer: () -> Unit,
    onOpenQualityPicker: () -> Unit,
    onOpenFormatPicker: () -> Unit,
    onOpenBitratePicker: () -> Unit,
    onBumpUsageRefresh: () -> Unit,
    onClearCache: () -> Unit,
    onOpenDownloadsManager: (() -> Unit)?,
    onConfirmRemoveDownloads: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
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
                    onClick = { onOpenQualityPicker() },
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
                    onClick = { onOpenFormatPicker() },
                )
                SettingsDivider()
                SettingsActionRow(
                    title = s2.streamBitrate,
                    subtitle = s2.streamBitrateDetail,
                    actionLabel = streamBitrateLabel(settings.subsonicBitrate, s2),
                    onClick = { onOpenBitratePicker() },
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
                    onBumpUsageRefresh()
                },
            )
            if (settings.keepTracks) {
                SettingsDivider()
                CacheSizeSliderRow(
                    title = s2.cacheSize,
                    subtitle = s2.cacheSizeDetail,
                    valueGb = settings.cacheGb,
                    formatValue = { gb -> s2.formatGb(gb.toString()) },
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
                onClick = onClearCache,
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
                onClick = { onConfirmRemoveDownloads() },
            )
            if (onOpenDownloadsManager != null) {
                SettingsDivider()
                SettingsActionRow(
                    title = s2.groupDownloads,
                    subtitle = if (liveActiveDownloadsCount > 0) {
                        "${s2.activeDownloadsTitle}: ${liveActiveDownloadsCount}"
                    } else {
                        "${liveDownloadedCount} · $downloadsUsedLabel"
                    },
                    actionLabel = s2.downloadsManageAction,
                    onClick = onOpenDownloadsManager,
                )
            }
        }
    }

        item(key = "nav_pad") {
            Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}

@Composable
internal fun SettingsLyricsTabPage(
    settings: SonoraSettingsState,
    onSettingsChange: (SonoraSettingsState) -> Unit,
    strings: AppStrings,
    s3: Stage3Strings,
    onOpenWritingSystems: () -> Unit,
    onOpenLyricsSources: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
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
                    SettingsSwitchRow(
                        title = s3.romanizedFirst,
                        subtitle = s3.romanizedFirstDetail,
                        checked = settings.romanizedFirst,
                        onCheckedChange = { on ->
                            onSettingsChange(settings.copy(romanizedFirst = on))
                        },
                    )
                    SettingsDivider()
                    val selectedScriptsSummary = RomanizationScriptOption.entries
                        .filter { it.id in settings.romanizationScripts }
                        .joinToString(", ") { it.label(s3) }
                        .ifEmpty { "—" }
                    SettingsActionRow(
                        title = s3.romanizationWritingSystems,
                        subtitle = selectedScriptsSummary,
                        actionLabel = s3.formatProvidersSelected(settings.romanizationScripts.size),
                        onClick = { onOpenWritingSystems() },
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
                    onClick = { onOpenLyricsSources() },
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
        item(key = "nav_pad") {
            Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}

@Composable
internal fun SettingsAboutTabPage(
    settings: SonoraSettingsState,
    onSettingsChange: (SonoraSettingsState) -> Unit,
    appVersion: String,
    updateStatus: AppUpdateStatus,
    strings: AppStrings,
    s5: Stage5Strings,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUpdateChannelPicker: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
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
                onClick = { onOpenUpdateChannelPicker() },
            )
        }

        }
        item(key = "project") {
        SettingsGroup(title = strings.projectGroup) {
            SettingsLinkRow(
                title = strings.sourceCodeTitle,
                subtitle = "github.com/sonorahq/sonora",
                onClick = { onOpenUrl(SOURCE_URL) },
            )
            SettingsDivider()
            SettingsLinkRow(
                title = strings.androidForkTitle,
                subtitle = "github.com/pzwt4cc/sonora-android",
                onClick = { onOpenUrl(FORK_URL) },
            )
            SettingsDivider()
            SettingsLinkRow(
                title = strings.licenseTitle,
                subtitle = "GNU General Public License v3.0 or later (GPL-3.0-or-later)",
                onClick = { onOpenUrl(LICENSE_URL) },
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
        item(key = "nav_pad") {
            Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}
