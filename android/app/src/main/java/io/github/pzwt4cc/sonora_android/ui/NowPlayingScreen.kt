package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.Stage3Strings
import io.github.pzwt4cc.sonora_android.data.LyricsLookupCache
import io.github.pzwt4cc.sonora_android.i18n.eqStringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage3StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import io.github.pzwt4cc.sonora_android.player.AudioRouteDevice
import io.github.pzwt4cc.sonora_android.player.AudioRouteMonitor

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import uniffi.sonora_ffi.LyricsData
import uniffi.sonora_ffi.LyricsQueryRequest
import uniffi.sonora_ffi.LyricsWord
import uniffi.sonora_ffi.eqGetSpectrumBands
import uniffi.sonora_ffi.eqSetSpectrumListening
import uniffi.sonora_ffi.fetchLyrics
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

internal data class NowPlayingState(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: Uri?,
    val isExplicit: Boolean = false,
)

internal enum class NowPlayingTab {
    Artwork,
    Lyrics,
    Queue,
}

private sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Loading : LyricsUiState
    data class Loaded(val data: LyricsData) : LyricsUiState
    data object NotFound : LyricsUiState
}

private data class TimedWordSpan(
    val startChar: Int,
    val endChar: Int,
    val startMs: Long,
    val endMs: Long,
)

private data class ParsedInlineLine(
    val displayText: String,
    val spans: List<TimedWordSpan>,
)

private class BoundsHolder(var rect: Rect? = null)
private class FloatHolder(var value: Float = 0f)

private data class MorphingSheetShape(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val topCornerPx: Float,
    val bottomCornerPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val t = topCornerPx.coerceAtLeast(0f)
        val b = bottomCornerPx.coerceAtLeast(0f)
        val rect = Rect(left, top, right.coerceAtLeast(left + 1f), bottom.coerceAtLeast(top + 1f))
        return if (t > 0.5f || b > 0.5f) {
            Outline.Rounded(
                RoundRect(
                    rect = rect,
                    topLeft = CornerRadius(t, t),
                    topRight = CornerRadius(t, t),
                    bottomRight = CornerRadius(b, b),
                    bottomLeft = CornerRadius(b, b),
                ),
            )
        } else {
            Outline.Rectangle(rect)
        }
    }
}

private val INLINE_STAMP_REGEX = Regex("<(\\d{1,2}:\\d{2}(?:[.:,]\\d{1,3})?)>")


private fun parseStampToMs(stamp: String): Long? {
    val normalized = stamp.trim().replace(',', '.')
    val parts = normalized.split(':')
    val totalSecs = when (parts.size) {
        2 -> {
            val mins = parts[0].toLongOrNull() ?: return null
            val secs = parts[1].toDoubleOrNull() ?: return null
            mins * 60.0 + secs
        }
        3 -> {
            val first = parts[0].toLongOrNull() ?: return null
            val second = parts[1].toLongOrNull() ?: return null
            if (parts[2].contains('.')) {
                val secs = parts[2].toDoubleOrNull() ?: return null
                first * 3600.0 + second * 60.0 + secs
            } else {
                val fracStr = parts[2]
                if (fracStr.isEmpty() || !fracStr.all { it.isDigit() }) return null
                val frac = "0.$fracStr".toDoubleOrNull() ?: return null
                first * 60.0 + second + frac
            }
        }
        else -> return null
    }
    if (!totalSecs.isFinite() || totalSecs < 0.0) return null
    return (totalSecs * 1000.0).roundToInt().toLong()
}

private fun parseInlineTimedLine(raw: String, lineStartMs: Long, lineEndMs: Long): ParsedInlineLine? {
    val matches = INLINE_STAMP_REGEX.findAll(raw).toList()
    if (matches.isEmpty()) return null

    val builder = StringBuilder(raw.length)
    val rawSpans = ArrayList<Triple<IntRange, Long, Long?>>(matches.size)

    var lastIndex = 0
    var activeStampMs = lineStartMs
    for (match in matches) {
        if (match.range.first > lastIndex) {
            val piece = raw.substring(lastIndex, match.range.first)
            if (piece.isNotEmpty()) {
                val startChar = builder.length
                builder.append(piece)
                val endChar = builder.length
                rawSpans.add(Triple(startChar until endChar, activeStampMs, null))
            }
        }
        activeStampMs = parseStampToMs(match.groupValues[1]) ?: activeStampMs
        lastIndex = match.range.last + 1
    }
    if (lastIndex < raw.length) {
        val piece = raw.substring(lastIndex)
        if (piece.isNotEmpty()) {
            val startChar = builder.length
            builder.append(piece)
            val endChar = builder.length
            rawSpans.add(Triple(startChar until endChar, activeStampMs, null))
        }
    }

    val cleanText = builder.toString().trim()
    if (cleanText.isEmpty() || rawSpans.isEmpty()) return null

    val leadingTrim = builder.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
    val spans = rawSpans.mapIndexedNotNull { idx, (range, startMs, _) ->
        val start = (range.first - leadingTrim).coerceIn(0, cleanText.length)
        val end = (range.last + 1 - leadingTrim).coerceIn(start, cleanText.length)
        if (start >= end) return@mapIndexedNotNull null
        val nextStartMs = rawSpans.getOrNull(idx + 1)?.second ?: lineEndMs
        val effectiveEnd = nextStartMs.coerceAtLeast(startMs + 120L)
        TimedWordSpan(
            startChar = start,
            endChar = end,
            startMs = startMs,
            endMs = effectiveEnd,
        )
    }

    if (spans.isEmpty()) return null
    return ParsedInlineLine(displayText = cleanText, spans = spans)
}

private fun computeInlineCharCursor(
    parsed: ParsedInlineLine,
    positionMs: Long,
): Float {
    val spans = parsed.spans
    if (spans.isEmpty()) return 0f
    if (positionMs <= spans.first().startMs) return 0f
    val last = spans.last()
    if (positionMs >= last.endMs) return parsed.displayText.length.toFloat() + 2f

    for (span in spans) {
        if (positionMs < span.startMs) {
            return span.startChar.toFloat()
        }
        if (positionMs <= span.endMs) {
            val dur = (span.endMs - span.startMs).coerceAtLeast(1L).toFloat()
            val frac = ((positionMs - span.startMs).toFloat() / dur).coerceIn(0f, 1f)
            return span.startChar.toFloat() + frac * (span.endChar - span.startChar).toFloat()
        }
    }
    return parsed.displayText.length.toFloat() + 2f
}

private fun computeFfiWordCharCursor(
    text: String,
    words: List<LyricsWord>,
    positionMs: Long,
): Float {
    if (words.isEmpty() || text.isEmpty()) return 0f
    if (positionMs <= words.first().startMs.toLong()) return 0f
    if (positionMs >= words.last().endMs.toLong()) return text.length.toFloat() + 2f

    var searchFrom = 0
    for (idx in words.indices) {
        val word = words[idx]
        val token = word.text
        val startChar: Int
        val endChar: Int
        if (token.isEmpty()) {
            startChar = searchFrom
            endChar = searchFrom
        } else {
            val found = text.indexOf(token, searchFrom)
            if (found >= 0) {
                startChar = found
                endChar = found + token.length
                searchFrom = endChar
            } else {
                startChar = searchFrom
                endChar = (searchFrom + token.length).coerceAtMost(text.length)
                searchFrom = endChar
            }
        }
        val wStart = word.startMs.toLong()
        val sungEnd = word.endMs.toLong().coerceAtLeast(wStart)
        val nextStart = words.getOrNull(idx + 1)?.startMs?.toLong()
        // Clamp word end to the next word's start so overlaps never eat pauses (matches desktop karaoke_window).
        val wEnd = if (nextStart != null) {
            if (sungEnd > wStart) nextStart.coerceAtLeast(wStart).coerceAtMost(sungEnd)
            else nextStart.coerceAtLeast(wStart)
        } else {
            sungEnd.coerceAtLeast(wStart + 1L)
        }
        if (positionMs < wStart) {
            return startChar.toFloat()
        }
        if (positionMs <= wEnd) {
            if (wEnd <= wStart) return startChar.toFloat()
            val frac = ((positionMs - wStart).toFloat() / (wEnd - wStart).toFloat()).coerceIn(0f, 1f)
            return startChar.toFloat() + frac * (endChar - startChar).toFloat()
        }
    }
    return text.length.toFloat() + 2f
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun NowPlayingScreen(
    state: NowPlayingState,
    isPlaying: Boolean,
    isCoverExpanded: Boolean = isPlaying,
    positionMsProvider: () -> Long,
    durationMs: Long,
    lyricsDurationMs: Long = durationMs,
    shuffleEnabled: Boolean,
    smartShuffleEnabled: Boolean = false,
    isCurrentTrackSmartPick: Boolean = false,
    isLiveRadio: Boolean = false,
    repeatMode: Int,
    ambientBackdrop: Boolean,
    dynamicAccent: Boolean,
    showTimeLeft: Boolean,
    keepScreenOn: Boolean,
    coverTint: CoverTint? = null,
    trackId: String? = null,
    trackProvider: String? = null,
    localContentUri: Uri? = null,
    lyricsEnabled: Boolean = true,
    karaokeLyrics: Boolean = true,
    blurLyrics: Boolean = true,
    scrollPlainLyrics: Boolean = true,
    romanizedLyrics: Boolean = true,
    romanizedFirst: Boolean = false,
    romanizationScripts: Set<String> = DEFAULT_ROMANIZATION_SCRIPTS,
    reduceAnimations: Boolean = false,
    fullscreenLyricsScale: Float = 1.0f,
    lyricsForLocalFiles: Boolean = true,
    lyricsWordSyncedFirst: Boolean = true,
    lyricsProviderOrder: List<String> = DEFAULT_LYRICS_PROVIDERS,
    enabledLyricsProviders: Set<String> = DEFAULT_ENABLED_LYRICS_PROVIDERS,
    isOpen: Boolean = true,
    isObscured: Boolean = false,
    expandProgressProvider: () -> Float = { 1f },
    miniArtBounds: Rect? = null,
    miniPlayerBounds: Rect? = null,
    miniPlayerIsIsland: Boolean = false,
    activeTab: NowPlayingTab = NowPlayingTab.Artwork,
    onActiveTabChange: (NowPlayingTab) -> Unit = {},
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    canSkipNext: Boolean = true,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    queueContent: @Composable () -> Unit = {},
    eqEnabled: Boolean = false,
    onOpenEqualizer: () -> Unit = {},
    sleepTimerActive: Boolean = false,
    onOpenSleepTimer: () -> Unit = {},
    outputDevice: AudioRouteDevice? = null,
    outputOverrideActive: Boolean = false,
    onOpenOutputPicker: (() -> Unit)? = null,
    dataDir: String = "",
    visualizerStyle: String = VisualizerStyleOption.Wave.id,
    visualizerScreens: Set<String> = DEFAULT_VISUALIZER_SCREENS,
    skipRanges: List<Pair<Float, Float>> = emptyList(),
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onArtistClick: (() -> Unit)? = null,
    onAlbumClick: (() -> Unit)? = null,
    onOpenTrackMenu: (() -> Unit)? = null,
    onCoverLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val appStrings = LocalAppStrings.current
    val s3 = remember(appStrings.localeTag) { stage3StringsFor(appStrings.localeTag) }
    val s5 = remember(appStrings.localeTag) { stage5StringsFor(appStrings.localeTag) }
    val eqStrings = remember(appStrings.localeTag) { eqStringsFor(appStrings.localeTag) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val systemAnimationsOff = remember(context, isLifecycleStarted) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    val lyricsAnimationsEnabled = !reduceAnimations && !systemAnimationsOff
    val resolvedDataDir = remember(dataDir, context) { dataDir.ifBlank { context.filesDir.absolutePath } }
    var isSeeking by remember { mutableStateOf(false) }
    var sliderFraction by remember { mutableFloatStateOf(0f) }
    val paletteIsDark = SonoraThemeState.palette.isDark
    val paletteProgressBar = SonoraProgressBar
    val targetAccent = if (dynamicAccent && coverTint != null) {
        coverTint.accentForPalette(paletteIsDark)
    } else {
        paletteProgressBar
    }
    val resolvedLyricsDurationMs = lyricsDurationMs.takeIf { it > 0L } ?: durationMs.coerceAtLeast(0L)
    val lyricsLookupKey = remember(
        state.title,
        state.artist,
        state.album,
        resolvedLyricsDurationMs,
        trackId,
        trackProvider,
        localContentUri,
        lyricsForLocalFiles,
        lyricsWordSyncedFirst,
        lyricsProviderOrder,
        enabledLyricsProviders,
    ) {
        LyricsLookupCache.buildKey(
            title = state.title,
            artist = state.artist,
            album = state.album,
            durationMs = resolvedLyricsDurationMs,
            trackId = trackId,
            trackProvider = trackProvider,
            localContentUri = localContentUri,
            lookupLocal = lyricsForLocalFiles,
            wordSyncedFirst = lyricsWordSyncedFirst,
            providerPriority = lyricsProviderOrder,
            enabledProviders = enabledLyricsProviders,
        )
    }
    var lyricsState by remember(lyricsLookupKey) {
        val cached = LyricsLookupCache.peek(lyricsLookupKey)
        mutableStateOf<LyricsUiState>(
            when {
                cached == null -> LyricsUiState.Idle
                cached.data != null -> LyricsUiState.Loaded(cached.data)
                else -> LyricsUiState.NotFound
            },
        )
    }
    val dragScope = rememberCoroutineScope()
    var isDraggingSheet by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dismissStartDragY by remember { mutableFloatStateOf(0f) }
    val coverSlotHolder = remember { BoundsHolder() }
    val rootHeightPxHolder = remember { FloatHolder(2400f) }
    val snapBackAnim = remember { Animatable(0f) }
    val coverFlightShape = remember { RoundedCornerShape(12.dp) }
    val coverFlightCornerHolder = remember { FloatHolder() }
    LaunchedEffect(isOpen) {
        if (isOpen) {
            dismissStartDragY = 0f
            dragOffsetY = 0f
            isDraggingSheet = false
            snapBackAnim.snapTo(0f)
        }
    }

    DisposableEffect(view, keepScreenOn, isOpen, isObscured) {
        val previous = view.keepScreenOn
        if (keepScreenOn && isOpen && !isObscured) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previous
        }
    }

    val coverScale by animateFloatAsState(
        targetValue = if (isCoverExpanded) 1.0f else 0.94f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "coverPauseScale",
    )

    val safeDuration = durationMs.coerceAtLeast(0L)
    val currentExpandProvider by rememberUpdatedState(expandProgressProvider)
    val effectiveExpandProgress: () -> Float = {
        val baseP = currentExpandProvider().coerceIn(0f, 1f)
        val dragDist = when {
            !isOpen -> dismissStartDragY
            isDraggingSheet -> dragOffsetY
            else -> snapBackAnim.value
        }.coerceAtLeast(0f)
        val dragRangePx = (rootHeightPxHolder.value * 0.55f).coerceAtLeast(520f)
        val dragP = (1f - dragDist / dragRangePx).coerceIn(0f, 1f)
        (baseP * dragP).coerceIn(0f, 1f)
    }
    val currentPositionProvider by rememberUpdatedState(positionMsProvider)
    val clampedPositionProvider = remember(safeDuration) {
        {
            if (isSeeking) {
                (sliderFraction * safeDuration).toLong()
            } else {
                currentPositionProvider().coerceIn(0L, safeDuration)
            }
        }
    }
    val scrubberFractionProvider = remember(safeDuration) {
        {
            if (isSeeking) {
                sliderFraction
            } else if (safeDuration > 0L) {
                currentPositionProvider().coerceIn(0L, safeDuration).toFloat() / safeDuration.toFloat()
            } else {
                0f
            }
        }
    }

    val resolvedTab = if (activeTab == NowPlayingTab.Lyrics && !lyricsEnabled) {
        NowPlayingTab.Artwork
    } else {
        activeTab
    }
    val showLyrics = resolvedTab == NowPlayingTab.Lyrics
    val showPanel = resolvedTab != NowPlayingTab.Artwork
    var lastPanelTab by remember { mutableStateOf(NowPlayingTab.Lyrics) }
    if (resolvedTab != NowPlayingTab.Artwork) {
        lastPanelTab = resolvedTab
    }

    // Single synchronized transition drives cover/panel viewport, compact header, and controls.
    val panelProgress by animateFloatAsState(
        targetValue = if (showPanel) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "panelProgress",
    )

    LaunchedEffect(lyricsLookupKey, showLyrics, lyricsEnabled) {
        if (!lyricsEnabled) {
            lyricsState = LyricsUiState.Idle
            return@LaunchedEffect
        }
        if (!showLyrics) return@LaunchedEffect
        val cached = LyricsLookupCache.peek(lyricsLookupKey)
        if (cached != null) {
            lyricsState = if (cached.data != null) LyricsUiState.Loaded(cached.data) else LyricsUiState.NotFound
            return@LaunchedEffect
        }
        if (lyricsState is LyricsUiState.Loaded || lyricsState is LyricsUiState.NotFound) {
            return@LaunchedEffect
        }
        if (enabledLyricsProviders.isEmpty()) {
            lyricsState = LyricsUiState.NotFound
            return@LaunchedEffect
        }
        lyricsState = LyricsUiState.Loading
        val fetched = LyricsLookupCache.fetch(
            context = context,
            dataDir = resolvedDataDir,
            key = lyricsLookupKey,
        )
        lyricsState = if (fetched != null) {
            LyricsUiState.Loaded(fetched)
        } else {
            LyricsUiState.NotFound
        }
    }

    val accentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 320),
        label = "coverAccent",
    )



    BackHandler(enabled = isOpen) {
        if (resolvedTab != NowPlayingTab.Artwork) {
            onActiveTabChange(NowPlayingTab.Artwork)
        } else {
            onDismiss()
        }
    }

    // Root container intentionally has NO clickable() so empty space never triggers a ripple.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val h = coords.size.height.toFloat()
                if (h > 1f) rootHeightPxHolder.value = h
            }
            .then(
                if (isOpen) {
                    Modifier.pointerInput(onDismiss) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val touchSlop = viewConfiguration.touchSlop
                            val velocityTracker = VelocityTracker()
                            var pendingDrag = 0f
                            var draggingSheet = false
                            var totalDrag = 0f
                            val completed = verticalDrag(down.id) { change ->
                                if (change.isConsumed) return@verticalDrag
                                val delta = change.positionChange().y
                                if (!draggingSheet) {
                                    pendingDrag += delta
                                    if (pendingDrag > touchSlop) {
                                        val baseDrag = snapBackAnim.value
                                        dragScope.launch { snapBackAnim.stop() }
                                        draggingSheet = true
                                        isDraggingSheet = true
                                        totalDrag = (baseDrag + pendingDrag - touchSlop).coerceAtLeast(0f)
                                        dragOffsetY = totalDrag
                                        velocityTracker.addPosition(change.uptimeMillis, Offset(0f, totalDrag))
                                        change.consume()
                                    } else if (pendingDrag < -touchSlop) {
                                        return@verticalDrag
                                    }
                                } else {
                                    totalDrag = (totalDrag + delta).coerceAtLeast(0f)
                                    dragOffsetY = totalDrag
                                    velocityTracker.addPosition(change.uptimeMillis, Offset(0f, totalDrag))
                                    change.consume()
                                }
                            }
                            val velocityY = velocityTracker.calculateVelocity().y
                            if (completed && draggingSheet && (totalDrag > 160f || (totalDrag > 48f && velocityY > 750f))) {
                                dismissStartDragY = totalDrag
                                dragOffsetY = 0f
                                isDraggingSheet = false
                                onDismiss()
                            } else if (draggingSheet && totalDrag > 0f) {
                                val startY = totalDrag
                                dragScope.launch {
                                    snapBackAnim.snapTo(startY)
                                    isDraggingSheet = false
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
                                isDraggingSheet = false
                                dragOffsetY = 0f
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = effectiveExpandProgress() * 0.45f
                }
                .background(Color.Black),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = effectiveExpandProgress()
                    val mini = miniPlayerBounds
                    if (mini != null && mini.width > 1f && mini.height > 1f && p < 0.999f) {
                        val inv = 1f - p
                        val targetCornerPx = if (miniPlayerIsIsland) 12.dp.toPx() else 0f
                        val midPeak = (p * inv * 4f).coerceIn(0f, 1f) * 24.dp.toPx()
                        val left = mini.left * inv
                        val top = mini.top * inv
                        val right = mini.right * inv + size.width * p
                        val bottom = mini.bottom * inv + size.height * p
                        val topCorner = targetCornerPx * inv + midPeak
                        val bottomCorner = targetCornerPx * inv + (if (miniPlayerIsIsland) midPeak else 0f)
                        translationY = 0f
                        alpha = 1f
                        shape = MorphingSheetShape(
                            left = left,
                            top = top,
                            right = right,
                            bottom = bottom,
                            topCornerPx = topCorner,
                            bottomCornerPx = bottomCorner,
                        )
                        clip = true
                    } else if (mini == null && p < 0.999f) {
                        translationY = (1f - p) * size.height
                        alpha = 1f
                        val cornerPx = ((1f - p) * 4f).coerceIn(0f, 1f) * 28.dp.toPx()
                        shape = RoundedCornerShape(topStart = cornerPx, topEnd = cornerPx)
                        clip = cornerPx > 0.5f
                    } else {
                        translationY = 0f
                        alpha = 1f
                        shape = RectangleShape
                        clip = false
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SonoraPopover),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = effectiveExpandProgress()
                        alpha = ((p - 0.25f) / 0.65f).coerceIn(0f, 1f)
                    }
                    .background(SonoraBg),
            ) {
                if (ambientBackdrop) {
                    val ambientColors = remember(SonoraBg, paletteIsDark, coverTint) {
                        resolveAmbientColors(
                            background = SonoraBg,
                            isDark = paletteIsDark,
                            coverTint = coverTint,
                        )
                    }
                    AmbientWavesBackdrop(
                        ambientColors = ambientColors,
                        stageBackground = SonoraBg,
                        paletteIsDark = paletteIsDark,
                        panelProgressProvider = { panelProgress },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (dataDir.isNotEmpty()) {
                    val resolvedVisualizerStyle = remember(visualizerStyle) {
                        VisualizerStyleOption.fromId(visualizerStyle)
                    }
                    val showVisualizerOnTab = when (resolvedTab) {
                        NowPlayingTab.Artwork -> "cover" in visualizerScreens
                        NowPlayingTab.Lyrics -> "lyrics" in visualizerScreens
                        NowPlayingTab.Queue -> "queue" in visualizerScreens
                    }
                    NowPlayingVisualizer(
                        dataDir = dataDir,
                        style = resolvedVisualizerStyle,
                        isOpen = isOpen && !isObscured && showVisualizerOnTab,
                        isPlaying = isPlaying,
                        accentColor = accentColor,
                        paletteIsDark = paletteIsDark,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(176.dp)
                            .graphicsLayer {
                                val p = effectiveExpandProgress()
                                val coverAlpha = if ("cover" in visualizerScreens) (1f - panelProgress).coerceIn(0f, 1f) else 0f
                                val panelAlpha = if (
                                    (resolvedTab == NowPlayingTab.Lyrics && "lyrics" in visualizerScreens) ||
                                    (resolvedTab == NowPlayingTab.Queue && "queue" in visualizerScreens)
                                ) panelProgress.coerceIn(0f, 1f) else 0f
                                alpha = (coverAlpha + panelAlpha).coerceIn(0f, 1f) * ((p - 0.38f) / 0.62f).coerceIn(0f, 1f)
                            },
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .graphicsLayer {
                        val p = effectiveExpandProgress()
                        alpha = ((p - 0.28f) / 0.72f).coerceIn(0f, 1f)
                        translationY = (1f - p) * 20.dp.toPx()
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dismissInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onDismiss,
                    interactionSource = dismissInteraction,
                    modifier = Modifier.size(40.dp).sonoraPressScale(dismissInteraction),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_chevron_down),
                        contentDescription = appStrings.collapsePlayerDesc,
                        tint = SonoraTextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .graphicsLayer { alpha = panelProgress },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    AnimatedContent(
                        targetState = Triple(state.mediaId, state.title, state.artist),
                        contentAlignment = Alignment.CenterStart,
                        transitionSpec = {
                            (fadeIn(tween(150, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(110, easing = FastOutSlowInEasing)))
                                .using(SizeTransform(clip = false))
                        },
                        label = "nowPlayingHeaderText",
                    ) { (_, animatedTitle, animatedArtist) ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = animatedTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = animatedArtist,
                                fontSize = 12.sp,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (onOpenOutputPicker != null && outputDevice != null) {
                        val outputInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .sonoraPressScale(outputInteraction)
                                .clip(CircleShape)
                                .background(if (outputOverrideActive) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                                .then(
                                    if (outputOverrideActive) {
                                        Modifier.border(
                                            1.dp,
                                            accentColor.copy(alpha = 0.35f),
                                            CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = outputInteraction,
                                    indication = null,
                                    onClick = onOpenOutputPicker,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(audioRouteIconRes(outputDevice)),
                                contentDescription = outputDevice.name,
                                tint = if (outputOverrideActive) accentColor else SonoraTextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    val sleepInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .sonoraPressScale(sleepInteraction)
                            .clip(CircleShape)
                            .background(if (sleepTimerActive) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                            .then(
                                if (sleepTimerActive) {
                                    Modifier.border(
                                        1.dp,
                                        accentColor.copy(alpha = 0.35f),
                                        CircleShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                interactionSource = sleepInteraction,
                                indication = null,
                                onClick = onOpenSleepTimer,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_sleep),
                            contentDescription = appStrings.sleepTimerTitle,
                            tint = if (sleepTimerActive) accentColor else SonoraTextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    val eqInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .sonoraPressScale(eqInteraction)
                            .clip(CircleShape)
                            .background(if (eqEnabled) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                            .then(
                                if (eqEnabled) {
                                    Modifier.border(
                                        1.dp,
                                        accentColor.copy(alpha = 0.35f),
                                        CircleShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                interactionSource = eqInteraction,
                                indication = null,
                                onClick = onOpenEqualizer,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_equalizer),
                            contentDescription = eqStrings.title,
                            tint = if (eqEnabled) accentColor else SonoraTextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    if (onOpenTrackMenu != null) {
                        val menuInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .sonoraPressScale(menuInteraction)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = menuInteraction,
                                    indication = null,
                                    onClick = onOpenTrackMenu,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_more_vert),
                                contentDescription = s5.moreOptionsDesc,
                                tint = SonoraTextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }

            // Single-pass Deck Layout interpolates smoothly between centered cover geometry (0f)
            // and full-height lyrics viewport with 16.dp bottom clearance above scrubber (1f).
            Layout(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .weight(1f),
                content = {
                    // Child 0: Cover art / LyricsDeck viewport
                    Box(modifier = Modifier.fillMaxSize()) {
                        run {
                            val coverAlpha = (1f - panelProgress * 1.4f).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = coverAlpha },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .onGloballyPositioned { coords ->
                                            coverSlotHolder.rect = coords.boundsInRoot()
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                val p = effectiveExpandProgress()
                                                val mini = miniArtBounds
                                                val slot = coverSlotHolder.rect
                                                val canFly = mini != null && slot != null && slot.width > 1f && mini.width > 1f
                                                val targetScale = if (mini != null && slot != null && slot.width > 1f && mini.width > 1f) {
                                                    (mini.width / slot.width).coerceIn(0.05f, 1f)
                                                } else {
                                                    1f
                                                }
                                                val flightScale = targetScale + (1f - targetScale) * p
                                                val effectivePauseScale = 1f + (coverScale - 1f) * p
                                                val s = flightScale * effectivePauseScale
                                                scaleX = s
                                                scaleY = s
                                                val miniCornerPx = 6.dp.toPx()
                                                val fullCornerPx = 12.dp.toPx()
                                                val unscaledCornerPx = if (canFly && p < 0.999f) {
                                                    val visualCornerPx = miniCornerPx + (fullCornerPx - miniCornerPx) * p
                                                    (visualCornerPx / flightScale.coerceAtLeast(0.05f))
                                                        .coerceAtMost(size.minDimension * 0.5f)
                                                } else {
                                                    fullCornerPx
                                                }
                                                coverFlightCornerHolder.value = unscaledCornerPx
                                                shape = if (canFly && p < 0.999f) {
                                                    RoundedCornerShape(unscaledCornerPx)
                                                } else {
                                                    coverFlightShape
                                                }
                                                clip = true
                                                if (mini != null && slot != null && canFly && p < 0.999f) {
                                                    val inv = 1f - p
                                                    translationX = (mini.center.x - slot.center.x) * inv
                                                    translationY = (mini.center.y - slot.center.y) * inv
                                                } else if (!canFly && p < 0.999f) {
                                                    translationY = (1f - p) * size.height * 0.35f
                                                    alpha = p
                                                }
                                            }
                                            .drawWithContent {
                                                drawContent()
                                                val p = effectiveExpandProgress()
                                                if (p > 0.02f) {
                                                    val cornerPx = coverFlightCornerHolder.value.takeIf { it > 0f } ?: 12.dp.toPx()
                                                    drawRoundRect(
                                                        color = SonoraTextPrimary.copy(alpha = 0.10f * p),
                                                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                                                        style = Stroke(width = 1.dp.toPx()),
                                                    )
                                                }
                                            }
                                            .then(
                                                if (onCoverLongClick != null && !showPanel) {
                                                    Modifier.combinedClickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                        onClick = {},
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onCoverLongClick()
                                                        },
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    ) {
                                        AlbumArt(
                                            uri = state.artworkUri,
                                            modifier = Modifier.fillMaxSize(),
                                            cornerRadius = 0.dp,
                                            iconSize = 84.dp,
                                            isActive = true,
                                            crossfade = true,
                                            imageSizePx = 1024,
                                            retainPreviousOnReload = true,
                                        )
                                    }
                                }
                            }
                        }

                        if (panelProgress > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = effectiveExpandProgress()
                                        val cAlpha = ((p - 0.28f) / 0.72f).coerceIn(0f, 1f)
                                        alpha = ((panelProgress - 0.15f) / 0.85f).coerceIn(0f, 1f) * cAlpha
                                        translationY = (1f - p) * 28.dp.toPx()
                                    },
                            ) {
                                Crossfade(
                                    targetState = lastPanelTab,
                                    animationSpec = tween(durationMillis = 200),
                                    label = "nowPlayingPanel",
                                    modifier = Modifier.fillMaxSize(),
                                ) { panelTab ->
                                    when (panelTab) {
                                        NowPlayingTab.Lyrics -> if (lyricsEnabled) {
                                            LyricsDeck(
                                                state = lyricsState,
                                                positionMsProvider = clampedPositionProvider,
                                                isPlaying = isPlaying,
                                                isSeeking = isSeeking,
                                                isActive = isOpen && !isObscured && showLyrics && isLifecycleStarted,
                                                totalDurationMs = safeDuration,
                                                karaokeLyrics = karaokeLyrics,
                                                blurLyrics = blurLyrics && panelProgress > 0.98f,
                                                scrollPlainLyrics = scrollPlainLyrics,
                                                romanizedLyrics = romanizedLyrics,
                                                romanizedFirst = romanizedFirst,
                                                romanizationScripts = romanizationScripts,
                                                animationsEnabled = lyricsAnimationsEnabled,
                                                textScale = fullscreenLyricsScale,
                                                accentColor = accentColor,
                                                s3 = s3,
                                                onOpenUrl = { url -> openWebUrl(context, url) },
                                                onSeekTo = onSeekTo,
                                            )
                                        }
                                        NowPlayingTab.Queue -> queueContent()
                                        NowPlayingTab.Artwork -> Unit
                                    }
                                }
                            }
                        }
                    }

                    // Child 1: Large cover-mode track title & artist block
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val p = effectiveExpandProgress()
                                val cAlpha = ((p - 0.28f) / 0.72f).coerceIn(0f, 1f)
                                alpha = (1f - panelProgress * 1.6f).coerceIn(0f, 1f) * cAlpha
                                translationY = (1f - p) * 28.dp.toPx()
                            },
                    ) {
                        Spacer(modifier = Modifier.height(22.dp))

                        AnimatedContent(
                            targetState = Triple(state.mediaId, state.title, state.artist),
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                            transitionSpec = {
                                (fadeIn(tween(150, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(110, easing = FastOutSlowInEasing)))
                                    .using(SizeTransform(clip = false))
                            },
                            label = "nowPlayingTrackInfo",
                        ) { (_, animatedTitle, animatedArtist) ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Layout(
                                    modifier = Modifier.fillMaxWidth(),
                                    content = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            if (isCurrentTrackSmartPick) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_sonora_sparkles),
                                                    contentDescription = null,
                                                    tint = accentColor,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            Text(
                                                text = animatedTitle,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = SonoraTextPrimary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (state.isExplicit || onToggleFavorite != null) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                if (state.isExplicit) {
                                                    ExplicitBadge(size = 16.dp)
                                                }
                                                if (onToggleFavorite != null) {
                                                    val favInteraction = remember { MutableInteractionSource() }
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .sonoraPressScale(favInteraction, pressedScale = 0.86f)
                                                            .clickable(
                                                                interactionSource = favInteraction,
                                                                indication = null,
                                                                onClick = onToggleFavorite,
                                                            ),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(
                                                                if (isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                                                            ),
                                                            contentDescription = if (isFavorite) {
                                                                appStrings.removeFromFavoritesAction
                                                            } else {
                                                                appStrings.addToFavoritesAction
                                                            },
                                                            tint = if (isFavorite) SonoraPrimary else SonoraTextSecondary,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    },
                                ) { measurables, constraints ->
                                    val gapPx = 6.dp.roundToPx()
                                    val heart = measurables.getOrNull(1)?.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                    val sideReserve = if (heart != null) heart.width + gapPx else 0
                                    val maxTitleWidth = (constraints.maxWidth - sideReserve * 2).coerceAtLeast(0)
                                    val title = measurables[0].measure(constraints.copy(minWidth = 0, maxWidth = maxTitleWidth, minHeight = 0))
                                    val height = maxOf(title.height, heart?.height ?: 0)
                                    val titleX = (constraints.maxWidth - title.width) / 2
                                    layout(constraints.maxWidth, height) {
                                        title.placeRelative(titleX, (height - title.height) / 2)
                                        heart?.placeRelative(titleX + title.width + gapPx, (height - heart.height) / 2)
                                    }
                                }
                                Text(
                                    text = animatedArtist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SonoraTextSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .then(
                                            if (onArtistClick != null) {
                                                Modifier.clickable(onClick = onArtistClick)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Child 2: Scrubber + clocks + playback controls
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val p = effectiveExpandProgress()
                                val cAlpha = ((p - 0.38f) / 0.54f).coerceIn(0f, 1f)
                                alpha = (1f - 0.10f * panelProgress) * cAlpha
                                translationY = (1f - p) * 24.dp.toPx()
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                    SonoraScrubber(
                        fractionProvider = scrubberFractionProvider,
                        enabled = safeDuration > 0L,
                        isSeeking = isSeeking,
                        accentColor = accentColor,
                        skipRanges = skipRanges,
                        onSeekStartOrUpdate = { value ->
                            isSeeking = true
                            sliderFraction = value
                        },
                        onSeekCommit = {
                            if (safeDuration > 0L) {
                                val target = (sliderFraction * safeDuration).toLong()
                                onSeekTo(target)
                            }
                            isSeeking = false
                        },
                    )

                    NowPlayingClocks(
                        positionMsProvider = clampedPositionProvider,
                        safeDuration = safeDuration,
                        showTimeLeft = showTimeLeft,
                    )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    NowPlayingTransportRow(
                        shuffleEnabled = shuffleEnabled,
                        smartShuffleEnabled = smartShuffleEnabled,
                        repeatMode = repeatMode,
                        isCoverExpanded = isCoverExpanded,
                        isLiveRadio = isLiveRadio,
                        canSkipNext = canSkipNext,
                        accentColor = accentColor,
                        panelProgress = panelProgress,
                        effectiveExpandProgress = effectiveExpandProgress,
                        miniPlayerBounds = miniPlayerBounds,
                        onToggleShuffle = onToggleShuffle,
                        onPrevious = onPrevious,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onCycleRepeat = onCycleRepeat,
                    )
                }
                },
            ) { measurables, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val looseWidth = Constraints(minWidth = width, maxWidth = width, minHeight = 0, maxHeight = height)

                val titlePlaceable = measurables[1].measure(looseWidth)
                val controlsPlaceable = measurables[2].measure(looseWidth)

                val t = panelProgress
                val maxCoverH = (height - titlePlaceable.height - controlsPlaceable.height).coerceAtLeast(0)
                val coverH = width.coerceAtMost(maxCoverH)
                val coverFreeH = (height - coverH - titlePlaceable.height - controlsPlaceable.height).coerceAtLeast(0)
                val coverTopY = (coverFreeH * 0.62f).roundToInt()
                val coverBottomY = coverTopY + coverH + titlePlaceable.height + controlsPlaceable.height

                val lyricsTopY = 8.dp.roundToPx()
                val lyricsBottomGapPx = (16.dp.roundToPx() * t).roundToInt()

                val topY = (coverTopY + (lyricsTopY - coverTopY) * t).roundToInt()
                val bottomY = (coverBottomY + (height - coverBottomY) * t).roundToInt()
                val visibleTitleH = (titlePlaceable.height * (1f - t)).roundToInt()
                val mediaH = (bottomY - topY - visibleTitleH - lyricsBottomGapPx - controlsPlaceable.height)
                    .coerceAtLeast(0)

                val mediaPlaceable = measurables[0].measure(Constraints.fixed(width, mediaH))

                layout(width, height) {
                    mediaPlaceable.placeRelative(0, topY, zIndex = 1f)
                    if (visibleTitleH > 0) {
                        titlePlaceable.placeRelative(0, topY + mediaH)
                    }
                    controlsPlaceable.placeRelative(
                        0,
                        topY + mediaH + visibleTitleH + lyricsBottomGapPx,
                    )
                }
            }

            NowPlayingModePill(
                activeTab = resolvedTab,
                lyricsEnabled = lyricsEnabled,
                paletteIsDark = paletteIsDark,
                accentColor = accentColor,
                hasDynamicAccent = dynamicAccent && coverTint != null,
                onSelectTab = onActiveTabChange,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .graphicsLayer {
                        val p = effectiveExpandProgress()
                        alpha = ((p - 0.28f) / 0.72f).coerceIn(0f, 1f)
                        translationY = (1f - p) * 32.dp.toPx()
                    },
            )
            }

            if (miniPlayerBounds != null && miniPlayerBounds.width > 1f && miniPlayerBounds.height > 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val targetW = miniPlayerBounds.width.roundToInt().coerceAtLeast(1)
                            val targetH = miniPlayerBounds.height.roundToInt().coerceAtLeast(1)
                            val placeable = measurable.measure(
                                Constraints.fixed(targetW, targetH),
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(
                                    miniPlayerBounds.left.roundToInt(),
                                    miniPlayerBounds.top.roundToInt(),
                                )
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer {
                                        val p = effectiveExpandProgress()
                                        alpha = ((0.34f - p) / 0.26f).coerceIn(0f, 1f)
                                        translationY = -p * 10.dp.toPx()
                                    },
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = state.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SonoraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = state.artist,
                                    fontSize = 11.5.sp,
                                    color = SonoraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (onToggleFavorite != null) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .graphicsLayer {
                                            val p = effectiveExpandProgress()
                                            alpha = ((0.30f - p) / 0.22f).coerceIn(0f, 1f)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                                        ),
                                        contentDescription = null,
                                        tint = if (isFavorite) SonoraPrimary else SonoraTextMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(98.dp))
                        }
                    }
                }
            }

            if (miniPlayerIsIsland && miniPlayerBounds != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val p = effectiveExpandProgress()
                            val mini = miniPlayerBounds
                            if (p < 0.999f && mini.width > 1f && mini.height > 1f) {
                                val inv = 1f - p
                                val midPeak = (p * inv * 4f).coerceIn(0f, 1f) * 24.dp.toPx()
                                val left = mini.left * inv
                                val top = mini.top * inv
                                val right = mini.right * inv + size.width * p
                                val bottom = mini.bottom * inv + size.height * p
                                val strokePx = 1.dp.toPx()
                                val half = strokePx * 0.5f
                                val corner = (12.dp.toPx() * inv + midPeak - half).coerceAtLeast(0f)
                                drawRoundRect(
                                    color = SonoraBorder.copy(alpha = SonoraBorder.alpha * inv),
                                    topLeft = Offset(left + half, top + half),
                                    size = Size(
                                        (right - left - strokePx).coerceAtLeast(1f),
                                        (bottom - top - strokePx).coerceAtLeast(1f),
                                    ),
                                    cornerRadius = CornerRadius(corner, corner),
                                    style = Stroke(width = strokePx),
                                )
                            }
                        },
                )
            }
        }
    }
}

private const val INSTRUMENTAL_BREAK_MIN_MS = 5_000L

private sealed interface LyricDisplayItem {
    data class Line(val lineIndex: Int, val line: uniffi.sonora_ffi.LyricsLine) : LyricDisplayItem
    data class Break(val startMs: Long, val endMs: Long) : LyricDisplayItem
}

private fun buildLyricDisplayItems(data: LyricsData): List<LyricDisplayItem> {
    if (!data.isSynced || data.lines.isEmpty()) {
        return data.lines.mapIndexed { idx, line -> LyricDisplayItem.Line(idx, line) }
    }
    return buildList(data.lines.size + 4) {
        val firstStart = data.lines.first().timeMs.toLong()
        if (firstStart >= INSTRUMENTAL_BREAK_MIN_MS) {
            add(LyricDisplayItem.Break(0L, firstStart))
        }
        data.lines.forEachIndexed { idx, line ->
            val startMs = line.timeMs.toLong()
            val nextStartMs = data.lines.getOrNull(idx + 1)?.timeMs?.toLong()
            if (line.text.isBlank()) {
                if (nextStartMs != null && nextStartMs - startMs >= INSTRUMENTAL_BREAK_MIN_MS) {
                    add(LyricDisplayItem.Break(startMs, nextStartMs))
                }
                return@forEachIndexed
            }
            add(LyricDisplayItem.Line(idx, line))
            if (nextStartMs != null) {
                val sungEndMs = line.endMs?.toLong()?.takeIf { it > startMs }
                    ?: line.words.lastOrNull()?.endMs?.toLong()?.takeIf { it > startMs }
                if (sungEndMs != null && nextStartMs - sungEndMs >= INSTRUMENTAL_BREAK_MIN_MS) {
                    add(LyricDisplayItem.Break(sungEndMs, nextStartMs))
                }
            }
        }
    }
}

@Composable
private fun LyricsDeck(
    state: LyricsUiState,
    positionMsProvider: () -> Long,
    isPlaying: Boolean,
    isSeeking: Boolean,
    isActive: Boolean,
    totalDurationMs: Long,
    karaokeLyrics: Boolean,
    blurLyrics: Boolean,
    scrollPlainLyrics: Boolean,
    romanizedLyrics: Boolean,
    romanizedFirst: Boolean,
    romanizationScripts: Set<String>,
    animationsEnabled: Boolean,
    textScale: Float,
    accentColor: Color,
    s3: Stage3Strings,
    onOpenUrl: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    val scale = textScale.coerceIn(MIN_LYRICS_SCALE, MAX_LYRICS_SCALE)
    val mainFontSize = (18f * scale).sp
    val mainLineHeight = (25f * scale).sp
    val secondaryFontSize = (14f * scale).sp
    val secondaryLineHeight = (20f * scale).sp
    val romanizedFontSize = (13f * scale).sp
    val romanizedLineHeight = (18f * scale).sp

    when (state) {
        LyricsUiState.Idle,
        LyricsUiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = s3.lyricsLoading,
                    fontSize = 14.sp,
                    color = SonoraTextSecondary,
                )
            }
        }

        LyricsUiState.NotFound -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_mic_off),
                    contentDescription = null,
                    tint = SonoraTextSecondary,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = s3.lyricsMissing,
                    fontSize = 15.sp,
                    color = SonoraTextSecondary,
                )
            }
        }

        is LyricsUiState.Loaded -> {
            val data = state.data
            if (data.isInstrumental && data.lines.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_audio_lines),
                        contentDescription = null,
                        tint = SonoraTextSecondary,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = s3.lyricsInstrumental,
                        fontSize = 15.sp,
                        color = SonoraTextSecondary,
                    )
                }
                return
            }

            val listState = rememberLazyListState()
            var hasPositioned by remember(data) { mutableStateOf(false) }
            var isUserBrowsing by remember(data) { mutableStateOf(false) }
            var needsReturnSnap by remember(data) { mutableStateOf(false) }
            val userScrollPauseConnection = remember(data) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source == NestedScrollSource.UserInput) {
                            isUserBrowsing = true
                        }
                        return Offset.Zero
                    }
                }
            }
            var smoothPositionMs by remember(data) { mutableLongStateOf(positionMsProvider()) }
            val currentPosProvider by rememberUpdatedState(positionMsProvider)
            LaunchedEffect(data, isPlaying, isSeeking, isActive, totalDurationMs) {
                val initial = currentPosProvider()
                smoothPositionMs = initial
                if (!isActive) return@LaunchedEffect
                if (!isPlaying || isSeeking) {
                    snapshotFlow { currentPosProvider() }.collect { pos ->
                        smoothPositionMs = pos
                    }
                    return@LaunchedEffect
                }
                var anchorPos = initial
                var anchorNanos = 0L
                var lastPolled = initial
                while (true) {
                    withFrameNanos { frameNanos ->
                        val polled = currentPosProvider()
                        if (polled != lastPolled) {
                            lastPolled = polled
                            val expected = if (anchorNanos == 0L) {
                                polled
                            } else {
                                anchorPos + (frameNanos - anchorNanos) / 1_000_000L
                            }
                            if (anchorNanos == 0L || abs(polled - expected) > 180L) {
                                anchorPos = polled
                                anchorNanos = frameNanos
                            }
                        }
                        if (anchorNanos == 0L) {
                            anchorNanos = frameNanos
                        }
                        val next = anchorPos + (frameNanos - anchorNanos) / 1_000_000L
                        smoothPositionMs = if (totalDurationMs > 0L) next.coerceIn(0L, totalDurationMs) else next
                    }
                }
            }
            val displayItems = remember(data) { buildLyricDisplayItems(data) }
            val activeIndex by remember(displayItems, data.isSynced) {
                derivedStateOf {
                    if (!data.isSynced || displayItems.isEmpty()) {
                        -1
                    } else {
                        val pos = smoothPositionMs
                        var found = -1
                        for (i in displayItems.indices) {
                            when (val item = displayItems[i]) {
                                is LyricDisplayItem.Break -> {
                                    if (pos >= item.startMs && pos < item.endMs) {
                                        return@derivedStateOf i
                                    }
                                }
                                is LyricDisplayItem.Line -> {
                                    if (item.line.timeMs.toLong() <= pos) {
                                        found = i
                                    } else {
                                        break
                                    }
                                }
                            }
                        }
                        found
                    }
                }
            }
            val plainTargetIndex by remember(displayItems, data.isSynced, totalDurationMs, scrollPlainLyrics) {
                derivedStateOf {
                    if (data.isSynced || !scrollPlainLyrics || displayItems.isEmpty() || totalDurationMs <= 0L) {
                        -1
                    } else {
                        val frac = (smoothPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                        (frac * (displayItems.size - 1)).roundToInt().coerceIn(0, displayItems.lastIndex)
                    }
                }
            }
            val scrollTargetIndex = if (data.isSynced) activeIndex else plainTargetIndex
            val isTargetAbove by remember(scrollTargetIndex) {
                derivedStateOf {
                    if (scrollTargetIndex < 0) {
                        true
                    } else {
                        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTargetIndex }
                        if (visible != null) {
                            val anchor = (listState.layoutInfo.viewportSize.height * 0.28f).roundToInt()
                            visible.offset < anchor
                        } else {
                            scrollTargetIndex < listState.firstVisibleItemIndex
                        }
                    }
                }
            }

            LaunchedEffect(scrollTargetIndex, isUserBrowsing, data) {
                if (scrollTargetIndex < 0) {
                    needsReturnSnap = false
                    return@LaunchedEffect
                }
                if (isUserBrowsing) return@LaunchedEffect
                val viewportHeight = listState.layoutInfo.viewportSize.height.takeIf { it > 0 }
                    ?: snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
                val targetOffset = (viewportHeight * 0.28f).roundToInt()
                if (!hasPositioned) {
                    hasPositioned = true
                    needsReturnSnap = false
                    listState.scrollToItem(index = scrollTargetIndex, scrollOffset = -targetOffset)
                    return@LaunchedEffect
                }
                if (!animationsEnabled) {
                    listState.scrollToItem(index = scrollTargetIndex, scrollOffset = -targetOffset)
                    needsReturnSnap = false
                    return@LaunchedEffect
                }
                if (needsReturnSnap) {
                    val visibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTargetIndex }
                    if (visibleItem == null) {
                        val firstVis = listState.firstVisibleItemIndex
                        if (abs(scrollTargetIndex - firstVis) > 3) {
                            val preJumpIndex = if (firstVis < scrollTargetIndex) {
                                (scrollTargetIndex - 3).coerceAtLeast(0)
                            } else {
                                (scrollTargetIndex + 3).coerceAtMost(displayItems.lastIndex)
                            }
                            listState.scrollToItem(index = preJumpIndex, scrollOffset = -targetOffset)
                            withFrameNanos { }
                        }
                    }
                    val targetVisible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTargetIndex }
                    if (targetVisible != null) {
                        val delta = (targetVisible.offset - targetOffset).toFloat()
                        if (abs(delta) > 1f) {
                            listState.animateScrollBy(
                                value = delta,
                                animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
                            )
                        }
                    } else {
                        listState.animateScrollToItem(index = scrollTargetIndex, scrollOffset = -targetOffset)
                    }
                    needsReturnSnap = false
                    return@LaunchedEffect
                }
                val visibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTargetIndex }
                if (visibleItem != null) {
                    val delta = (visibleItem.offset - targetOffset).toFloat()
                    if (abs(delta) > 1f) {
                        listState.animateScrollBy(
                            value = delta,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 140f,
                                visibilityThreshold = 0.5f,
                            ),
                        )
                    }
                } else {
                    listState.animateScrollToItem(index = scrollTargetIndex, scrollOffset = -targetOffset)
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(userScrollPauseConnection)
                        .layout { measurable, constraints ->
                            val padPx = 12.dp.roundToPx()
                            val wideConstraints = constraints.copy(
                                minWidth = (constraints.maxWidth + padPx * 2).coerceAtLeast(0),
                                maxWidth = (constraints.maxWidth + padPx * 2).coerceAtLeast(0),
                            )
                            val placeable = measurable.measure(wideConstraints)
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(-padPx, 0)
                            }
                        }
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.12f to Color.Black,
                                    0.88f to Color.Black,
                                    1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 44.dp, bottom = 160.dp),
                    verticalArrangement = Arrangement.spacedBy((16f * scale).coerceAtLeast(12f).dp),
                ) {
                    itemsIndexed(displayItems, key = { idx, item ->
                        when (item) {
                            is LyricDisplayItem.Line -> "line_${item.lineIndex}"
                            is LyricDisplayItem.Break -> "break_${item.startMs}_${item.endMs}_$idx"
                        }
                    }) { index, displayItem ->
                    if (displayItem is LyricDisplayItem.Break) {
                        val isActiveBreak = data.isSynced && index == activeIndex
                        val span = (displayItem.endMs - displayItem.startMs).coerceAtLeast(1L).toFloat()
                        val progress = if (isActiveBreak) {
                            ((smoothPositionMs - displayItem.startMs).toFloat() / span).coerceIn(0f, 1f)
                        } else if (activeIndex > index) {
                            1f
                        } else {
                            0f
                        }
                        val dotSize = (12f * scale).coerceIn(9f, 17f).dp
                        // Reserve room for center-origin spring overshoot so the first dot never clips at the left edge.
                        val dotEdgePad = dotSize * 0.28f
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (isUserBrowsing) needsReturnSnap = true
                                    isUserBrowsing = false
                                    onSeekTo(displayItem.startMs)
                                }
                                .padding(start = dotEdgePad, top = 8.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val wavePhase = if (isActiveBreak) {
                                (smoothPositionMs % 2400L).toFloat() / 2400f * (2f * kotlin.math.PI.toFloat())
                            } else {
                                0f
                            }
                            for (dot in 0 until 3) {
                                val seg = ((progress - dot / 3f) * 3f).coerceIn(0f, 1f)
                                val breath = if (isActiveBreak && animationsEnabled) {
                                    0.5f + 0.5f * kotlin.math.sin(wavePhase - dot * 0.85f)
                                } else {
                                    0f
                                }
                                val targetAlpha = when {
                                    isActiveBreak -> (0.28f + 0.72f * seg).coerceIn(0.28f, 1f)
                                    activeIndex > index -> 0.55f
                                    else -> 0.24f
                                }
                                val targetScale = when {
                                    isActiveBreak && animationsEnabled -> 0.85f + 0.22f * seg + 0.14f * breath
                                    isActiveBreak -> 1.0f
                                    else -> 0.82f
                                }
                                val dotScale by animateFloatAsState(
                                    targetValue = targetScale,
                                    animationSpec = if (animationsEnabled) {
                                        spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = 260f,
                                        )
                                    } else {
                                        snap()
                                    },
                                    label = "lyricBreakDotScale",
                                )
                                Box(
                                    modifier = Modifier
                                        .size(dotSize)
                                        .graphicsLayer {
                                            scaleX = dotScale
                                            scaleY = dotScale
                                        }
                                        .clip(CircleShape)
                                        .background(SonoraTextPrimary.copy(alpha = targetAlpha)),
                                )
                            }
                        }
                        return@itemsIndexed
                    }
                    val lineEntry = displayItem as LyricDisplayItem.Line
                    val line = lineEntry.line
                    val lineIdx = lineEntry.lineIndex
                    val isActive = data.isSynced && index == activeIndex
                    val lineScale by animateFloatAsState(
                        targetValue = if (isActive && animationsEnabled) 1.05f else 1.0f,
                        animationSpec = if (animationsEnabled) {
                            spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 220f,
                            )
                        } else {
                            snap()
                        },
                        label = "lyricLineScale",
                    )
                    val activeBlend by animateFloatAsState(
                        targetValue = if (isActive) 1f else 0f,
                        animationSpec = if (animationsEnabled) {
                            tween(durationMillis = 320, easing = FastOutSlowInEasing)
                        } else {
                            snap()
                        },
                        label = "lyricActiveBlend",
                    )
                    val inactiveTarget = when {
                        !data.isSynced -> SonoraTextPrimary.copy(alpha = 0.84f)
                        activeIndex >= 0 && index < activeIndex -> SonoraTextMuted.copy(alpha = 0.42f)
                        else -> SonoraTextMuted.copy(alpha = 0.52f)
                    }
                    val inactiveColor by animateColorAsState(
                        targetValue = inactiveTarget,
                        animationSpec = if (animationsEnabled) {
                            tween(durationMillis = 320, easing = FastOutSlowInEasing)
                        } else {
                            snap()
                        },
                        label = "lyricLineColor",
                    )

                    val lineStartMs = line.timeMs.toLong()
                    val nextLineStartMs = line.endMs?.toLong()?.takeIf { it > lineStartMs }
                        ?: if (lineIdx + 1 < data.lines.size) {
                            data.lines[lineIdx + 1].timeMs.toLong()
                        } else if (totalDurationMs > lineStartMs) {
                            totalDurationMs
                        } else {
                            lineStartMs + 4500L
                        }

                    val inlineParsed = remember(line.text, lineStartMs, nextLineStartMs) {
                        parseInlineTimedLine(line.text, lineStartMs, nextLineStartMs)
                    }
                    val cleanDisplayText = inlineParsed?.displayText ?: line.text
                    val blurDp = if (!isUserBrowsing && !needsReturnSnap && blurLyrics && data.isSynced && activeIndex >= 0 && !isActive) {
                        val dist = abs(index - activeIndex)
                        when {
                            dist <= 0 -> 0.dp
                            dist == 1 -> 1.dp
                            dist == 2 -> 2.dp
                            else -> 3.dp
                        }
                    } else {
                        0.dp
                    }
                    val align = if (line.voiceCounter) TextAlign.End else TextAlign.Start
                    val originX = if (line.voiceCounter) 1f else 0f

                    val lineModifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (line.voiceCounter) 18.dp else 0.dp,
                            end = if (line.voiceCounter) 0.dp else 18.dp,
                        )
                        .then(if (blurDp > 0.1.dp) Modifier.blur(blurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded) else Modifier)
                        .graphicsLayer {
                            scaleX = lineScale
                            scaleY = lineScale
                            transformOrigin = TransformOrigin(originX, 0.5f)
                        }
                        .then(
                            if (data.isSynced) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (isUserBrowsing) {
                                        needsReturnSnap = true
                                    }
                                    isUserBrowsing = false
                                    onSeekTo(lineStartMs)
                                }
                            } else {
                                Modifier
                            },
                        )

                    val lineRomanized = line.romanized
                    val showLineRom = romanizedLyrics && !lineRomanized.isNullOrBlank() &&
                        (line.writingSystem ?: "Other") in romanizationScripts
                    val swapRomFirst = romanizedFirst && showLineRom
                    val originalSize = if (swapRomFirst) romanizedFontSize else mainFontSize
                    val originalLineHeight = if (swapRomFirst) romanizedLineHeight else mainLineHeight
                    val romSize = if (swapRomFirst) mainFontSize else romanizedFontSize
                    val romLineHeight = if (swapRomFirst) mainLineHeight else romanizedLineHeight
                    val romColor = if (swapRomFirst) {
                        if (isActive) SonoraTextPrimary else inactiveColor
                    } else if (isActive) {
                        SonoraTextSecondary.copy(alpha = 0.92f)
                    } else {
                        inactiveColor.copy(alpha = (inactiveColor.alpha * 0.85f).coerceIn(0.2f, 0.8f))
                    }

                    val renderMainText: @Composable () -> Unit = {
                        if (isActive || activeBlend > 0.01f) {
                            val brightColor = lerp(inactiveColor, SonoraTextPrimary, activeBlend)
                            val dimColor = lerp(inactiveColor, SonoraTextPrimary.copy(alpha = 0.38f), activeBlend)
                            val hasWordTimings = inlineParsed != null ||
                                (line.words.isNotEmpty() && cleanDisplayText == line.text)
                            if (karaokeLyrics && hasWordTimings) {
                                KaraokeLyricText(
                                    cleanDisplayText = cleanDisplayText,
                                    rawLineText = line.text,
                                    lineWords = line.words,
                                    inlineParsed = inlineParsed,
                                    isActive = isActive,
                                    activeBlend = activeBlend,
                                    animationsEnabled = animationsEnabled,
                                    brightColor = brightColor,
                                    dimColor = dimColor,
                                    fontSize = originalSize,
                                    lineHeight = originalLineHeight,
                                    textAlign = align,
                                    positionMsProvider = { smoothPositionMs },
                                )
                            } else {
                                Text(
                                    text = cleanDisplayText,
                                    fontSize = originalSize,
                                    lineHeight = originalLineHeight,
                                    fontWeight = FontWeight.SemiBold,
                                    color = brightColor,
                                    textAlign = align,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            Text(
                                text = cleanDisplayText,
                                fontSize = originalSize,
                                lineHeight = originalLineHeight,
                                fontWeight = FontWeight.SemiBold,
                                color = inactiveColor,
                                textAlign = align,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    val renderRomText: @Composable () -> Unit = {
                        if (showLineRom) {
                            Text(
                                text = lineRomanized!!,
                                fontSize = romSize,
                                lineHeight = romLineHeight,
                                fontWeight = if (swapRomFirst) FontWeight.SemiBold else FontWeight.Normal,
                                color = romColor,
                                textAlign = align,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Column(
                        modifier = lineModifier,
                        horizontalAlignment = if (line.voiceCounter) Alignment.End else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (swapRomFirst) {
                            renderRomText()
                            renderMainText()
                        } else {
                            renderMainText()
                            renderRomText()
                        }

                        for (lane in line.secondaryLines) {
                            if (lane.text.isNotBlank()) {
                                val laneColor = if (isActive) {
                                    SonoraTextSecondary
                                } else {
                                    inactiveColor.copy(alpha = (inactiveColor.alpha * 0.8f).coerceIn(0.2f, 0.75f))
                                }
                                val laneRom = lane.romanized
                                val showLaneRom = romanizedLyrics && !laneRom.isNullOrBlank() &&
                                    (lane.writingSystem ?: "Other") in romanizationScripts
                                val swapLaneRom = romanizedFirst && showLaneRom
                                if (swapLaneRom) {
                                    Text(
                                        text = laneRom!!,
                                        fontSize = secondaryFontSize,
                                        lineHeight = secondaryLineHeight,
                                        color = laneColor,
                                        textAlign = align,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        text = lane.text,
                                        fontSize = romanizedFontSize,
                                        lineHeight = romanizedLineHeight,
                                        color = laneColor.copy(alpha = 0.8f),
                                        textAlign = align,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    Text(
                                        text = lane.text,
                                        fontSize = secondaryFontSize,
                                        lineHeight = secondaryLineHeight,
                                        color = laneColor,
                                        textAlign = align,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (showLaneRom) {
                                        Text(
                                            text = laneRom!!,
                                            fontSize = romanizedFontSize,
                                            lineHeight = romanizedLineHeight,
                                            color = laneColor.copy(alpha = 0.8f),
                                            textAlign = align,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (data.source.isNotBlank() || !data.creditName.isNullOrBlank()) {
                    item(key = "lyrics_source_footer") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (data.source.isNotBlank()) {
                                val sourceText = if (data.source == "Local") {
                                    s3.lyricsSourceLocal
                                } else {
                                    s3.formatLyricsSource(lyricsProviderLabel(data.source, s3))
                                }
                                Text(
                                    text = sourceText,
                                    fontSize = 12.sp,
                                    color = SonoraTextMuted,
                                )
                            }
                            val credit = data.creditName
                            if (!credit.isNullOrBlank()) {
                                val url = data.creditUrl
                                Text(
                                    text = credit,
                                    fontSize = 12.sp,
                                    color = SonoraTextSecondary,
                                    modifier = if (!url.isNullOrBlank()) {
                                        Modifier.clickable { onOpenUrl(url) }
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                        }
                    }
                }
            }
                AnimatedVisibility(
                    visible = isUserBrowsing && scrollTargetIndex >= 0,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.85f, animationSpec = tween(150)),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f, animationSpec = tween(150)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SonoraBg.copy(alpha = 0.84f))
                            .background(accentColor.copy(alpha = 0.14f))
                            .border(1.dp, accentColor.copy(alpha = 0.35f), CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                needsReturnSnap = true
                                isUserBrowsing = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_undo),
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingClocks(
    positionMsProvider: () -> Long,
    safeDuration: Long,
    showTimeLeft: Boolean,
) {
    val startText by remember(safeDuration) {
        derivedStateOf {
            val sec = (positionMsProvider() / 1000L).coerceAtLeast(0L)
            formatDuration(sec * 1000L)
        }
    }
    val endText by remember(safeDuration, showTimeLeft) {
        derivedStateOf {
            if (showTimeLeft && safeDuration > 0L) {
                val remSec = ((safeDuration - positionMsProvider()).coerceAtLeast(0L) / 1000L)
                "-${formatDuration(remSec * 1000L)}"
            } else {
                formatDuration(safeDuration)
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = startText,
            style = TextStyle(
                fontSize = 12.sp,
                fontFeatureSettings = "tnum",
            ),
            color = SonoraTextSecondary,
        )
        Text(
            text = endText,
            style = TextStyle(
                fontSize = 12.sp,
                fontFeatureSettings = "tnum",
            ),
            color = SonoraTextSecondary,
        )
    }
}

private fun buildKaraokeWordSpans(
    text: String,
    lineWords: List<LyricsWord>,
    inlineParsed: ParsedInlineLine?,
): List<TimedWordSpan> {
    if (inlineParsed != null) return inlineParsed.spans
    if (lineWords.isEmpty() || text.isEmpty()) return emptyList()
    val result = ArrayList<TimedWordSpan>(lineWords.size)
    var searchFrom = 0
    for (idx in lineWords.indices) {
        val word = lineWords[idx]
        val token = word.text
        val startChar: Int
        val endChar: Int
        if (token.isEmpty()) {
            startChar = searchFrom
            endChar = searchFrom
        } else {
            val found = text.indexOf(token, searchFrom)
            if (found >= 0) {
                startChar = found
                endChar = found + token.length
                searchFrom = endChar
            } else {
                startChar = searchFrom
                endChar = (searchFrom + token.length).coerceAtMost(text.length)
                searchFrom = endChar
            }
        }
        val wStart = word.startMs.toLong()
        val sungEnd = word.endMs.toLong().coerceAtLeast(wStart)
        val nextStart = lineWords.getOrNull(idx + 1)?.startMs?.toLong()
        val wEnd = if (nextStart != null) {
            if (sungEnd > wStart) nextStart.coerceAtLeast(wStart).coerceAtMost(sungEnd)
            else nextStart.coerceAtLeast(wStart)
        } else {
            sungEnd.coerceAtLeast(wStart + 550L)
        }
        if (endChar > startChar) {
            result.add(TimedWordSpan(startChar, endChar, wStart, wEnd))
        }
    }
    return result
}

private fun wordLiftFraction(span: TimedWordSpan, posMs: Long): Float {
    if (posMs < span.startMs) return 0f
    // Match desktop smooth rise: zero-length LrcLib words still glide over >= 550ms.
    val riseMs = (span.endMs - span.startMs).coerceIn(550L, 1100L)
    val t = ((posMs - span.startMs).toFloat() / riseMs.toFloat()).coerceIn(0f, 1f)
    val inv = 1f - t
    return 1f - inv * inv * inv
}

private data class LineWordSlice(
    val span: TimedWordSpan,
    val lineStart: Int,
    val lineEnd: Int,
    val left: Float,
    val right: Float,
    val visualLeft: Float,
    val isRtl: Boolean,
)

private fun buildLineWordSlices(
    layout: TextLayoutResult,
    spans: List<TimedWordSpan>,
    lineIdx: Int,
    canvasWidth: Float,
    bleed: Float,
): List<LineWordSlice> {
    val lineStart = layout.getLineStart(lineIdx)
    val lineEnd = layout.getLineEnd(lineIdx, visibleEnd = true).coerceAtLeast(lineStart)
    if (lineEnd <= lineStart) return emptyList()
    val raw = ArrayList<LineWordSlice>(spans.size)
    for (span in spans) {
        val ovStart = maxOf(span.startChar, lineStart)
        val ovEnd = minOf(span.endChar, lineEnd)
        if (ovEnd <= ovStart) continue
        val startBox = layout.getBoundingBox(ovStart)
        val endBox = layout.getBoundingBox((ovEnd - 1).coerceAtLeast(ovStart))
        val vLeft = minOf(startBox.left, endBox.left)
        val vRight = maxOf(startBox.right, endBox.right)
        val isRtl = layout.getParagraphDirection(ovStart) == ResolvedTextDirection.Rtl
        raw.add(LineWordSlice(span, ovStart, ovEnd, vLeft, vRight, vLeft, isRtl))
    }
    if (raw.isEmpty()) return emptyList()
    raw.sortBy { it.visualLeft }
    return raw.mapIndexed { i, slice ->
        val leftBound = if (i == 0) {
            -bleed
        } else {
            (raw[i - 1].right + slice.left) * 0.5f
        }
        val rightBound = if (i == raw.lastIndex) {
            canvasWidth + bleed
        } else {
            (slice.right + raw[i + 1].left) * 0.5f
        }
        slice.copy(left = leftBound, right = rightBound)
    }
}

private fun DrawScope.drawKaraokeSlices(
    layout: TextLayoutResult,
    spans: List<TimedWordSpan>,
    cursor: Float,
    posMs: Long,
    maxLiftPx: Float,
    color: Color,
    brightOnly: Boolean,
    textLength: Int,
) {
    val bleed = 12f
    val padY = maxLiftPx + 8f
    for (lineIdx in 0 until layout.lineCount) {
        val lineTop = if (lineIdx == 0) -padY else layout.getLineTop(lineIdx)
        val lineBottom = if (lineIdx == layout.lineCount - 1) size.height + 6f else layout.getLineBottom(lineIdx)
        val slices = buildLineWordSlices(layout, spans, lineIdx, size.width, bleed)
        if (slices.isEmpty()) {
            if (!brightOnly) {
                drawText(layout, color = color)
            }
            continue
        }
        for (slice in slices) {
            val liftPx = maxLiftPx * wordLiftFraction(slice.span, posMs)
            val clipTop = lineTop - liftPx - 4f
            val clipBottom = lineBottom + 4f
            if (!brightOnly) {
                clipRect(slice.left, clipTop, slice.right, clipBottom) {
                    translate(top = -liftPx) {
                        drawText(layout, color = color)
                    }
                }
                continue
            }
            if (cursor <= slice.lineStart.toFloat()) continue
            if (cursor >= slice.lineEnd.toFloat() || cursor >= textLength.toFloat()) {
                clipRect(slice.left, clipTop, slice.right, clipBottom) {
                    translate(top = -liftPx) {
                        drawText(layout, color = color)
                    }
                }
                continue
            }
            // Partial word under the sweep cursor: feather the cut inside this word slice.
            val charIdx = cursor.toInt().coerceIn(slice.lineStart, (slice.lineEnd - 1).coerceAtLeast(slice.lineStart))
            val frac = (cursor - charIdx).coerceIn(0f, 1f)
            val box = layout.getBoundingBox(charIdx)
            val charWidth = (box.right - box.left).coerceAtLeast(1f)
            val featherPx = (charWidth * 1.2f).coerceIn(14f, 44f)
            val halfFeather = featherPx * 0.5f
            val maskTop = clipTop - liftPx
            val maskHeight = (clipBottom - clipTop + liftPx * 2f).coerceAtLeast(1f)
            clipRect(slice.left, clipTop, slice.right, clipBottom) {
                translate(top = -liftPx) {
                    drawText(layout, color = color)
                    if (!slice.isRtl) {
                        val sweepX = box.left + (box.right - box.left) * frac
                        val fadeStart = sweepX - halfFeather
                        val fadeEnd = sweepX + halfFeather
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startX = fadeStart,
                                endX = fadeEnd,
                            ),
                            topLeft = Offset(fadeStart, maskTop),
                            size = Size(featherPx, maskHeight),
                            blendMode = BlendMode.DstOut,
                        )
                        if (fadeEnd < slice.right) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(fadeEnd, maskTop),
                                size = Size(slice.right - fadeEnd, maskHeight),
                                blendMode = BlendMode.DstOut,
                            )
                        }
                    } else {
                        val sweepX = box.right - (box.right - box.left) * frac
                        val fadeStart = sweepX - halfFeather
                        val fadeEnd = sweepX + halfFeather
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = fadeStart,
                                endX = fadeEnd,
                            ),
                            topLeft = Offset(fadeStart, maskTop),
                            size = Size(featherPx, maskHeight),
                            blendMode = BlendMode.DstOut,
                        )
                        if (fadeStart > slice.left) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(slice.left, maskTop),
                                size = Size(fadeStart - slice.left, maskHeight),
                                blendMode = BlendMode.DstOut,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ContentDrawScope.drawKaraokeSweepMask(
    textLayout: TextLayoutResult?,
    cursor: Float,
    textLength: Int,
) {
    if (cursor <= 0f || textLength == 0) return
    if (textLayout == null || cursor >= textLength.toFloat()) {
        drawContent()
        return
    }
    val charIdx = cursor.toInt().coerceIn(0, textLength - 1)
    val frac = (cursor - charIdx).coerceIn(0f, 1f)
    val lineIdx = textLayout.getLineForOffset(charIdx)
    val box = textLayout.getBoundingBox(charIdx)
    val lineTop = if (lineIdx == 0) 0f else textLayout.getLineTop(lineIdx)
    val lineBottom = if (lineIdx == textLayout.lineCount - 1) size.height else textLayout.getLineBottom(lineIdx)
    val lineHeightPx = (lineBottom - lineTop).coerceAtLeast(1f)
    val isRtl = textLayout.getParagraphDirection(charIdx) == ResolvedTextDirection.Rtl
    val charWidth = (box.right - box.left).coerceAtLeast(1f)
    val featherPx = (charWidth * 1.2f).coerceIn(14f, 44f)
    val halfFeather = featherPx * 0.5f

    drawContent()

    if (!isRtl) {
        val sweepX = box.left + (box.right - box.left) * frac
        val fadeStart = sweepX - halfFeather
        val fadeEnd = sweepX + halfFeather
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startX = fadeStart,
                endX = fadeEnd,
            ),
            topLeft = Offset(fadeStart, lineTop),
            size = Size(featherPx, lineHeightPx),
            blendMode = BlendMode.DstOut,
        )
        if (fadeEnd < size.width) {
            drawRect(
                color = Color.Black,
                topLeft = Offset(fadeEnd, lineTop),
                size = Size(size.width - fadeEnd, lineHeightPx),
                blendMode = BlendMode.DstOut,
            )
        }
    } else {
        val sweepX = box.right - (box.right - box.left) * frac
        val fadeStart = sweepX - halfFeather
        val fadeEnd = sweepX + halfFeather
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startX = fadeStart,
                endX = fadeEnd,
            ),
            topLeft = Offset(fadeStart, lineTop),
            size = Size(featherPx, lineHeightPx),
            blendMode = BlendMode.DstOut,
        )
        if (fadeStart > 0f) {
            drawRect(
                color = Color.Black,
                topLeft = Offset(0f, lineTop),
                size = Size(fadeStart, lineHeightPx),
                blendMode = BlendMode.DstOut,
            )
        }
    }
    if (lineIdx < textLayout.lineCount - 1 && lineBottom < size.height) {
        drawRect(
            color = Color.Black,
            topLeft = Offset(0f, lineBottom),
            size = Size(size.width, size.height - lineBottom),
            blendMode = BlendMode.DstOut,
        )
    }
}

@Composable
private fun KaraokeLyricText(
    cleanDisplayText: String,
    rawLineText: String,
    lineWords: List<LyricsWord>,
    inlineParsed: ParsedInlineLine?,
    isActive: Boolean,
    activeBlend: Float,
    animationsEnabled: Boolean,
    brightColor: Color,
    dimColor: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    textAlign: TextAlign,
    positionMsProvider: () -> Long,
) {
    val density = LocalDensity.current
    val wordSpans = remember(cleanDisplayText, rawLineText, lineWords, inlineParsed) {
        if (inlineParsed != null || (lineWords.isNotEmpty() && cleanDisplayText == rawLineText)) {
            buildKaraokeWordSpans(cleanDisplayText, lineWords, inlineParsed)
        } else {
            emptyList()
        }
    }
    // Visible word-by-word wave (~2.2dp at 18sp) strictly on word-synced lines.
    val maxLiftPx = if (animationsEnabled) with(density) { fontSize.toPx() * 0.12f } * activeBlend else 0f
    if (!isActive || cleanDisplayText.isEmpty()) {
        val tailLiftModifier = if (animationsEnabled && wordSpans.isNotEmpty() && maxLiftPx > 0.1f) {
            Modifier.graphicsLayer { translationY = -maxLiftPx }
        } else {
            Modifier
        }
        Text(
            text = cleanDisplayText,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.SemiBold,
            color = brightColor,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth().then(tailLiftModifier),
        )
        return
    }
    var textLayout by remember(cleanDisplayText) { mutableStateOf<TextLayoutResult?>(null) }
    val cursorProvider: () -> Float = remember(
        cleanDisplayText,
        rawLineText,
        lineWords,
        inlineParsed,
        positionMsProvider,
    ) {
        {
            val posMs = positionMsProvider()
            if (inlineParsed != null) {
                computeInlineCharCursor(inlineParsed, posMs)
            } else if (lineWords.isNotEmpty() && cleanDisplayText == rawLineText) {
                computeFfiWordCharCursor(cleanDisplayText, lineWords, posMs)
            } else {
                cleanDisplayText.length.toFloat() + 2f
            }
        }
    }
    // Sized so blurred white text leaves a visible soft halo around sung words on OLED displays.
    val glowBlurDp = (fontSize.value * 0.28f).dp.coerceAtLeast(5.dp)
    val glowAlpha = (brightColor.alpha * 0.72f * activeBlend).coerceIn(0f, 0.78f)
    val usePerWordLift = animationsEnabled && wordSpans.isNotEmpty()

    if (!usePerWordLift) {
        // Fallback when animations are reduced or word spans are absent: fixed-layout DstOut sweep.
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = cleanDisplayText,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.SemiBold,
                color = dimColor,
                textAlign = textAlign,
                onTextLayout = { textLayout = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = cleanDisplayText,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.SemiBold,
                color = brightColor,
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawKaraokeSweepMask(textLayout, cursorProvider(), cleanDisplayText.length)
                    },
            )
        }
        return
    }

    // Single fixed TextLayoutResult for all layers: zero kerning jitter, zero per-frame recomposition.
    Box(modifier = Modifier.fillMaxWidth()) {
        // Transparent layout/accessibility host keeping exact wrapping, lineHeight, and TalkBack text.
        Text(
            text = cleanDisplayText,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.SemiBold,
            color = Color.Transparent,
            textAlign = textAlign,
            onTextLayout = { textLayout = it },
            modifier = Modifier.fillMaxWidth(),
        )
        // Guard blur to API 31+ where Modifier.blur uses RenderEffect; below that it is a no-op.
        if (glowAlpha > 0.01f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .blur(glowBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        val layout = textLayout ?: return@drawWithContent
                        drawKaraokeSlices(
                            layout = layout,
                            spans = wordSpans,
                            cursor = cursorProvider(),
                            posMs = positionMsProvider(),
                            maxLiftPx = maxLiftPx,
                            color = brightColor.copy(alpha = glowAlpha),
                            brightOnly = true,
                            textLength = cleanDisplayText.length,
                        )
                    },
            )
        }
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    val layout = textLayout ?: return@drawWithContent
                    drawKaraokeSlices(
                        layout = layout,
                        spans = wordSpans,
                        cursor = cursorProvider(),
                        posMs = positionMsProvider(),
                        maxLiftPx = maxLiftPx,
                        color = dimColor,
                        brightOnly = false,
                        textLength = cleanDisplayText.length,
                    )
                },
        )
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    val layout = textLayout ?: return@drawWithContent
                    drawKaraokeSlices(
                        layout = layout,
                        spans = wordSpans,
                        cursor = cursorProvider(),
                        posMs = positionMsProvider(),
                        maxLiftPx = maxLiftPx,
                        color = brightColor,
                        brightOnly = true,
                        textLength = cleanDisplayText.length,
                    )
                },
        )
    }
}

@Composable
private fun SonoraScrubber(
    fractionProvider: () -> Float,
    enabled: Boolean,
    isSeeking: Boolean,
    accentColor: Color,
    skipRanges: List<Pair<Float, Float>> = emptyList(),
    onSeekStartOrUpdate: (Float) -> Unit,
    onSeekCommit: () -> Unit,
) {
    val barThickness by animateDpAsState(
        targetValue = if (isSeeking) 4.5.dp else 3.dp,
        animationSpec = tween(durationMillis = 140),
        label = "scrubberThickness",
    )
    val thumbProgress by animateFloatAsState(
        targetValue = if (isSeeking) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 550f),
        label = "scrubberThumb",
    )
    val trackEmpty = SonoraTextSecondary.copy(alpha = 0.28f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val width = size.width.coerceAtLeast(1).toFloat()
                    onSeekStartOrUpdate((down.position.x / width).coerceIn(0f, 1f))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (change == null) break
                        if (change.changedToUpIgnoreConsumed()) {
                            change.consume()
                            break
                        }
                        change.consume()
                        onSeekStartOrUpdate((change.position.x / width).coerceIn(0f, 1f))
                    }
                    onSeekCommit()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp),
        ) {
            val h = barThickness.toPx()
            val y = (size.height - h) * 0.5f
            val corner = CornerRadius(h * 0.5f, h * 0.5f)
            drawRoundRect(
                color = trackEmpty,
                topLeft = Offset(0f, y),
                size = Size(size.width, h),
                cornerRadius = corner,
            )
            for ((rawStart, rawEnd) in skipRanges) {
                val startFrac = rawStart.coerceIn(0f, 1f)
                val endFrac = rawEnd.coerceIn(startFrac, 1f)
                if (endFrac > startFrac) {
                    val x = size.width * startFrac
                    val w = (size.width * (endFrac - startFrac)).coerceAtLeast(h).coerceAtMost(size.width - x)
                    if (w > 0f) {
                        drawRoundRect(
                            color = SonoraTextPrimary.copy(alpha = 0.42f),
                            topLeft = Offset(x, y),
                            size = Size(w, h),
                            cornerRadius = corner,
                        )
                    }
                }
            }
            val fillWidth = (size.width * fractionProvider().coerceIn(0f, 1f)).coerceIn(0f, size.width)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, y),
                    size = Size(fillWidth, h),
                    cornerRadius = corner,
                )
            }
            if (thumbProgress > 0.01f) {
                val r = 6.dp.toPx() * thumbProgress
                val cx = fillWidth.coerceIn(r, (size.width - r).coerceAtLeast(r))
                drawCircle(
                    color = accentColor,
                    radius = r,
                    center = Offset(cx, size.height * 0.5f),
                )
            }
        }
    }
}


@Composable
private fun NowPlayingModePill(
    activeTab: NowPlayingTab,
    lyricsEnabled: Boolean,
    paletteIsDark: Boolean,
    accentColor: Color,
    hasDynamicAccent: Boolean,
    onSelectTab: (NowPlayingTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val tabs = remember(lyricsEnabled) {
        buildList {
            add(NowPlayingTab.Artwork)
            if (lyricsEnabled) add(NowPlayingTab.Lyrics)
            add(NowPlayingTab.Queue)
        }
    }
    val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
    val itemWidth = 44.dp
    val itemHeight = 30.dp
    val itemGap = 3.dp
    val indicatorOffset by animateDpAsState(
        targetValue = (itemWidth + itemGap) * selectedIndex,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "modePillIndicator",
    )
    val pillBg = if (hasDynamicAccent) {
        lerp(SonoraBg, accentColor, if (paletteIsDark) 0.14f else 0.10f).copy(
            alpha = if (paletteIsDark) 0.62f else 0.78f,
        )
    } else {
        lerp(SonoraBg, SonoraSurface, 0.48f).copy(
            alpha = if (paletteIsDark) 0.56f else 0.72f,
        )
    }
    val pillBorder = if (hasDynamicAccent) {
        lerp(SonoraTextPrimary, accentColor, 0.32f).copy(alpha = if (paletteIsDark) 0.20f else 0.16f)
    } else {
        SonoraTextPrimary.copy(alpha = if (paletteIsDark) 0.16f else 0.12f)
    }
    val activeBg = if (hasDynamicAccent) {
        lerp(SonoraTextPrimary, accentColor, if (paletteIsDark) 0.48f else 0.42f).copy(
            alpha = if (paletteIsDark) 0.24f else 0.18f,
        )
    } else {
        SonoraTextPrimary.copy(alpha = if (paletteIsDark) 0.16f else 0.12f)
    }
    val activeBorder = if (hasDynamicAccent) {
        accentColor.copy(alpha = if (paletteIsDark) 0.34f else 0.28f)
    } else {
        SonoraTextPrimary.copy(alpha = if (paletteIsDark) 0.12f else 0.10f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(pillBg)
            .border(1.dp, pillBorder, RoundedCornerShape(12.dp))
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                .size(width = itemWidth, height = itemHeight)
                .clip(RoundedCornerShape(9.dp))
                .background(activeBg)
                .border(0.5.dp, activeBorder, RoundedCornerShape(9.dp)),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(itemGap),
        ) {
            tabs.forEach { tab ->
                val selected = tab == activeTab
                val iconRes = when (tab) {
                    NowPlayingTab.Artwork -> R.drawable.ic_sonora_albums
                    NowPlayingTab.Lyrics -> R.drawable.ic_sonora_lyrics
                    NowPlayingTab.Queue -> R.drawable.ic_sonora_queue
                }
                val description = when (tab) {
                    NowPlayingTab.Artwork -> "Artwork"
                    NowPlayingTab.Lyrics -> "Lyrics"
                    NowPlayingTab.Queue -> strings.queueTitle
                }
                val tint by animateColorAsState(
                    targetValue = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "modePillTint_${tab.name}",
                )
                val tabInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(width = itemWidth, height = itemHeight)
                        .sonoraPressScale(tabInteraction, pressedScale = 0.92f)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(
                            interactionSource = tabInteraction,
                            indication = null,
                            onClick = { onSelectTab(tab) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = description,
                        tint = tint,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}


@Composable
private fun NowPlayingVisualizer(
    dataDir: String,
    style: VisualizerStyleOption,
    isOpen: Boolean,
    isPlaying: Boolean,
    accentColor: Color,
    paletteIsDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val active = isOpen && style != VisualizerStyleOption.None
    val leftBands = remember { FloatArray(32) }
    val rightBands = remember { FloatArray(32) }
    val smoothLeft = remember { FloatArray(32) }
    val smoothRight = remember { FloatArray(32) }
    var presence by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val wavePoints = remember { ArrayList<Offset>(36) }
    val glowPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            this.style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
        }
    }
    val linePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            this.style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
        }
    }
    var cachedGlowRadiusPx by remember { mutableFloatStateOf(-1f) }
    var cachedLineBlurPx by remember { mutableFloatStateOf(-1f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val listenActive = active && isPlaying && isLifecycleStarted
    val latestBandsRef = remember { AtomicReference<uniffi.sonora_ffi.EqSpectrumFrame?>(null) }

    DisposableEffect(dataDir, listenActive) {
        if (listenActive) {
            AudioRouteMonitor.syncVolume()
            runCatching { eqSetSpectrumListening(dataDir, true) }
        }
        onDispose {
            latestBandsRef.set(null)
            runCatching { eqSetSpectrumListening(dataDir, false) }
        }
    }

    LaunchedEffect(dataDir, listenActive) {
        if (!listenActive) {
            latestBandsRef.set(null)
            return@LaunchedEffect
        }
        while (true) {
            val fetched = withContext(Dispatchers.IO) {
                runCatching { eqGetSpectrumBands(dataDir) }.getOrNull()
            }
            latestBandsRef.set(fetched)
            delay(16L)
        }
    }

    LaunchedEffect(dataDir, active, isPlaying, isLifecycleStarted) {
        val showNow = active && isPlaying && isLifecycleStarted
        if (!isLifecycleStarted || (!showNow && presence <= 0.002f)) {
            leftBands.fill(0f)
            rightBands.fill(0f)
            presence = 0f
            frameTick++
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            var keepGoing = false
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.3f)
                }
                lastNanos = frameNanos
                val ratePresence = if (dt >= 0.25f) 1f else 1f - exp(-dt / 0.110f)
                val rateUp = if (dt >= 0.25f) 1f else 1f - exp(-dt / 0.048f)
                val rateDown = if (dt >= 0.25f) 1f else 1f - exp(-dt / 0.135f)
                val targetPresence = if (showNow) 1f else 0f
                val presDiff = targetPresence - presence
                presence = if (abs(presDiff) < 0.002f || ratePresence >= 1f) {
                    targetPresence
                } else {
                    presence + presDiff * ratePresence
                }
                val raw = if (showNow) latestBandsRef.get() else null
                var maxShown = 0f
                for (i in 0 until 32) {
                    val rawL = (raw?.left?.getOrNull(i) ?: 0f).coerceIn(0f, 1f)
                    val rawR = (raw?.right?.getOrNull(i) ?: 0f).coerceIn(0f, 1f)
                    val targetL = rawL * presence
                    val targetR = rawR * presence
                    val diffL = targetL - leftBands[i]
                    val diffR = targetR - rightBands[i]
                    val rL = if (diffL >= 0f) rateUp else rateDown
                    val rR = if (diffR >= 0f) rateUp else rateDown
                    leftBands[i] = if (abs(diffL) < 0.001f || rL >= 1f) targetL else leftBands[i] + diffL * rL
                    rightBands[i] = if (abs(diffR) < 0.001f || rR >= 1f) targetR else rightBands[i] + diffR * rR
                    maxShown = max(maxShown, max(leftBands[i], rightBands[i]))
                }
                keepGoing = showNow || presence > 0.002f || maxShown > 0.001f
                frameTick = frameNanos
            }
            if (!keepGoing) break
        }
    }

    val waveColor = remember(accentColor, paletteIsDark) {
        if (paletteIsDark) {
            val lift = if (accentColor.luminance() < 0.55f) 0.52f else 0.30f
            lerp(accentColor, Color.White, lift)
        } else {
            val darken = if (accentColor.luminance() > 0.45f) 0.28f else 0.12f
            lerp(accentColor, Color.Black, darken)
        }
    }

    Canvas(modifier = modifier) {
        frameTick
        if (style == VisualizerStyleOption.None) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        for (i in 0 until 32) {
            val prevIdx = max(0, i - 1)
            val nextIdx = (i + 1).coerceAtMost(31)
            smoothLeft[i] = leftBands[prevIdx] * 0.22f + leftBands[i] * 0.56f + leftBands[nextIdx] * 0.22f
            smoothRight[i] = rightBands[prevIdx] * 0.22f + rightBands[i] * 0.56f + rightBands[nextIdx] * 0.22f
        }

        if (style == VisualizerStyleOption.Bars || style == VisualizerStyleOption.Both) {
            val count = smoothLeft.size
            val gap = 3.dp.toPx()
            val barWidth = (w - gap * (count - 1)) / count
            if (barWidth > 0f) {
                val ride = if (style == VisualizerStyleOption.Both) 0.40f else 0f
                val barAlpha = if (style == VisualizerStyleOption.Both) 0.176f else 0.32f
                val barColor = waveColor.copy(alpha = barAlpha)
                val radius = CornerRadius(barWidth * 0.45f, barWidth * 0.45f)
                for (i in 0 until count) {
                    val v = max(smoothLeft[i], smoothRight[i]).coerceIn(0f, 1f)
                    val barH = (h * 0.90f) * v / (1f + ride)
                    if (barH > 1.5f) {
                        val left = (barWidth + gap) * i
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, h - barH),
                            size = Size(barWidth, barH + radius.y),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }

        if (style == VisualizerStyleOption.Wave || style == VisualizerStyleOption.Both) {
            val strokePx = 2.dp.toPx()
            val glowStrokePx = strokePx * 2.4f
            val glowRadiusPx = 10.dp.toPx()
            val lineBlurPx = 0.7.dp.toPx()
            if (cachedGlowRadiusPx != glowRadiusPx) {
                cachedGlowRadiusPx = glowRadiusPx
                glowPaint.maskFilter = BlurMaskFilter(glowRadiusPx, BlurMaskFilter.Blur.NORMAL)
            }
            if (cachedLineBlurPx != lineBlurPx) {
                cachedLineBlurPx = lineBlurPx
                linePaint.maskFilter = BlurMaskFilter(lineBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
            glowPaint.strokeWidth = glowStrokePx
            linePaint.strokeWidth = strokePx

            val inset = strokePx * 0.5f
            val span = (h * 0.88f - inset * 2f).coerceAtLeast(0f)
            val weights = floatArrayOf(0.62f, 1.0f)
            val channels = arrayOf(smoothLeft, smoothRight)

            for (chIdx in 0..1) {
                val bands = channels[chIdx]
                val weight = weights[chIdx]
                val step = w / bands.size
                // Slight horizontal phase offset on left channel keeps twin ribbons gracefully
                // intertwined even on mono material.
                val phaseShift = if (chIdx == 0) step * 0.45f else 0f
                wavePoints.clear()
                fun crest(v: Float): Float = h - inset - span * v.coerceIn(0f, 1f)
                wavePoints.add(Offset(-step * 0.5f, crest(bands[0])))
                for (i in bands.indices) {
                    wavePoints.add(Offset(step * (i + 0.5f) + phaseShift, crest(bands[i])))
                }
                wavePoints.add(Offset(w + step * 0.5f, crest(bands[bands.lastIndex])))

                linePath.reset()
                fillPath.reset()
                linePath.moveTo(wavePoints[0].x, wavePoints[0].y)
                fillPath.moveTo(wavePoints[0].x, h)
                fillPath.lineTo(wavePoints[0].x, wavePoints[0].y)

                val lastPtIdx = wavePoints.lastIndex
                for (i in 0 until lastPtIdx) {
                    val before = wavePoints[max(0, i - 1)]
                    val from = wavePoints[i]
                    val to = wavePoints[i + 1]
                    val after = wavePoints[(i + 2).coerceAtMost(lastPtIdx)]
                    val c1x = from.x + (to.x - before.x) / 6f
                    val c1y = from.y + (to.y - before.y) / 6f
                    val c2x = to.x - (after.x - from.x) / 6f
                    val c2y = to.y - (after.y - from.y) / 6f
                    linePath.cubicTo(c1x, c1y, c2x, c2y, to.x, to.y)
                    fillPath.cubicTo(c1x, c1y, c2x, c2y, to.x, to.y)
                }
                fillPath.lineTo(wavePoints[lastPtIdx].x, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            waveColor.copy(alpha = 0.22f * weight),
                            waveColor.copy(alpha = 0.011f * weight),
                        ),
                        startY = 0f,
                        endY = h,
                    ),
                )
                val androidPath = linePath.asAndroidPath()
                drawIntoCanvas { canvas ->
                    glowPaint.color = waveColor.copy(alpha = 0.58f * weight).toArgb()
                    canvas.nativeCanvas.drawPath(androidPath, glowPaint)
                    linePaint.color = waveColor.copy(alpha = 0.78f * weight).toArgb()
                    canvas.nativeCanvas.drawPath(androidPath, linePaint)
                }
            }
        }
    }
}


// Static soft 5-pool ambient shader inspired by waves.wgsl + ambient.rs without domain-warp seams.
private const val AMBIENT_WAVES_AGSL = """
uniform float2 uResolution;
uniform float3 uStage;
uniform float3 uColor0;
uniform float3 uColor1;
uniform float3 uColor2;
uniform float3 uColor3;
uniform float3 uColor4;
uniform float uVignette;
uniform float uCeiling;

float ellipsePool(float2 uv, float2 center, float2 radii, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    float2 d = uv - center;
    float2 r = float2(d.x * c - d.y * s, d.x * s + d.y * c) / radii;
    return exp(-dot(r, r) * 1.45);
}

half4 main(float2 fragCoord) {
    float2 size = max(uResolution, float2(1.0));
    float2 uv = fragCoord / size;
    float aspect = size.x / size.y;
    float2 p = float2((uv.x - 0.5) * aspect + 0.5, uv.y);

    float peak = 0.72;
    float3 color = uStage;
    color = mix(color, uColor0, peak * ellipsePool(p, float2(0.40, 0.26), float2(0.62, 0.52), 0.25));
    color = mix(color, uColor1, peak * ellipsePool(p, float2(0.70, 0.18), float2(0.54, 0.44), -0.30));
    color = mix(color, uColor2, peak * ellipsePool(p, float2(0.22, 0.64), float2(0.56, 0.54), 0.18));
    color = mix(color, uColor3, peak * ellipsePool(p, float2(0.44, 0.88), float2(0.64, 0.46), -0.15));
    color = mix(color, uColor4, peak * ellipsePool(p, float2(0.76, 0.70), float2(0.58, 0.52), 0.35));

    float edge = length((uv - float2(0.5)) * 2.0) * 0.7071;
    color *= 1.0 - uVignette * smoothstep(0.15, 1.0, edge);

    float level = dot(color, float3(0.2126, 0.7152, 0.0722));
    if (uCeiling > 0.0 && level > uCeiling) {
        color *= (uCeiling + (level - uCeiling) * 0.35) / level;
    }

    float dither = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    color = clamp(color + dither / 255.0, 0.0, 1.0);

    return half4(color, 1.0);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AmbientWavesShaderHolder {
    val shader = RuntimeShader(AMBIENT_WAVES_AGSL)
    val brush = ShaderBrush(shader)
}

@Composable
private fun AmbientWavesBackdrop(
    ambientColors: List<Color>,
    stageBackground: Color,
    paletteIsDark: Boolean,
    panelProgressProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    // Match upstream `WASH = 0.8s` and `layered([base, highlight, second, shadow, deep])`.
    val baseColor by animateColorAsState(
        targetValue = ambientColors[0],
        animationSpec = tween(durationMillis = 800),
        label = "ambientBase",
    )
    val highlightColor by animateColorAsState(
        targetValue = ambientColors[1],
        animationSpec = tween(durationMillis = 800),
        label = "ambientHighlight",
    )
    val secondColor by animateColorAsState(
        targetValue = ambientColors[2],
        animationSpec = tween(durationMillis = 800),
        label = "ambientSecond",
    )
    val shadowColor by animateColorAsState(
        targetValue = ambientColors[3],
        animationSpec = tween(durationMillis = 800),
        label = "ambientShadow",
    )
    val deepColor by animateColorAsState(
        targetValue = ambientColors[4],
        animationSpec = tween(durationMillis = 800),
        label = "ambientDeep",
    )

    val holder = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { AmbientWavesShaderHolder() }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier.drawBehind {
            val stageColor = if (paletteIsDark) {
                Color(
                    red = stageBackground.red * 0.45f,
                    green = stageBackground.green * 0.45f,
                    blue = stageBackground.blue * 0.45f,
                    alpha = 1f,
                )
            } else {
                stageBackground
            }
            if (holder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                holder.shader.setFloatUniform("uResolution", size.width, size.height)
                val poolGain = if (paletteIsDark) 1.45f else 1.0f
                holder.shader.setFloatUniform("uStage", stageColor.red, stageColor.green, stageColor.blue)
                // Upstream `layered`: [base, highlight, shadow, deep, second] so runner-up draws last.
                holder.shader.setFloatUniform("uColor0", (baseColor.red * poolGain).coerceAtMost(1f), (baseColor.green * poolGain).coerceAtMost(1f), (baseColor.blue * poolGain).coerceAtMost(1f))
                holder.shader.setFloatUniform("uColor1", (highlightColor.red * poolGain).coerceAtMost(1f), (highlightColor.green * poolGain).coerceAtMost(1f), (highlightColor.blue * poolGain).coerceAtMost(1f))
                holder.shader.setFloatUniform("uColor2", (shadowColor.red * poolGain).coerceAtMost(1f), (shadowColor.green * poolGain).coerceAtMost(1f), (shadowColor.blue * poolGain).coerceAtMost(1f))
                holder.shader.setFloatUniform("uColor3", (deepColor.red * poolGain).coerceAtMost(1f), (deepColor.green * poolGain).coerceAtMost(1f), (deepColor.blue * poolGain).coerceAtMost(1f))
                holder.shader.setFloatUniform("uColor4", (secondColor.red * poolGain).coerceAtMost(1f), (secondColor.green * poolGain).coerceAtMost(1f), (secondColor.blue * poolGain).coerceAtMost(1f))
                holder.shader.setFloatUniform("uVignette", if (paletteIsDark) 0.45f else 0.16f)
                holder.shader.setFloatUniform("uCeiling", if (paletteIsDark) 0.22f else 0f)
                drawRect(brush = holder.brush)
            } else {
                drawRect(color = stageColor)
                val maxDim = max(size.width, size.height).coerceAtLeast(1f)
                val layeredColors = listOf(baseColor, highlightColor, shadowColor, deepColor, secondColor)
                val centers = listOf(
                    Offset(size.width * 0.28f, size.height * 0.24f),
                    Offset(size.width * 0.72f, size.height * 0.18f),
                    Offset(size.width * 0.22f, size.height * 0.72f),
                    Offset(size.width * 0.76f, size.height * 0.80f),
                    Offset(size.width * 0.80f, size.height * 0.56f),
                )
                for (i in layeredColors.indices) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(layeredColors[i].copy(alpha = 0.72f), Color.Transparent),
                            center = centers[i],
                            radius = maxDim * 0.72f,
                        ),
                    )
                }
            }
            val panelProgress = panelProgressProvider().coerceIn(0f, 1f)
            if (panelProgress > 0.005f) {
                drawRect(
                    color = if (paletteIsDark) {
                        Color.Black.copy(alpha = 0.22f * panelProgress)
                    } else {
                        Color.White.copy(alpha = 0.14f * panelProgress)
                    },
                )
            }
        },
    )
}

// Mirrors desktop button.rs belt animation: each click slides the icon out while a copy enters behind it.
@Composable
private fun BeltSkipIcon(
    resId: Int,
    contentDescription: String?,
    tint: Color,
    direction: Float,
    clicks: Int,
    modifier: Modifier = Modifier,
) {
    val belt = remember { Animatable(0f) }
    LaunchedEffect(clicks) {
        if (clicks > 0) {
            belt.animateTo(
                targetValue = clicks.toFloat(),
                animationSpec = spring(
                    dampingRatio = 1f,
                    stiffness = 246.7f, // desktop Springs::BELT = spring(0.4, 0.)
                    visibilityThreshold = 0.005f,
                ),
            )
        }
    }
    val travelDp = direction * 20f
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Read belt.value only in graphicsLayer so sliding causes zero recompositions per frame.
        Icon(
            painter = painterResource(resId),
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val at = belt.value
                    val moved = (at - kotlin.math.floor(at)).coerceIn(0f, 1f)
                    if (moved > 0.005f && moved < 0.995f) {
                        val s = 0.6f + 0.4f * moved
                        scaleX = s
                        scaleY = s
                        alpha = moved * moved
                        translationX = (travelDp * (moved - 1f)).dp.toPx()
                    } else {
                        alpha = 0f
                    }
                },
        )
        Icon(
            painter = painterResource(resId),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val at = belt.value
                    val moved = (at - kotlin.math.floor(at)).coerceIn(0f, 1f)
                    if (moved > 0.005f && moved < 0.995f) {
                        val left = 1f - moved
                        val s = 0.6f + 0.4f * left
                        scaleX = s
                        scaleY = s
                        alpha = left * left
                        translationX = (travelDp * moved).dp.toPx()
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                        alpha = 1f
                        translationX = 0f
                    }
                },
        )
    }
}

@Composable
private fun NowPlayingTransportRow(
    shuffleEnabled: Boolean,
    smartShuffleEnabled: Boolean,
    repeatMode: Int,
    isCoverExpanded: Boolean,
    isLiveRadio: Boolean,
    canSkipNext: Boolean,
    accentColor: Color,
    panelProgress: Float,
    effectiveExpandProgress: () -> Float,
    miniPlayerBounds: Rect?,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    val appStrings = LocalAppStrings.current
    val controlScaleModifier = Modifier.graphicsLayer {
        val s = 1f - 0.16f * panelProgress
        scaleX = s
        scaleY = s
    }
    val secondaryControlFadeModifier = Modifier.graphicsLayer {
        val p = effectiveExpandProgress()
        val liveDim = if (isLiveRadio) 0.35f else 1f
        alpha = ((p - 0.50f) / 0.35f).coerceIn(0f, 1f) * liveDim
    }
    var prevRestX by remember { mutableFloatStateOf(0f) }
    var prevRestY by remember { mutableFloatStateOf(0f) }
    var playRestX by remember { mutableFloatStateOf(0f) }
    var playRestY by remember { mutableFloatStateOf(0f) }
    var nextRestX by remember { mutableFloatStateOf(0f) }
    var nextRestY by remember { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val shuffleActive = !isLiveRadio && (shuffleEnabled || smartShuffleEnabled)
        val shuffleInteraction = remember { MutableInteractionSource() }
        val shuffleTint by animateColorAsState(
            targetValue = if (shuffleActive) accentColor else SonoraTextSecondary,
            animationSpec = tween(durationMillis = 160),
            label = "shuffleTint",
        )
        val shuffleDotProgress by animateFloatAsState(
            targetValue = if (shuffleActive) 1f else 0f,
            animationSpec = tween(durationMillis = 160),
            label = "shuffleDot",
        )
        IconButton(
            onClick = onToggleShuffle,
            enabled = !isLiveRadio,
            interactionSource = shuffleInteraction,
            modifier = Modifier
                .size(44.dp)
                .then(controlScaleModifier)
                .sonoraPressScale(shuffleInteraction)
                .then(secondaryControlFadeModifier),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Icon(
                    painter = painterResource(
                        if (smartShuffleEnabled && !isLiveRadio) R.drawable.ic_sonora_smart_shuffle else R.drawable.ic_sonora_shuffle,
                    ),
                    contentDescription = appStrings.shuffleMixDesc,
                    tint = shuffleTint,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp),
                )
                if (shuffleDotProgress > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = 15.dp)
                            .size(4.dp)
                            .graphicsLayer {
                                alpha = shuffleDotProgress
                                scaleX = shuffleDotProgress
                                scaleY = shuffleDotProgress
                            }
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                }
            }
        }

        val prevInteraction = remember { MutableInteractionSource() }
        val prevPressed by prevInteraction.collectIsPressedAsState()
        val prevPressScale by animateFloatAsState(
            targetValue = if (prevPressed) 0.92f else 1f,
            animationSpec = if (prevPressed) {
                spring(dampingRatio = 1f, stiffness = 3948f)
            } else {
                spring(dampingRatio = 0.85f, stiffness = 632f)
            },
            label = "prevPressScale",
        )
        var prevClicks by remember { mutableIntStateOf(0) }
        IconButton(
            onClick = {
                prevClicks += 1
                onPrevious()
            },
            interactionSource = prevInteraction,
            modifier = Modifier
                .size(48.dp)
                .onGloballyPositioned { coords ->
                    if (effectiveExpandProgress() >= 0.999f) {
                        val c = coords.boundsInRoot().center
                        prevRestX = c.x
                        prevRestY = c.y
                    }
                }
                .graphicsLayer {
                    val p = effectiveExpandProgress()
                    val inv = 1f - p
                    val mini = miniPlayerBounds
                    val baseScale = 1f - 0.16f * panelProgress
                    val s = baseScale * (1f + inv * ((17f / 28f) - 1f)) * prevPressScale
                    scaleX = s
                    scaleY = s
                    if (mini != null && prevRestX > 0f && prevRestY > 0f) {
                        val targetX = mini.right - 4.dp.toPx() - 32.dp.toPx() - 34.dp.toPx() - 16.dp.toPx()
                        val targetY = mini.top + 2.dp.toPx() + (mini.height - 2.dp.toPx()) / 2f
                        translationX = inv * (targetX - prevRestX)
                        translationY = inv * (targetY - prevRestY)
                    }
                    alpha = if (mini != null) 1f - 0.10f * panelProgress else (1f - 0.10f * panelProgress) * ((p - 0.20f) / 0.50f).coerceIn(0f, 1f)
                },
        ) {
            BeltSkipIcon(
                resId = R.drawable.ic_sonora_prev,
                contentDescription = appStrings.previousTrackDesc,
                tint = SonoraTextPrimary,
                direction = -1f,
                clicks = prevClicks,
                modifier = Modifier.size(28.dp),
            )
        }

        val playInteraction = remember { MutableInteractionSource() }
        val playPressed by playInteraction.collectIsPressedAsState()
        val playPressScale by animateFloatAsState(
            targetValue = if (playPressed) 0.90f else 1f,
            animationSpec = if (playPressed) {
                spring(dampingRatio = 1f, stiffness = 3948f)
            } else {
                spring(dampingRatio = 0.85f, stiffness = 632f)
            },
            label = "playPressScale",
        )
        IconButton(
            onClick = onTogglePlayPause,
            interactionSource = playInteraction,
            modifier = Modifier
                .size(56.dp)
                .onGloballyPositioned { coords ->
                    if (effectiveExpandProgress() >= 0.999f) {
                        val c = coords.boundsInRoot().center
                        playRestX = c.x
                        playRestY = c.y
                    }
                }
                .graphicsLayer {
                    val p = effectiveExpandProgress()
                    val inv = 1f - p
                    val mini = miniPlayerBounds
                    val baseScale = 1f - 0.16f * panelProgress
                    val s = baseScale * (1f + inv * ((18f / 30f) - 1f)) * playPressScale
                    scaleX = s
                    scaleY = s
                    if (mini != null && playRestX > 0f && playRestY > 0f) {
                        val targetX = mini.right - 4.dp.toPx() - 32.dp.toPx() - 17.dp.toPx()
                        val targetY = mini.top + 2.dp.toPx() + (mini.height - 2.dp.toPx()) / 2f
                        translationX = inv * (targetX - playRestX)
                        translationY = inv * (targetY - playRestY)
                    }
                    alpha = if (mini != null) 1f - 0.10f * panelProgress else (1f - 0.10f * panelProgress) * ((p - 0.20f) / 0.50f).coerceIn(0f, 1f)
                },
        ) {
            AnimatedContent(
                targetState = isCoverExpanded to isLiveRadio,
                transitionSpec = {
                    (fadeIn(spring(dampingRatio = 1f, stiffness = 439f)) +
                        scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 1f, stiffness = 439f))) togetherWith
                        (fadeOut(spring(dampingRatio = 1f, stiffness = 685f)) +
                            scaleOut(targetScale = 0.6f, animationSpec = spring(dampingRatio = 1f, stiffness = 685f)))
                },
                label = "playPauseGlyph",
            ) { (showingPause, live) ->
                val iconRes = when {
                    showingPause && live -> R.drawable.ic_sonora_stop
                    showingPause -> R.drawable.ic_sonora_pause_outline
                    else -> R.drawable.ic_sonora_play_outline
                }
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = if (showingPause) appStrings.pauseAction else appStrings.playAction,
                    tint = SonoraTextPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        val nextInteraction = remember { MutableInteractionSource() }
        val nextPressed by nextInteraction.collectIsPressedAsState()
        val nextPressScale by animateFloatAsState(
            targetValue = if (nextPressed) 0.92f else 1f,
            animationSpec = if (nextPressed) {
                spring(dampingRatio = 1f, stiffness = 3948f)
            } else {
                spring(dampingRatio = 0.85f, stiffness = 632f)
            },
            label = "nextPressScale",
        )
        var nextClicks by remember { mutableIntStateOf(0) }
        IconButton(
            onClick = {
                nextClicks += 1
                onNext()
            },
            enabled = canSkipNext,
            interactionSource = nextInteraction,
            modifier = Modifier
                .size(48.dp)
                .onGloballyPositioned { coords ->
                    if (effectiveExpandProgress() >= 0.999f) {
                        val c = coords.boundsInRoot().center
                        nextRestX = c.x
                        nextRestY = c.y
                    }
                }
                .graphicsLayer {
                    val p = effectiveExpandProgress()
                    val inv = 1f - p
                    val mini = miniPlayerBounds
                    val baseScale = 1f - 0.16f * panelProgress
                    val s = baseScale * (1f + inv * ((17f / 28f) - 1f)) * nextPressScale
                    scaleX = s
                    scaleY = s
                    if (mini != null && nextRestX > 0f && nextRestY > 0f) {
                        val targetX = mini.right - 4.dp.toPx() - 16.dp.toPx()
                        val targetY = mini.top + 2.dp.toPx() + (mini.height - 2.dp.toPx()) / 2f
                        translationX = inv * (targetX - nextRestX)
                        translationY = inv * (targetY - nextRestY)
                    }
                    alpha = if (mini != null) 1f - 0.10f * panelProgress else (1f - 0.10f * panelProgress) * ((p - 0.20f) / 0.50f).coerceIn(0f, 1f)
                },
        ) {
            BeltSkipIcon(
                resId = R.drawable.ic_sonora_next,
                contentDescription = appStrings.nextTrackDesc,
                tint = if (canSkipNext) SonoraTextPrimary else SonoraTextMuted.copy(alpha = 0.4f),
                direction = 1f,
                clicks = nextClicks,
                modifier = Modifier.size(28.dp),
            )
        }

        val repeatActive = !isLiveRadio && repeatMode != Player.REPEAT_MODE_OFF
        val repeatTint by animateColorAsState(
            targetValue = if (repeatActive) accentColor else SonoraTextSecondary,
            animationSpec = tween(durationMillis = 160),
            label = "repeatTint",
        )
        val repeatDotProgress by animateFloatAsState(
            targetValue = if (repeatActive) 1f else 0f,
            animationSpec = tween(durationMillis = 160),
            label = "repeatDot",
        )
        val repeatInteraction = remember { MutableInteractionSource() }
        IconButton(
            onClick = onCycleRepeat,
            enabled = !isLiveRadio,
            interactionSource = repeatInteraction,
            modifier = Modifier
                .size(44.dp)
                .then(controlScaleModifier)
                .sonoraPressScale(repeatInteraction)
                .then(secondaryControlFadeModifier),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Icon(
                    painter = painterResource(
                        if (repeatMode == Player.REPEAT_MODE_ONE) {
                            R.drawable.ic_sonora_repeat_one
                        } else {
                            R.drawable.ic_sonora_repeat
                        },
                    ),
                    contentDescription = appStrings.repeatDesc,
                    tint = repeatTint,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp),
                )
                if (repeatDotProgress > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = 15.dp)
                            .size(4.dp)
                            .graphicsLayer {
                                alpha = repeatDotProgress
                                scaleX = repeatDotProgress
                                scaleY = repeatDotProgress
                            }
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                }
            }
        }
    }
}
