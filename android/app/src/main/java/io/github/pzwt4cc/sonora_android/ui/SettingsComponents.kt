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


@Composable
internal fun LanguageSelectorSection(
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

internal val SETTINGS_SHEET_CHROME_DP = 92.dp
internal val LocalSettingsSheetMaxHeight = compositionLocalOf<Dp> { 560.dp }

@Composable
internal fun rememberConsumeSheetScroll(): NestedScrollConnection = remember {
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
internal fun SettingsPickerSheet(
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
internal fun SettingsRadioIndicator(selected: Boolean) {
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
internal fun CacheSizeSliderRow(
    title: String,
    subtitle: String,
    valueGb: Int,
    formatValue: (Int) -> String,
    onValueChange: (Int) -> Unit,
) {
    var sliderValue by remember(valueGb) { mutableFloatStateOf(valueGb.toFloat()) }
    val displayGb = sliderValue.roundToInt().coerceIn(1, 64)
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
                text = formatValue(displayGb),
                style = TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = SonoraTextPrimary,
            )
        }
        SonoraSlider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = {
                onValueChange(sliderValue.roundToInt().coerceIn(1, 64))
            },
            valueRange = 1f..64f,
            defaultValue = 2f,
            activeTrackColor = SonoraProgressBar,
        )
    }
}

@Composable
internal fun RadioOptionSheet(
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

internal fun normalizeQualityId(raw: String?): String = when (raw) {
    "hi-res", "lossless", "high", "normal", "low" -> raw
    else -> "hi-res"
}

internal fun normalizeTranscodeFormat(raw: String?): String = when (raw) {
    "mp3", "opus", "aac" -> raw
    else -> ""
}

internal fun normalizeTranscodeBitrate(raw: Int): Int = when (raw) {
    0, 320, 256, 192, 160, 128, 96, 64 -> raw
    else -> 0
}

internal fun effectiveQualityId(id: String, provider: MusicProviderOption): String = when (provider) {
    MusicProviderOption.YouTubeMusic, MusicProviderOption.Spotify, MusicProviderOption.SoundCloud -> when (id) {
        "hi-res", "lossless", "high" -> "high"
        "normal" -> "normal"
        "low" -> "low"
        else -> "high"
    }
    else -> normalizeQualityId(id)
}

internal fun qualityOptionsFor(provider: MusicProviderOption, s2: Stage2Strings): List<Pair<String, String>> =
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

internal fun streamQualityLabel(id: String, provider: MusicProviderOption, s2: Stage2Strings): String =
    when (effectiveQualityId(id, provider)) {
        "hi-res" -> s2.qualityHiRes
        "lossless" -> s2.qualityLossless
        "high" -> s2.qualityHigh
        "normal" -> s2.qualityNormal
        else -> s2.qualityLow
    }

internal fun streamFormatLabel(format: String, s2: Stage2Strings): String = when (format) {
    "mp3" -> s2.formatMp3
    "opus" -> s2.formatOpus
    "aac" -> s2.formatAac
    else -> s2.formatOriginal
}

internal fun streamBitrateLabel(bitrate: Int, s2: Stage2Strings): String =
    if (bitrate <= 0) s2.bitrateUnlimited else s2.formatKbps(bitrate)


@Composable
internal fun SettingsEqualizerRow(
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
internal fun UpdateVersionRow(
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
internal fun SettingsLinkRow(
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


internal fun normalizeLyricsScale(raw: Float): Float {
    val clamped = if (raw.isFinite()) raw.coerceIn(MIN_LYRICS_SCALE, MAX_LYRICS_SCALE) else 1.0f
    return (clamped * 10f).roundToInt() / 10f
}

internal fun normalizeRomanizationScripts(raw: Set<String>?): Set<String> {
    if (raw == null) return DEFAULT_ROMANIZATION_SCRIPTS
    val allowed = RomanizationScriptOption.entries.mapTo(HashSet()) { it.id }
    return raw.filterTo(LinkedHashSet()) { it in allowed }
}

internal fun normalizeProviderOrder(raw: String?): List<String> {
    val parts = raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    return normalizeProviderOrder(parts)
}

internal fun normalizeProviderOrder(raw: List<String>): List<String> {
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

internal fun normalizeEnabledProviders(raw: Set<String>?): Set<String> {
    if (raw == null) return DEFAULT_LYRICS_PROVIDERS.toSet()
    return raw.filterTo(LinkedHashSet()) { it in DEFAULT_LYRICS_PROVIDERS }
}

@Composable
internal fun ThemeSelectorRow(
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
internal fun LyricsScaleStepperRow(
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
internal fun WritingSystemsSheet(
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
internal fun LyricsSourcesSheet(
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
internal fun MusicFoldersRow(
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
