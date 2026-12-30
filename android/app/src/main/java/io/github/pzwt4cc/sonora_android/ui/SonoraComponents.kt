package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.LocalTrack
import io.github.pzwt4cc.sonora_android.i18n.AppStrings
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage2StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.composed
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.ImageRequest
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import uniffi.sonora_ffi.ProviderSessionSummary
import uniffi.sonora_ffi.RemoteAlbum
import io.github.pzwt4cc.sonora_android.data.remoteAlbumPinKey
import io.github.pzwt4cc.sonora_android.data.remotePlaylistPinKey
import uniffi.sonora_ffi.RemoteArtist
import uniffi.sonora_ffi.RemotePlaylist
import uniffi.sonora_ffi.RemoteTrack
import uniffi.sonora_ffi.SonoraException

internal val SonoraBg: Color get() = SonoraThemeState.palette.background
internal val SonoraPopover: Color get() = SonoraThemeState.palette.popover
internal val SonoraSurface: Color get() = SonoraThemeState.palette.surface
internal val SonoraMuted: Color get() = SonoraThemeState.palette.muted
internal val SonoraBorder: Color get() = SonoraThemeState.palette.border
internal val SonoraPopupBorderColor: Color get() = SonoraTextMuted.copy(alpha = 0.30f)
internal val SonoraRowDivider: Color get() = SonoraThemeState.palette.rowDivider
internal val SonoraTextPrimary: Color get() = SonoraThemeState.palette.textPrimary
internal val SonoraTextSecondary: Color get() = SonoraThemeState.palette.textSecondary
internal val SonoraTextMuted: Color get() = SonoraThemeState.palette.textMuted
internal val SonoraPrimary: Color get() = SonoraThemeState.palette.primary
internal val SonoraOnPrimary: Color get() = SonoraThemeState.palette.onPrimary
internal val SonoraProgressBar: Color get() = SonoraThemeState.palette.progressBar
internal val SonoraTableActive: Color get() = SonoraThemeState.palette.tableActive
internal val SonoraDanger: Color get() = SonoraThemeState.palette.danger

internal val SonoraButtonShape = RoundedCornerShape(8.dp)

internal val FAVORITE_PROVIDERS = setOf("youtube", "deezer", "tidal", "soundcloud", "subsonic", "jellyfin", "plex")
internal val PLAYLIST_VISIBILITY_PROVIDERS = setOf("youtube", "tidal", "soundcloud", "subsonic", "jellyfin")
internal val SHARE_LINK_PROVIDERS = setOf("youtube", "deezer", "tidal", "soundcloud")
internal val UNIVERSAL_LINK_KINDS = setOf("track", "album", "artist")
internal fun isSystemRemotePlaylist(provider: String, id: String): Boolean =
    (provider == "youtube" && (id == "VLLM" || id == "LM" || id == "FEmusic_liked_videos")) ||
        (provider == "tidal" && id.startsWith("mix:"))
internal val LIBRARY_IS_FAVORITES_PROVIDERS = setOf("deezer", "tidal", "soundcloud")

internal fun favoriteTrackKey(provider: String, id: String): String = "$provider:$id"

internal data class RecentlyPlayedCardItem(
    val key: String,
    val id: String,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
)

private val URL_NOISE_REGEX = Regex("""\s*\(?(?:for url\s+)?https?://[^\s)]+\)?""")
private val HTTP_5XX_REGEX = Regex("""\b50[0-9]\b|\b51[0-1]\b""")

private fun sanitizeErrorMessage(raw: String, strings: AppStrings): String {
    val s5 = stage5StringsFor(strings.localeTag)
    val lower = raw.lowercase()
    return when {
        "timed out" in lower || "timeout" in lower -> s5.errorTimeout
        "429" in lower || "too many requests" in lower || "rate limit" in lower -> s5.errorRateLimited
        "400" in lower || "bad request" in lower || "invalid_argument" in lower || "rejected this request" in lower -> s5.errorBadRequest
        HTTP_5XX_REGEX.containsMatchIn(lower) || "unavailable" in lower -> s5.errorServerUnavailable
        "cannot reach" in lower || "connection" in lower || "dns" in lower ||
            "failed to lookup" in lower || "network" in lower || "socket" in lower ||
            "eof" in lower || "broken pipe" in lower || "reset by peer" in lower ||
            "error sending request" in lower -> s5.errorConnection
        else -> raw.replace(URL_NOISE_REGEX, "").trim().ifBlank { s5.errorConnection }
    }
}

internal fun formatSonoraError(err: Throwable, strings: AppStrings): String = when (err) {
    is SonoraException.AuthExpired -> strings.remoteAuthExpired
    is SonoraException.Network -> sanitizeErrorMessage(err.reason, strings)
    is SonoraException.Parse -> sanitizeErrorMessage(err.reason, strings)
    is SonoraException.NotSignedIn -> strings.providerSignedOutStatus
    is SonoraException.UnsupportedProvider -> err.provider
    else -> sanitizeErrorMessage(err.message ?: err.javaClass.simpleName, strings)
}

internal fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
internal fun RecentlyPlayedSection(
    items: List<RecentlyPlayedCardItem>,
    nowPlayingId: String?,
    onItemClick: (Int) -> Unit,
    showBottomDivider: Boolean = true,
    onViewAllClick: (() -> Unit)? = null,
    topPadding: Dp = 12.dp,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = strings.recentlyPlayedTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onViewAllClick != null) {
                Text(
                    text = s4.showAllAction,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onViewAllClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                val isCurrent = nowPlayingId == item.id
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onItemClick(index) },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (isCurrent) 1.5.dp else 1.dp,
                                color = if (isCurrent) SonoraPrimary else SonoraBorder,
                                shape = RoundedCornerShape(8.dp),
                            ),
                    ) {
                        AlbumArt(
                            uri = item.artworkUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 8.dp,
                            iconSize = 24.dp,
                            isActive = isCurrent,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = item.title,
                            fontSize = 12.sp,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isCurrent) SonoraPrimary else SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.artist,
                            fontSize = 11.sp,
                            color = SonoraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (showBottomDivider) {
            HorizontalDivider(
                color = SonoraRowDivider,
                thickness = 0.5.dp,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@Composable
internal fun LibraryTopBar(
    searchQuery: String,
    searchExpanded: Boolean,
    onExpandSearch: () -> Unit,
    onCollapseSearch: () -> Unit,
    onHideSearchInput: (() -> Unit)? = null,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: ((String) -> Unit)? = null,
    searchPlaceholder: String,
    isRefreshing: Boolean,
    hasUpdateAvailable: Boolean = false,
    activeDownloadCount: Int = 0,
    hasSignedInAccount: Boolean = false,
    onAccountClick: (() -> Unit)? = null,
    onDownloadsClick: (() -> Unit)? = null,
    onRefreshClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val refreshRotation = remember { Animatable(0f) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            while (isActive) {
                refreshRotation.animateTo(
                    targetValue = refreshRotation.value + 360f,
                    animationSpec = tween(durationMillis = 850, easing = LinearEasing),
                )
            }
        } else {
            refreshRotation.snapTo(0f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (onAccountClick != null) {
                IconButton(
                    onClick = onAccountClick,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_account),
                        contentDescription = s4.accountTitle,
                        tint = if (hasSignedInAccount) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(36.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (activeDownloadCount > 0 && onDownloadsClick != null) {
                    IconButton(
                        onClick = onDownloadsClick,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_download),
                                contentDescription = null,
                                tint = SonoraProgressBar,
                                modifier = Modifier.size(19.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SonoraProgressBar),
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        if (!searchExpanded) {
                            onExpandSearch()
                        } else if (searchQuery.isEmpty()) {
                            onCollapseSearch()
                        } else {
                            onHideSearchInput?.invoke()
                        }
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_search),
                        contentDescription = strings.searchAction,
                        tint = if (searchExpanded) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_refresh),
                        contentDescription = strings.refreshAction,
                        tint = if (isRefreshing) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier
                            .size(19.dp)
                            .rotate(refreshRotation.value),
                    )
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_settings),
                            contentDescription = strings.settingsTitle,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        if (hasUpdateAvailable) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SonoraPrimary),
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = searchExpanded,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            ) + fadeIn(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            ) + fadeOut(animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)),
        ) {
            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            val density = LocalDensity.current
            val imeBottom = WindowInsets.ime.getBottom(density)
            var imeWasVisible by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                delay(120L)
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            LaunchedEffect(imeBottom) {
                if (imeBottom > 0) {
                    imeWasVisible = true
                } else if (imeWasVisible) {
                    imeWasVisible = false
                    focusManager.clearFocus()
                    onHideSearchInput?.invoke()
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                shape = RoundedCornerShape(6.dp),
                color = SonoraPopover,
                border = BorderStroke(1.dp, SonoraBorder),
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
                        modifier = Modifier.size(16.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = searchPlaceholder,
                                fontSize = 13.sp,
                                color = SonoraTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = SonoraTextPrimary,
                                fontSize = 13.sp,
                            ),
                            cursorBrush = SolidColor(SonoraTextPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    onSearchSubmit?.invoke(searchQuery)
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            onCollapseSearch()
                        },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_close),
                            contentDescription = strings.clearSearch,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

    }
}

internal enum class RemoteSearchTab {
    Tracks,
    Albums,
    Artists,
    Playlists,
}

internal fun RemoteSearchTab.title(strings: AppStrings): String = when (this) {
    RemoteSearchTab.Tracks -> strings.libraryTabTracks
    RemoteSearchTab.Albums -> strings.libraryTabAlbums
    RemoteSearchTab.Artists -> strings.libraryTabArtists
    RemoteSearchTab.Playlists -> strings.libraryTabPlaylists
}

@DrawableRes
internal fun RemoteSearchTab.iconRes(): Int = when (this) {
    RemoteSearchTab.Tracks -> R.drawable.ic_sonora_music_note
    RemoteSearchTab.Albums -> R.drawable.ic_sonora_albums
    RemoteSearchTab.Artists -> R.drawable.ic_sonora_artists
    RemoteSearchTab.Playlists -> R.drawable.ic_sonora_playlists
}

internal val SonoraTabSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

internal class SmoothPagerTabSync(
    val progressProvider: () -> Float,
    val contentModifier: Modifier,
)

@Composable
internal fun rememberSmoothPagerTabSync(
    pagerState: PagerState,
    selectedIndex: Int,
    attached: Boolean,
    onSettledIndex: (Int) -> Unit,
    adjacentAnimationSpec: AnimationSpec<Float> = SonoraTabSpring,
    farJumpDurationMillis: Int = 240,
): SmoothPagerTabSync {
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val farSlidePx = remember(density) { with(density) { 20.dp.toPx() } }
    var wasAttached by remember { mutableStateOf(attached) }
    var programmaticTarget by remember { mutableStateOf<Int?>(null) }
    var isSnappingFarPage by remember { mutableStateOf(false) }
    var overrideProgress by remember { mutableStateOf<Float?>(null) }
    val contentAlpha = remember { Animatable(1f) }
    val contentOffsetX = remember { Animatable(0f) }

    val currentAttached by rememberUpdatedState(attached)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSettledIndex by rememberUpdatedState(onSettledIndex)

    LaunchedEffect(selectedIndex, attached) {
        val justAttached = attached && !wasAttached
        wasAttached = attached
        if (!attached) {
            overrideProgress = null
            contentAlpha.snapTo(1f)
            contentOffsetX.snapTo(0f)
            return@LaunchedEffect
        }
        if (justAttached) {
            overrideProgress = null
            contentAlpha.snapTo(1f)
            contentOffsetX.snapTo(0f)
            if (pagerState.currentPage != selectedIndex) {
                programmaticTarget = selectedIndex
                try {
                    pagerState.scrollToPage(selectedIndex)
                } finally {
                    programmaticTarget = null
                }
            }
            return@LaunchedEffect
        }
        val currentPage = pagerState.currentPage
        if (pagerState.targetPage == selectedIndex && overrideProgress == null) {
            return@LaunchedEffect
        }
        val distance = abs(selectedIndex - currentPage)
        programmaticTarget = selectedIndex
        try {
            if (distance <= 1) {
                overrideProgress = null
                contentAlpha.snapTo(1f)
                contentOffsetX.snapTo(0f)
                pagerState.animateScrollToPage(
                    page = selectedIndex,
                    animationSpec = adjacentAnimationSpec,
                )
            } else {
                val fromPos = overrideProgress
                    ?: (currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (pagerState.pageCount - 1).coerceAtLeast(0).toFloat())
                val dir = (if (selectedIndex > currentPage) 1f else -1f) * if (isRtl) -1f else 1f
                val indicatorAnim = Animatable(fromPos)
                overrideProgress = fromPos
                contentAlpha.snapTo(0f)
                isSnappingFarPage = true
                try {
                    pagerState.scrollToPage(selectedIndex)
                } finally {
                    isSnappingFarPage = false
                }
                contentOffsetX.snapTo(dir * farSlidePx)
                coroutineScope {
                    launch {
                        indicatorAnim.animateTo(
                            targetValue = selectedIndex.toFloat(),
                            animationSpec = tween(
                                durationMillis = farJumpDurationMillis,
                                easing = FastOutSlowInEasing,
                            ),
                        ) {
                            overrideProgress = value
                        }
                    }
                    launch {
                        contentAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 190,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    }
                    launch {
                        contentOffsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = 220,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    }
                }
                overrideProgress = null
            }
        } finally {
            isSnappingFarPage = false
            programmaticTarget = null
            if (!currentAttached) {
                overrideProgress = null
                contentAlpha.snapTo(1f)
                contentOffsetX.snapTo(0f)
            }
        }
    }

    LaunchedEffect(pagerState, attached) {
        if (!attached) return@LaunchedEffect
        snapshotFlow {
            if (pagerState.isScrollInProgress) null else pagerState.settledPage
        }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                if (settled != null &&
                    programmaticTarget == null &&
                    settled != currentSelectedIndex
                ) {
                    currentOnSettledIndex(settled)
                }
            }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling && !isSnappingFarPage && overrideProgress != null) {
                    overrideProgress = null
                    contentAlpha.snapTo(1f)
                    contentOffsetX.snapTo(0f)
                }
            }
    }

    val progressProvider = remember(pagerState) {
        {
            overrideProgress ?: (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        }
    }
    val contentModifier = Modifier.graphicsLayer {
        alpha = contentAlpha.value
        translationX = contentOffsetX.value
    }
    return SmoothPagerTabSync(
        progressProvider = progressProvider,
        contentModifier = contentModifier,
    )
}

internal fun Modifier.slidingTabIndicator(
    tabCount: Int,
    progressProvider: () -> Float,
    color: Color = SonoraPrimary,
    spacing: Dp = 4.dp,
    cornerRadius: Dp = 6.dp,
): Modifier = drawBehind {
    if (tabCount <= 0) return@drawBehind
    val spacingPx = spacing.toPx()
    val slotWidth = ((size.width - spacingPx * (tabCount - 1)) / tabCount).coerceAtLeast(0f)
    val p = progressProvider().coerceIn(0f, (tabCount - 1).toFloat())
    val offsetX = p * (slotWidth + spacingPx)
    val x = if (layoutDirection == LayoutDirection.Rtl) {
        size.width - slotWidth - offsetX
    } else {
        offsetX
    }
    drawRoundRect(
        color = color,
        topLeft = Offset(x, 0f),
        size = Size(slotWidth, size.height),
        cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
    )
}

@Composable
private fun RemoteSearchFilterStrip(
    selectedTab: RemoteSearchTab,
    onSelectTab: (RemoteSearchTab) -> Unit,
    modifier: Modifier = Modifier,
    pageProgressProvider: (() -> Float)? = null,
) {
    val strings = LocalAppStrings.current
    val fallbackIndexState = animateFloatAsState(
        targetValue = selectedTab.ordinal.toFloat(),
        animationSpec = SonoraTabSpring,
        label = "remote_search_tab_indicator",
    )
    val latestPageProvider by rememberUpdatedState(pageProgressProvider)
    val currentProgress: () -> Float = remember {
        { latestPageProvider?.invoke() ?: fallbackIndexState.value }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(8.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .slidingTabIndicator(
                    tabCount = RemoteSearchTab.entries.size,
                    progressProvider = { currentProgress() },
                ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RemoteSearchTab.entries.forEach { tab ->
                val activeFraction by remember(tab.ordinal) {
                    derivedStateOf {
                        (1f - abs(currentProgress() - tab.ordinal.toFloat())).coerceIn(0f, 1f)
                    }
                }
                val itemColor = lerp(SonoraTextSecondary, SonoraOnPrimary, activeFraction)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes()),
                            contentDescription = null,
                            tint = itemColor,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = tab.title(strings),
                            fontSize = 11.sp,
                            fontWeight = if (activeFraction >= 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                            color = itemColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RemoteLibraryContent(
    tracks: List<RemoteTrack>,
    albums: List<RemoteAlbum> = emptyList(),
    artists: List<RemoteArtist> = emptyList(),
    playlists: List<RemotePlaylist> = emptyList(),
    pinnedPlaylistKeys: Set<String> = emptySet(),
    pinnedAlbumKeys: Set<String> = emptySet(),
    downloadedKeys: Set<String> = emptySet(),
    downloadingKeys: Set<String> = emptySet(),
    favoriteKeys: Set<String> = emptySet(),
    onToggleFavoriteTrack: ((RemoteTrack) -> Unit)? = null,
    selectedSearchTab: RemoteSearchTab = RemoteSearchTab.Tracks,
    onSelectSearchTab: (RemoteSearchTab) -> Unit = {},
    recentItems: List<RecentlyPlayedCardItem>,
    isLoading: Boolean,
    isSearchActive: Boolean,
    errorMessage: String?,
    emptyMessage: String? = null,
    nowPlayingId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    showTrackNumbers: Boolean,
    compactRows: Boolean,
    showCovers: Boolean,
    bottomPadding: Dp,
    onRetry: () -> Unit,
    onRecentTrackClick: (Int) -> Unit,
    onViewAllHistory: (() -> Unit)? = null,
    remoteSortBar: (@Composable () -> Unit)? = null,
    onTrackClick: (Int) -> Unit,
    onAlbumClick: (RemoteAlbum) -> Unit = {},
    onTogglePinAlbum: (RemoteAlbum) -> Unit = {},
    onArtistClick: (RemoteArtist) -> Unit = {},
    onPlaylistClick: (RemotePlaylist) -> Unit = {},
    onTogglePinPlaylist: (RemotePlaylist) -> Unit = {},
    onTrackMenuClick: ((RemoteTrack) -> Unit)? = null,
    selectedTrackKeys: Set<String> = emptySet(),
    onToggleSelectTrack: ((RemoteTrack) -> Unit)? = null,
    topPadding: Dp = 0.dp,
    headerTranslationY: (() -> Float)? = null,
    onHeaderSwipeProgress: ((Float?) -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    var filterBarHeightPx by remember { mutableFloatStateOf(with(density) { 52.dp.toPx() }) }
    val contentTopPadding = if (isSearchActive) {
        topPadding + with(density) { filterBarHeightPx.toDp() }
    } else {
        topPadding
    }
    val allEmpty = tracks.isEmpty() && (!isSearchActive || (albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()))
    val pagerAttached = isSearchActive && !(isLoading && allEmpty) && !(errorMessage != null && allEmpty)
    val pagerState = rememberPagerState(
        initialPage = selectedSearchTab.ordinal,
        pageCount = { RemoteSearchTab.entries.size },
    )
    val pagerSync = rememberSmoothPagerTabSync(
        pagerState = pagerState,
        selectedIndex = selectedSearchTab.ordinal,
        attached = pagerAttached,
        onSettledIndex = { idx ->
            RemoteSearchTab.entries.getOrNull(idx)?.let(onSelectSearchTab)
        },
    )
    LaunchedEffect(pagerState, pagerAttached, onHeaderSwipeProgress) {
        if (!pagerAttached || onHeaderSwipeProgress == null) return@LaunchedEffect
        var startPage: Float? = null
        snapshotFlow {
            Triple(
                pagerState.isScrollInProgress,
                pagerState.currentPage,
                pagerState.currentPageOffsetFraction,
            )
        }.collect { (scrolling, page, fraction) ->
            if (!scrolling) {
                startPage = null
                onHeaderSwipeProgress(null)
                return@collect
            }
            val pos = page + fraction
            val origin = startPage ?: pos.also { startPage = it }
            onHeaderSwipeProgress(abs(pos - origin).coerceIn(0f, 1f))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isSearchActive && isLoading && !allEmpty) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = topPadding)
                        .height(2.dp),
                    color = SonoraPrimary,
                    trackColor = Color.Transparent,
                )
            }

            when {
                isLoading && allEmpty -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = contentTopPadding, bottom = bottomPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = SonoraPrimary,
                            )
                            Text(
                                text = if (isSearchActive) strings.remoteSearching else strings.remoteLoading,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonoraTextSecondary,
                            )
                        }
                    }
                }

                errorMessage != null && allEmpty -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                            .padding(top = contentTopPadding, bottom = bottomPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonoraTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                            OutlinedButton(
                                shape = SonoraButtonShape,
                                onClick = onRetry,
                                border = BorderStroke(1.dp, SonoraBorder),
                            ) {
                                Text(strings.retryAction, color = SonoraTextPrimary)
                            }
                        }
                    }
                }

                isSearchActive -> {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(pagerSync.contentModifier),
                    ) { page ->
                        when (RemoteSearchTab.entries[page]) {
                            RemoteSearchTab.Tracks -> {
                                if (tracks.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = contentTopPadding, bottom = bottomPadding),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = strings.remoteNoSearchResults,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SonoraTextSecondary,
                                        )
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(top = contentTopPadding, bottom = bottomPadding),
                                    ) {
                                    itemsIndexed(
                                        tracks,
                                        key = { index, track -> "${track.provider}:${track.id}:$index" },
                                    ) { index, track ->
                                        val isCurrent = nowPlayingId == track.id
                                        val trackKey = "${track.provider}:${track.id}"
                                        RemoteTrackRow(
                                            index = index + 1,
                                            track = track,
                                            showIndex = showTrackNumbers,
                                            compact = compactRows,
                                            showCover = showCovers,
                                            isCurrent = isCurrent,
                                            isPlaying = isCurrent && isPlaying,
                                            isResolving = resolvingTrackId == track.id,
                                            isDownloaded = trackKey in downloadedKeys,
                                            isDownloading = trackKey in downloadingKeys,
                                            isFavorite = trackKey in favoriteKeys,
                                            selected = trackKey in selectedTrackKeys,
                                            onClick = {
                                                if (selectedTrackKeys.isNotEmpty() && onToggleSelectTrack != null) {
                                                    onToggleSelectTrack(track)
                                                } else {
                                                    onTrackClick(index)
                                                }
                                            },
                                            onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                                            onToggleFavorite = if (onToggleFavoriteTrack != null && track.provider in FAVORITE_PROVIDERS) {
                                                { onToggleFavoriteTrack(track) }
                                            } else {
                                                null
                                            },
                                            onMenuClick = onTrackMenuClick?.let { handler -> { handler(track) } },
                                        )
                                        if (index < tracks.lastIndex) {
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

                        RemoteSearchTab.Albums -> {
                            if (albums.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = contentTopPadding, bottom = bottomPadding),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = strings.noAlbumsFound,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SonoraTextSecondary,
                                    )
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 14.dp,
                                        end = 14.dp,
                                        top = contentTopPadding + 14.dp,
                                        bottom = bottomPadding,
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    items(albums, key = { "${it.provider}:${it.id}" }) { album ->
                                        RemoteAlbumGridCard(
                                            album = album,
                                            isPinned = remoteAlbumPinKey(album) in pinnedAlbumKeys,
                                            onClick = { onAlbumClick(album) },
                                            onTogglePin = { onTogglePinAlbum(album) },
                                        )
                                    }
                                }
                            }
                        }

                        RemoteSearchTab.Artists -> {
                            if (artists.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = contentTopPadding, bottom = bottomPadding),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = strings.noArtistsFound,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SonoraTextSecondary,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = contentTopPadding, bottom = bottomPadding),
                                ) {
                                    itemsIndexed(
                                        artists,
                                        key = { _, artist -> "${artist.provider}:${artist.id}" },
                                    ) { index, artist ->
                                        RemoteArtistRow(
                                            artist = artist,
                                            onClick = { onArtistClick(artist) },
                                        )
                                        if (index < artists.lastIndex) {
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
                    
                        RemoteSearchTab.Playlists -> {
                            if (playlists.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = contentTopPadding, bottom = bottomPadding),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = strings.remoteNoSearchResults,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SonoraTextSecondary,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = contentTopPadding, bottom = bottomPadding),
                                ) {
                                    itemsIndexed(
                                        playlists,
                                        key = { _, playlist -> "${playlist.provider}:${playlist.id}" },
                                    ) { index, playlist ->
                                        RemotePlaylistRow(
                                            playlist = playlist,
                                            isPinned = remotePlaylistPinKey(playlist) in pinnedPlaylistKeys,
                                            onClick = { onPlaylistClick(playlist) },
                                            onTogglePin = { onTogglePinPlaylist(playlist) },
                                        )
                                        if (index < playlists.lastIndex) {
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
                    }
                }
            }

            tracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadding, bottom = bottomPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = emptyMessage ?: strings.remoteEmptyLibrary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonoraTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = if (isLoading && !allEmpty) 0.dp else topPadding, bottom = bottomPadding),
                ) {
                    if (recentItems.isNotEmpty()) {
                        item(key = "recently_played") {
                            RecentlyPlayedSection(
                                items = recentItems,
                                nowPlayingId = nowPlayingId,
                                onItemClick = onRecentTrackClick,
                                onViewAllClick = onViewAllHistory,
                            )
                        }
                    }
                    if (remoteSortBar != null) {
                        item(key = "remote_sort_bar") {
                            remoteSortBar()
                        }
                    }
                    itemsIndexed(
                        tracks,
                        key = { index, track -> "${track.provider}:${track.id}:$index" },
                    ) { index, track ->
                        val isCurrent = nowPlayingId == track.id
                        val trackKey = "${track.provider}:${track.id}"
                        RemoteTrackRow(
                            index = index + 1,
                            track = track,
                            showIndex = showTrackNumbers,
                            compact = compactRows,
                            showCover = showCovers,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isResolving = resolvingTrackId == track.id,
                            isDownloaded = trackKey in downloadedKeys,
                            isDownloading = trackKey in downloadingKeys,
                            isFavorite = trackKey in favoriteKeys,
                            selected = trackKey in selectedTrackKeys,
                            onClick = {
                                if (selectedTrackKeys.isNotEmpty() && onToggleSelectTrack != null) {
                                    onToggleSelectTrack(track)
                                } else {
                                    onTrackClick(index)
                                }
                            },
                            onLongClick = onToggleSelectTrack?.let { fn -> { fn(track) } },
                            onToggleFavorite = if (onToggleFavoriteTrack != null && track.provider in FAVORITE_PROVIDERS) {
                                { onToggleFavoriteTrack(track) }
                            } else {
                                null
                            },
                            onMenuClick = onTrackMenuClick?.let { handler -> { handler(track) } },
                        )
                        if (index < tracks.lastIndex) {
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
        }

        if (isSearchActive) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = headerTranslationY?.invoke() ?: 0f
                    }
                    .background(SonoraBg)
                    .padding(top = topPadding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { if (it.height > 0) filterBarHeightPx = it.height.toFloat() },
                ) {
                    RemoteSearchFilterStrip(
                        selectedTab = selectedSearchTab,
                        onSelectTab = onSelectSearchTab,
                        pageProgressProvider = if (pagerAttached) pagerSync.progressProvider else null,
                    )
                    HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)
                }
                if (isLoading && !allEmpty) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = SonoraPrimary,
                        trackColor = Color.Transparent,
                    )
                }
            }
        }
    }
}

@Composable
internal fun RemoteAlbumGridCard(
    album: RemoteAlbum,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val artworkUri = remember(album.artworkUrl) {
        album.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }
    val meta = buildString {
        if (album.artist.isNotBlank()) append(album.artist)
        album.year?.let { y ->
            if (isNotEmpty()) append(" · ")
            append(y)
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp)),
        ) {
            AlbumArt(
                uri = artworkUri,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 8.dp,
                iconSize = 36.dp,
                isActive = false,
            )
            if (onTogglePin != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(SonoraBg.copy(alpha = if (isPinned) 0.85f else 0.65f))
                        .border(1.dp, SonoraBorder, CircleShape)
                        .clickable(onClick = onTogglePin),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_pin),
                        contentDescription = if (isPinned) strings.unpinAction else strings.pinAction,
                        tint = if (isPinned) SonoraTextPrimary else SonoraTextMuted,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = album.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun RemoteArtistRow(
    artist: RemoteArtist,
    onClick: () -> Unit,
) {
    val artworkUri = remember(artist.artworkUrl) {
        artist.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteArtistAvatar(
            name = artist.name,
            artworkUri = artworkUri,
            size = 42.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = artist.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (artist.subtitle.isNotBlank()) {
                Text(
                    text = artist.subtitle,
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
            tint = SonoraTextMuted,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
internal fun RemotePlaylistRow(
    playlist: RemotePlaylist,
    isPinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val artworkUri = remember(playlist.artworkUrl) {
        playlist.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }
    val meta = buildString {
        if (playlist.subtitle.isNotBlank()) append(playlist.subtitle)
        if (playlist.trackCount > 0u) {
            if (isNotEmpty()) append(" · ")
            append(strings.formatTracksCount(playlist.trackCount.toInt()))
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(
            uri = artworkUri,
            modifier = Modifier.size(44.dp),
            cornerRadius = 6.dp,
            iconSize = 20.dp,
            isActive = false,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = playlist.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(
            onClick = onTogglePin,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sonora_pin),
                contentDescription = if (isPinned) strings.unpinAction else strings.pinAction,
                tint = if (isPinned) SonoraTextPrimary else SonoraTextMuted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun RemoteArtistAvatar(
    name: String,
    artworkUri: Uri?,
    size: Dp,
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(SonoraSurface)
            .border(1.dp, SonoraBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
            fontSize = (size.value * 0.36f).sp,
            fontWeight = FontWeight.SemiBold,
            color = SonoraTextPrimary,
        )
        if (artworkUri != null) {
            val sizePx = with(LocalDensity.current) { size.roundToPx().coerceIn(96, 512) }
            val request = remember(context, artworkUri, sizePx) {
                ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(sizePx)
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExplicitBadge(
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(3.dp))
            .background(SonoraMuted),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sonora_explicit),
            contentDescription = "Explicit",
            tint = SonoraTextMuted,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
internal fun RemoteTrackRow(
    index: Int,
    track: RemoteTrack,
    showIndex: Boolean,
    compact: Boolean,
    showCover: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    isFavorite: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
) {
    val verticalPad = if (compact) 6.dp else 9.dp
    val coverSize = if (compact) 32.dp else 40.dp
    val titleSize = if (compact) 13.sp else 14.sp
    val subtitleSize = if (compact) 11.sp else 12.sp
    val subtitle = if (track.album.isNotBlank()) "${track.artist} · ${track.album}" else track.artist
    val durationMs = track.durationMs.toLong()
    val artworkUri = remember(track.artworkUrl) {
        track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when {
                    selected -> SonoraPrimary.copy(alpha = 0.16f)
                    isCurrent -> SonoraTableActive
                    else -> Color.Transparent
                },
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(start = if (showIndex) 6.dp else 14.dp, end = 14.dp, top = verticalPad, bottom = verticalPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showIndex) {
            Box(
                modifier = Modifier.width(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    selected -> SelectionCheckBadge()
                    isCurrent && isPlaying -> Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(SonoraPrimary),
                    )
                    else -> Text(
                        text = "$index",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (isCurrent) SonoraPrimary else SonoraTextMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
        } else if (isCurrent && isPlaying) {
            Box(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(SonoraPrimary),
            )
        }

        if (showCover) {
            val artCorner = if (compact) 5.dp else 6.dp
            Box(
                modifier = Modifier.size(coverSize),
                contentAlignment = Alignment.Center,
            ) {
                AlbumArt(
                    uri = artworkUri,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = artCorner,
                    iconSize = if (compact) 15.dp else 18.dp,
                    isActive = isCurrent,
                )
                if (selected && !showIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(artCorner))
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        SelectionCheckBadge()
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = track.title,
                    fontSize = titleSize,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.explicit) {
                    ExplicitBadge(size = if (compact) 13.dp else 15.dp)
                }
            }
            Text(
                text = subtitle,
                fontSize = subtitleSize,
                color = SonoraTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isDownloading && !isResolving) {
            Spacer(modifier = Modifier.width(10.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.5.dp,
                color = SonoraTextSecondary,
            )
        } else if (isDownloaded && !isResolving) {
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                painter = painterResource(R.drawable.ic_sonora_check),
                contentDescription = null,
                tint = SonoraTextSecondary,
                modifier = Modifier.size(13.dp),
            )
        }

        if (isResolving) {
            Spacer(modifier = Modifier.width(12.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.5.dp,
                color = SonoraPrimary,
            )
        } else if (durationMs > 0L) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = formatDuration(durationMs),
                style = TextStyle(
                    fontSize = 12.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = if (isCurrent) SonoraPrimary else SonoraTextMuted,
            )
        }

        if (onToggleFavorite != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                    ),
                    contentDescription = if (isFavorite) {
                        LocalAppStrings.current.removeFromFavoritesAction
                    } else {
                        LocalAppStrings.current.addToFavoritesAction
                    },
                    tint = if (isFavorite) SonoraPrimary else SonoraTextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (onMenuClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(30.dp),
            ) {
                if (selected && !showIndex && !showCover) {
                    SelectionCheckBadge()
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_ellipsis),
                        contentDescription = LocalAppStrings.current.trackActionsTitle,
                        tint = SonoraTextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else if (selected && !showIndex && !showCover) {
            Spacer(modifier = Modifier.width(8.dp))
            SelectionCheckBadge()
        }
    }
}

@Composable
private fun SelectionCheckBadge() {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(SonoraPrimary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sonora_check),
            contentDescription = null,
            tint = SonoraOnPrimary,
            modifier = Modifier.size(12.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TrackRow(
    index: Int,
    track: LocalTrack,
    showIndex: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
    showCover: Boolean = true,
    subtitle: String = track.artist,
    @DrawableRes trailingIconRes: Int = R.drawable.ic_sonora_ellipsis,
    trailingContentDescription: String = LocalAppStrings.current.addToPlaylistTitle,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
) {
    val verticalPad = if (compact) 6.dp else 9.dp
    val coverSize = if (compact) 32.dp else 40.dp
    val titleSize = if (compact) 13.sp else 14.sp
    val subtitleSize = if (compact) 11.sp else 12.sp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when {
                    selected -> SonoraPrimary.copy(alpha = 0.16f)
                    isCurrent -> SonoraTableActive
                    else -> Color.Transparent
                },
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(start = if (showIndex) 6.dp else 14.dp, end = 14.dp, top = verticalPad, bottom = verticalPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showIndex) {
            Box(
                modifier = Modifier.width(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    selected -> SelectionCheckBadge()
                    isCurrent && isPlaying -> Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(SonoraPrimary),
                    )
                    else -> Text(
                        text = "$index",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (isCurrent) SonoraPrimary else SonoraTextMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
        } else if (isCurrent && isPlaying) {
            Box(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(SonoraPrimary),
            )
        }

        if (showCover) {
            val artCorner = if (compact) 5.dp else 6.dp
            Box(
                modifier = Modifier.size(coverSize),
                contentAlignment = Alignment.Center,
            ) {
                AlbumArt(
                    uri = track.albumArtUri,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = artCorner,
                    iconSize = if (compact) 15.dp else 18.dp,
                    isActive = isCurrent,
                )
                if (selected && !showIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(artCorner))
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        SelectionCheckBadge()
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp),
        ) {
            Text(
                text = track.title,
                fontSize = titleSize,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = subtitleSize,
                color = SonoraTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = formatDuration(track.durationMs),
            style = TextStyle(
                fontSize = 12.sp,
                fontFeatureSettings = "tnum",
            ),
            color = if (isCurrent) SonoraPrimary else SonoraTextMuted,
        )

        if (onMenuClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(30.dp),
            ) {
                if (selected && !showIndex && !showCover) {
                    SelectionCheckBadge()
                } else {
                    Icon(
                        painter = painterResource(trailingIconRes),
                        contentDescription = trailingContentDescription,
                        tint = SonoraTextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else if (selected && !showIndex && !showCover) {
            Spacer(modifier = Modifier.width(8.dp))
            SelectionCheckBadge()
        }
    }
}

@Composable
internal fun MiniPlayer(
    state: NowPlayingState,
    isPlaying: Boolean,
    progressProvider: () -> Float,
    progressBarVisible: Boolean = true,
    artworkAlphaProvider: () -> Float = { 1f },
    onArtworkBoundsChanged: ((Rect) -> Unit)? = null,
    onContainerBoundsChanged: ((Rect) -> Unit)? = null,
    isIsland: Boolean = false,
    bottomNavInset: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenNowPlaying: () -> Unit,
    onDismiss: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    canSkipNext: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissDistancePx = with(density) { 40.dp.toPx() }
    val snapBackAnim = remember(state.mediaId) { Animatable(0f) }
    var isDragging by remember(state.mediaId) { mutableStateOf(false) }
    var dragOffsetY by remember(state.mediaId) { mutableFloatStateOf(0f) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOffsetY = if (isDragging) dragOffsetY else snapBackAnim.value

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(state.mediaId) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val touchSlop = viewConfiguration.touchSlop
                    val velocityTracker = VelocityTracker()
                    var accumX = 0f
                    var accumY = 0f
                    var dragging = false
                    var totalDrag = 0f
                    var finishedNormally = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            if (dragging) {
                                change.consume()
                            }
                            finishedNormally = true
                            break
                        }
                        val delta = change.position - change.previousPosition
                        if (!dragging) {
                            accumX += delta.x
                            accumY += delta.y
                            if (accumY > touchSlop && abs(accumY) > abs(accumX)) {
                                val baseDrag = snapBackAnim.value
                                scope.launch { snapBackAnim.stop() }
                                dragging = true
                                isDragging = true
                                totalDrag = (baseDrag + accumY - touchSlop).coerceAtLeast(0f)
                                dragOffsetY = totalDrag
                                velocityTracker.addPosition(change.uptimeMillis, Offset(0f, totalDrag))
                                change.consume()
                            } else if (abs(accumX) > touchSlop || accumY < -touchSlop) {
                                break
                            }
                        } else {
                            totalDrag = (totalDrag + delta.y).coerceAtLeast(0f)
                            dragOffsetY = totalDrag
                            velocityTracker.addPosition(change.uptimeMillis, Offset(0f, totalDrag))
                            change.consume()
                        }
                    }
                    val velocityY = velocityTracker.calculateVelocity().y
                    if (finishedNormally && dragging && (totalDrag > dismissDistancePx || (totalDrag > dismissDistancePx * 0.25f && velocityY > 500f))) {
                        isDragging = false
                        dragOffsetY = 0f
                        currentOnDismiss()
                    } else if (dragging && totalDrag > 0f) {
                        val startY = totalDrag
                        scope.launch {
                            snapBackAnim.snapTo(startY)
                            isDragging = false
                            dragOffsetY = 0f
                            snapBackAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    } else {
                        isDragging = false
                        dragOffsetY = 0f
                    }
                }
            },
    ) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onContainerBoundsChanged != null) {
                    Modifier.onGloballyPositioned { coords ->
                        onContainerBoundsChanged(coords.boundsInRoot())
                    }
                } else {
                    Modifier
                },
            )
            .offset { IntOffset(0, currentOffsetY.roundToInt()) }
            .graphicsLayer {
                alpha = (1f - (currentOffsetY / (dismissDistancePx * 2f))).coerceIn(0.25f, 1f)
            },
        shape = if (isIsland) RoundedCornerShape(12.dp) else RectangleShape,
        color = SonoraPopover,
        border = if (isIsland) BorderStroke(1.dp, SonoraBorder) else null,
        shadowElevation = if (isIsland) 14.dp else 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (bottomNavInset) Modifier.navigationBarsPadding() else Modifier),
        ) {
            val progressBarAlpha by animateFloatAsState(
                targetValue = if (progressBarVisible) 1f else 0f,
                animationSpec = tween(durationMillis = if (progressBarVisible) 90 else 0),
                label = "miniProgressAlpha",
            )
            val trackBgColor = SonoraMuted
            val trackFillColor = SonoraProgressBar
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .graphicsLayer { alpha = progressBarAlpha },
            ) {
                drawRect(color = trackBgColor)
                val p = progressProvider().coerceIn(0f, 1f)
                if (p > 0f) {
                    drawRect(
                        color = trackFillColor,
                        size = Size(size.width * p, size.height),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNowPlaying)
                    .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(
                    uri = state.artworkUri,
                    modifier = Modifier
                        .size(36.dp)
                        .then(
                            if (onArtworkBoundsChanged != null) {
                                Modifier.onGloballyPositioned { coords ->
                                    onArtworkBoundsChanged(coords.boundsInRoot())
                                }
                            } else {
                                Modifier
                            },
                        )
                        .graphicsLayer { alpha = artworkAlphaProvider() },
                    cornerRadius = 6.dp,
                    iconSize = 16.dp,
                    isActive = false,
                    retainPreviousOnReload = true,
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = state.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (state.isExplicit) {
                            ExplicitBadge(size = 14.dp)
                        }
                    }
                    Text(
                        text = state.artist,
                        fontSize = 11.5.sp,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (onToggleFavorite != null) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                            ),
                            contentDescription = if (isFavorite) {
                                LocalAppStrings.current.removeFromFavoritesAction
                            } else {
                                LocalAppStrings.current.addToFavoritesAction
                            },
                            tint = if (isFavorite) SonoraPrimary else SonoraTextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                val miniPrevInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onPrevious,
                    interactionSource = miniPrevInteraction,
                    modifier = Modifier.size(32.dp).sonoraPressScale(miniPrevInteraction, pressedScale = 0.94f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_prev),
                        contentDescription = LocalAppStrings.current.previousTrackDesc,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }

                val miniPlayInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onTogglePlayPause,
                    interactionSource = miniPlayInteraction,
                    modifier = Modifier.size(34.dp).sonoraPressScale(miniPlayInteraction, pressedScale = 0.94f),
                ) {
                    Icon(
                        painter = painterResource(if (isPlaying) R.drawable.ic_sonora_pause_outline else R.drawable.ic_sonora_play_outline),
                        contentDescription = if (isPlaying) LocalAppStrings.current.pauseAction else LocalAppStrings.current.playAction,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                val miniNextInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onNext,
                    enabled = canSkipNext,
                    interactionSource = miniNextInteraction,
                    modifier = Modifier.size(32.dp).sonoraPressScale(miniNextInteraction, pressedScale = 0.94f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_next),
                        contentDescription = LocalAppStrings.current.nextTrackDesc,
                        tint = if (canSkipNext) SonoraTextPrimary else SonoraTextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
    }
}

@Composable
internal fun AlbumArt(
    uri: Uri?,
    modifier: Modifier,
    cornerRadius: Dp,
    iconSize: Dp,
    isActive: Boolean,
    crossfade: Boolean = true,
    imageSizePx: Int = 256,
    retainPreviousOnReload: Boolean = false,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    var lastMemoryCacheKey by remember { mutableStateOf<MemoryCache.Key?>(null) }
    if (uri == null && lastMemoryCacheKey != null) {
        lastMemoryCacheKey = null
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(SonoraMuted),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sonora_music_note),
            contentDescription = null,
            tint = if (isActive) SonoraPrimary.copy(alpha = 0.8f) else SonoraTextMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(iconSize),
        )
        if (uri != null) {
            val placeholderKey = remember(uri, retainPreviousOnReload) {
                if (retainPreviousOnReload) lastMemoryCacheKey else null
            }
            val request = remember(context, uri, crossfade, imageSizePx, placeholderKey) {
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(imageSizePx)
                    .apply {
                        if (placeholderKey != null) {
                            placeholderMemoryCacheKey(placeholderKey)
                            crossfade(120)
                        } else {
                            crossfade(crossfade)
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = if (retainPreviousOnReload) {
                    { state -> lastMemoryCacheKey = state.result.memoryCacheKey }
                } else {
                    null
                },
                onError = if (retainPreviousOnReload) {
                    { _ -> lastMemoryCacheKey = null }
                } else {
                    null
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun PermissionCard(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = strings.audioPermissionTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                )
                Text(
                    text = strings.audioPermissionSubtitle,
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            OutlinedButton(
                shape = SonoraButtonShape,
                onClick = onGrantClick,
                border = BorderStroke(1.dp, SonoraBorder),
            ) {
                Text(strings.grantAction, color = SonoraTextPrimary)
            }
        }
    }
}

@Composable
internal fun FavoriteUndoToast(
    trackTitle: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraPopupBorderColor),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = strings.favoriteRemovedToast(trackTitle),
                fontSize = 13.sp,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onUndo),
            ) {
                Text(
                    text = strings.undoAction,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun LikeAddedToast(
    destinationName: String,
    alreadyPresent: Boolean,
    onChangeDestination: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    val message = if (alreadyPresent) {
        strings.alreadyInToast(destinationName)
    } else {
        strings.addedToToast(destinationName)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraPopupBorderColor),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = message,
                fontSize = 13.sp,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onChangeDestination),
            ) {
                Text(
                    text = s2.changeAction,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun SonoraInfoToast(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onDismiss),
        shape = RoundedCornerShape(10.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraPopupBorderColor),
        shadowElevation = 6.dp,
    ) {
        Text(
            text = message,
            fontSize = 13.sp,
            color = SonoraTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
internal fun LikeDestinationDialog(
    playlists: List<RemotePlaylist>,
    selectedPlaylistId: String?,
    onSelect: (RemotePlaylist?) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s2 = remember(strings.localeTag) { stage2StringsFor(strings.localeTag) }
    val filtered = remember(playlists) {
        playlists.filterNot {
            it.id == "VLLM" || it.id == "LM" || it.id == "FEmusic_liked_videos"
        }
    }
    SonoraModalDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = s2.likeDestinationTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = s2.likeDestinationSubtitle,
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LikeDestinationOptionRow(
                    title = s2.likedSongsDefault,
                    subtitle = null,
                    selected = selectedPlaylistId == null,
                    onClick = { onSelect(null) },
                )
                filtered.forEach { playlist ->
                    val countText = if (playlist.trackCount > 0u) {
                        strings.formatTracksCount(playlist.trackCount.toInt())
                    } else {
                        playlist.subtitle.takeIf { it.isNotBlank() }
                    }
                    LikeDestinationOptionRow(
                        title = playlist.title,
                        subtitle = countText,
                        selected = selectedPlaylistId == playlist.id,
                        onClick = { onSelect(playlist) },
                    )
                }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                    Text(strings.closeAction, color = SonoraTextSecondary)
                }
            }
        },
    )
}

@Composable
private fun LikeDestinationOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) SonoraProgressBar.copy(alpha = 0.14f) else SonoraSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) SonoraProgressBar.copy(alpha = 0.55f) else SonoraBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_check),
                    contentDescription = null,
                    tint = SonoraProgressBar,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}


@Composable
internal fun AddRemoteTrackToPlaylistDialog(
    subtitle: String,
    playlists: List<RemotePlaylist>,
    onSelect: (RemotePlaylist) -> Unit,
    onCreateNew: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val filtered = remember(playlists) {
        playlists.filterNot { isSystemRemotePlaylist(it.provider, it.id) }
    }
    SonoraModalDialog(
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = strings.addToPlaylistTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onCreateNew != null) {
                    DialogActionRow(
                        iconRes = R.drawable.ic_sonora_plus,
                        label = strings.createNewPlaylistAction,
                        onClick = onCreateNew,
                    )
                }
                if (filtered.isEmpty()) {
                    Text(
                        text = strings.noPlaylistsYet,
                        fontSize = 13.sp,
                        color = SonoraTextSecondary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    filtered.forEach { playlist ->
                        val countText = if (playlist.trackCount > 0u) {
                            strings.formatTracksCount(playlist.trackCount.toInt())
                        } else {
                            playlist.subtitle.takeIf { it.isNotBlank() }
                        }
                        LikeDestinationOptionRow(
                            title = playlist.title,
                            subtitle = countText,
                            selected = false,
                            onClick = { onSelect(playlist) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                    Text(strings.closeAction, color = SonoraTextSecondary)
                }
            }
        },
    )
}

private val PROFILE_SPLIT_REGEX = Regex("\\s+")

private fun profileInitials(label: String): String {
    val parts = label.trim().split(PROFILE_SPLIT_REGEX).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

@Composable
internal fun ProviderProfileCard(
    provider: MusicProviderOption,
    session: ProviderSessionSummary?,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 52.dp,
    trailing: (@Composable () -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val isOffline = provider == MusicProviderOption.Offline
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val primaryTitle = when {
        isOffline -> strings.providerOfflineLabel
        session?.isGuest == true -> s5.guestBadge
        session != null -> session.accountLabel?.takeIf { it.isNotBlank() } ?: provider.label(strings)
        else -> provider.label(strings)
    }
    val detailText = when {
        isOffline -> strings.providerOfflineDesc
        session != null -> session.accountDetail?.takeIf { it.isNotBlank() } ?: provider.displayName
        else -> strings.providerSignedOutStatus
    }
    val avatarUrl = if (isOffline) null else session?.avatarUrl?.takeIf { it.isNotBlank() }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(avatarSize)
                .clip(CircleShape)
                .background(SonoraSurface)
                .border(1.dp, SonoraBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isOffline -> {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_music_note),
                        contentDescription = null,
                        tint = SonoraPrimary,
                        modifier = Modifier.size(avatarSize * 0.44f),
                    )
                }
                session != null -> {
                    Text(
                        text = profileInitials(primaryTitle),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextPrimary,
                    )
                    if (avatarUrl != null) {
                        val sizePx = with(LocalDensity.current) { avatarSize.roundToPx() }
                        val request = remember(context, avatarUrl, sizePx) {
                            ImageRequest.Builder(context)
                                .data(avatarUrl)
                                .size(sizePx)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = primaryTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                else -> {
                    Icon(
                        painter = painterResource(provider.iconRes()),
                        contentDescription = null,
                        tint = provider.brandColor(),
                        modifier = Modifier.size(avatarSize * 0.44f),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = primaryTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(provider.iconRes()),
                    contentDescription = null,
                    tint = if (isOffline) SonoraTextSecondary else provider.brandColor(),
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = detailText,
                    fontSize = 13.sp,
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        trailing?.invoke()
    }
}


@Composable
internal fun SonoraModalDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = SonoraPopover,
    titleContentColor: Color = SonoraTextPrimary,
    textContentColor: Color = SonoraTextSecondary,
    shape: Shape = RoundedCornerShape(12.dp),
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(modifier),
            shape = shape,
            color = containerColor,
            contentColor = titleContentColor,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (title != null) {
                    Box(modifier = Modifier.padding(bottom = 4.dp)) {
                        CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                            ProvideTextStyle(
                                TextStyle(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 20.sp,
                                ),
                            ) {
                                title()
                            }
                        }
                    }
                }
                if (text != null) {
                    CompositionLocalProvider(LocalContentColor provides textContentColor) {
                        ProvideTextStyle(
                            TextStyle(
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                            ),
                        ) {
                            text()
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                ) {
                    confirmButton()
                }
            }
        }
    }
}

@Composable
internal fun SonoraDialogButtonRow(
    dismissLabel: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissEnabled: Boolean = true,
    confirmEnabled: Boolean = true,
    confirmColor: Color = SonoraPrimary,
    confirmFilled: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            shape = SonoraButtonShape,
            enabled = dismissEnabled,
            onClick = onDismiss,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 40.dp),
        ) {
            Text(
                text = dismissLabel,
                color = if (dismissEnabled) SonoraTextSecondary else SonoraTextMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (confirmFilled) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (confirmEnabled) confirmColor else SonoraSurface,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = confirmEnabled, onClick = onConfirm),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = confirmLabel,
                        color = if (confirmEnabled) SonoraOnPrimary else SonoraTextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            TextButton(
                shape = SonoraButtonShape,
                enabled = confirmEnabled,
                onClick = onConfirm,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp),
            ) {
                Text(
                    text = confirmLabel,
                    color = if (confirmEnabled) confirmColor else SonoraTextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Crisp, non-bouncy press scale feedback for transport and toolbar controls.
 */
internal fun Modifier.sonoraPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.92f,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) {
            spring(dampingRatio = 1f, stiffness = 3948f) // desktop Springs::PRESS
        } else {
            spring(dampingRatio = 0.85f, stiffness = 632f) // desktop Springs::RELEASE
        },
        label = "sonoraPressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Round-thumb slider matching desktop Sonora, with optional default detent tick and gentle snap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SonoraSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    defaultValue: Float? = null,
    snapThresholdFraction: Float = 0.025f,
    onValueChangeFinished: (() -> Unit)? = null,
    activeTrackColor: Color = SonoraPrimary,
    inactiveTrackColor: Color = SonoraMuted,
    thumbColor: Color = SonoraPrimary,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val thumbScale by animateFloatAsState(
        targetValue = if (pressed) 1.12f else 1f,
        animationSpec = tween(durationMillis = if (pressed) 65 else 110, easing = FastOutSlowInEasing),
        label = "sonoraSliderThumbScale",
    )
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val defaultFraction = defaultValue
        ?.takeIf { it in valueRange }
        ?.let { ((it - valueRange.start) / span).coerceIn(0f, 1f) }
    val currentFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Slider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = { raw ->
            val snapped = if (defaultValue != null && defaultValue in valueRange && abs(raw - defaultValue) <= span * snapThresholdFraction) {
                defaultValue
            } else {
                raw
            }
            onValueChange(snapped)
        },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        interactionSource = interactionSource,
        modifier = modifier,
        thumb = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        scaleX = thumbScale
                        scaleY = thumbScale
                    }
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        },
        track = {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp),
            ) {
                val centerY = size.height / 2f
                val strokePx = 4.dp.toPx()
                drawLine(
                    color = inactiveTrackColor,
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                val anchorFraction = if (defaultFraction != null && defaultFraction > 0.05f && defaultFraction < 0.95f) {
                    defaultFraction
                } else {
                    0f
                }
                val activeStartX = size.width * minOf(anchorFraction, currentFraction)
                val activeEndX = size.width * maxOf(anchorFraction, currentFraction)
                if (activeEndX > activeStartX) {
                    drawLine(
                        color = activeTrackColor,
                        start = Offset(activeStartX, centerY),
                        end = Offset(activeEndX, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }
                if (defaultFraction != null) {
                    val tickX = size.width * defaultFraction
                    val tickHalfH = 5.dp.toPx()
                    drawLine(
                        color = SonoraTextSecondary.copy(alpha = 0.65f),
                        start = Offset(tickX, centerY - tickHalfH),
                        end = Offset(tickX, centerY + tickHalfH),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        },
    )
}

internal fun openWebUrl(context: Context, url: String) {
    val trimmed = url.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true) &&
        !trimmed.startsWith("http://", ignoreCase = true)
    ) {
        return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)))
    }
}
