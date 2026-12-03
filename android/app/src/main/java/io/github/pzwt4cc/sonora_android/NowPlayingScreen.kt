package io.github.pzwt4cc.sonora_android

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.LyricsData
import uniffi.sonora_ffi.fetchLyrics
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class NowPlayingState(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: Uri?,
)

private sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Loading : LyricsUiState
    data class Loaded(val data: LyricsData) : LyricsUiState
    data object NotFound : LyricsUiState
}

private val ChevronDownIcon: ImageVector by lazy {
    vectorIcon("ChevronDown") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(7.41f, 8.59f)
            lineTo(12f, 13.17f)
            lineTo(16.59f, 8.59f)
            lineTo(18f, 10f)
            lineTo(12f, 16f)
            lineTo(6f, 10f)
            close()
        }
    }
}

private val SkipPreviousIcon: ImageVector by lazy {
    vectorIcon("SkipPrevious") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(6f, 6f)
            horizontalLineTo(8f)
            verticalLineTo(18f)
            horizontalLineTo(6f)
            close()
            moveTo(9.5f, 12f)
            lineTo(18f, 18f)
            verticalLineTo(6f)
            close()
        }
    }
}

private val ShuffleIcon: ImageVector by lazy {
    vectorIcon("Shuffle") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(10.59f, 9.17f)
            lineTo(5.41f, 4f)
            lineTo(4f, 5.41f)
            lineTo(9.17f, 10.58f)
            close()
            moveTo(14.5f, 4f)
            lineTo(16.54f, 6.04f)
            lineTo(4f, 18.59f)
            lineTo(5.41f, 20f)
            lineTo(17.96f, 7.46f)
            lineTo(20f, 9.5f)
            verticalLineTo(4f)
            close()
            moveTo(14.83f, 13.41f)
            lineTo(13.42f, 14.82f)
            lineTo(16.55f, 17.95f)
            lineTo(14.5f, 20f)
            horizontalLineTo(20f)
            verticalLineTo(14.5f)
            lineTo(17.96f, 16.54f)
            close()
        }
    }
}

private val RepeatIcon: ImageVector by lazy {
    vectorIcon("Repeat") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(7f, 7f)
            horizontalLineTo(17f)
            verticalLineTo(10f)
            lineTo(21f, 6f)
            lineTo(17f, 2f)
            verticalLineTo(5f)
            horizontalLineTo(5f)
            verticalLineTo(11f)
            horizontalLineTo(7f)
            close()
            moveTo(17f, 17f)
            horizontalLineTo(7f)
            verticalLineTo(14f)
            lineTo(3f, 18f)
            lineTo(7f, 22f)
            verticalLineTo(19f)
            horizontalLineTo(19f)
            verticalLineTo(13f)
            horizontalLineTo(17f)
            close()
        }
    }
}

private val RepeatOneIcon: ImageVector by lazy {
    vectorIcon("RepeatOne") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
            moveTo(7f, 7f)
            horizontalLineTo(17f)
            verticalLineTo(10f)
            lineTo(21f, 6f)
            lineTo(17f, 2f)
            verticalLineTo(5f)
            horizontalLineTo(5f)
            verticalLineTo(11f)
            horizontalLineTo(7f)
            close()
            moveTo(17f, 17f)
            horizontalLineTo(7f)
            verticalLineTo(14f)
            lineTo(3f, 18f)
            lineTo(7f, 22f)
            verticalLineTo(19f)
            horizontalLineTo(19f)
            verticalLineTo(13f)
            horizontalLineTo(17f)
            close()
            moveTo(13f, 15f)
            verticalLineTo(9f)
            horizontalLineTo(12f)
            lineTo(10f, 10f)
            verticalLineTo(11f)
            horizontalLineTo(11.5f)
            verticalLineTo(15f)
            close()
        }
    }
}

// Mirrors crates/ui/src/palette.rs + Theme::primary_of for dark surfaces.
private fun extractCoverAccent(bitmap: Bitmap): Color? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null

    val bins = 24
    val binWeight = FloatArray(bins)
    val binX = FloatArray(bins)
    val binY = FloatArray(bins)
    val binSat = FloatArray(bins)

    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val stride = (pixels.size / 2000).coerceAtLeast(1)
    var sampled = 0f

    var i = 0
    while (i < pixels.size) {
        val px = pixels[i]
        i += stride
        val alpha = (px ushr 24) and 0xFF
        if (alpha < 128) continue
        sampled += 1f

        val r = ((px ushr 16) and 0xFF) / 255f
        val g = ((px ushr 8) and 0xFF) / 255f
        val b = (px and 0xFF) / 255f

        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) * 0.5f
        val delta = max - min
        if (delta == 0f) continue

        val s = delta / (1f - kotlin.math.abs(2f * l - 1f))
        if (s < 0.14f || l < 0.10f || l > 0.94f) continue

        val hNorm = when (max) {
            r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
            g -> ((b - r) / delta + 2f) / 6f
            else -> ((r - g) / delta + 4f) / 6f
        }
        val idx = (hNorm * bins).toInt().coerceIn(0, bins - 1)
        val weight = s * (0.3f + 0.7f * l)
        val angle = hNorm * (2.0 * PI).toFloat()
        binWeight[idx] += weight
        binX[idx] += cos(angle) * weight
        binY[idx] += sin(angle) * weight
        binSat[idx] += s * weight
    }

    if (sampled <= 0f) return null

    fun binScore(idx: Int): Float =
        binWeight[idx] + (binWeight[(idx + bins - 1) % bins] + binWeight[(idx + 1) % bins]) * 0.5f

    var peak = 0
    var peakScore = -1f
    for (idx in 0 until bins) {
        val sc = binScore(idx)
        if (sc > peakScore) {
            peakScore = sc
            peak = idx
        }
    }
    if (peakScore < (sampled * 0.01f).coerceAtLeast(10f)) return null

    val prev = (peak + bins - 1) % bins
    val next = (peak + 1) % bins
    val w = binWeight[peak] + binWeight[prev] + binWeight[next]
    if (w <= 0f) return null

    val x = binX[peak] + binX[prev] + binX[next]
    val y = binY[peak] + binY[prev] + binY[next]
    val sat = ((binSat[peak] + binSat[prev] + binSat[next]) / w).coerceIn(0.60f, 0.85f)
    val hueDeg = ((atan2(y, x) / (2.0 * PI).toFloat()).let { if (it < 0f) it + 1f else it }) * 360f

    return Color.hsl(hue = hueDeg, saturation = sat, lightness = 0.72f)
}

@Composable
internal fun NowPlayingScreen(
    state: NowPlayingState,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    ambientBackdrop: Boolean,
    dynamicAccent: Boolean,
    showTimeLeft: Boolean,
    keepScreenOn: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var isSeeking by remember { mutableStateOf(false) }
    var sliderFraction by remember { mutableFloatStateOf(0f) }
    var targetAccent by remember { mutableStateOf(SonoraProgressBar) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsState by remember(state.mediaId) { mutableStateOf<LyricsUiState>(LyricsUiState.Idle) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        label = "nowPlayingDragOffset",
    )

    DisposableEffect(view, keepScreenOn) {
        val previous = view.keepScreenOn
        if (keepScreenOn) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previous
        }
    }

    val coverScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.94f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "coverPauseScale",
    )

    val safeDuration = durationMs.coerceAtLeast(0L)
    val clampedPosition = positionMs.coerceIn(0L, safeDuration)

    LaunchedEffect(state.mediaId, showLyrics) {
        if (!showLyrics) return@LaunchedEffect
        if (lyricsState is LyricsUiState.Loaded || lyricsState is LyricsUiState.NotFound) {
            return@LaunchedEffect
        }
        lyricsState = LyricsUiState.Loading
        val durationSecs = (safeDuration / 1000L).coerceAtLeast(0L).toULong()
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                fetchLyrics(
                    title = state.title,
                    artist = state.artist,
                    album = state.album.ifBlank { null },
                    durationSecs = durationSecs,
                )
            }.getOrNull()
        }
        lyricsState = if (fetched != null && fetched.lines.isNotEmpty()) {
            LyricsUiState.Loaded(fetched)
        } else {
            LyricsUiState.NotFound
        }
    }

    LaunchedEffect(state.artworkUri, dynamicAccent) {
        val uri = state.artworkUri
        if (!dynamicAccent || uri == null) {
            targetAccent = SonoraProgressBar
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .size(64)
                    .allowHardware(false)
                    .build()
                val result = Coil.imageLoader(context).execute(request) as? SuccessResult
                val bitmap = (result?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                extractCoverAccent(bitmap)
            }.getOrNull()
        }
        targetAccent = extracted ?: SonoraProgressBar
    }

    val accentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 320),
        label = "coverAccent",
    )

    val liveFraction = if (safeDuration > 0L) {
        clampedPosition.toFloat() / safeDuration.toFloat()
    } else {
        0f
    }

    LaunchedEffect(liveFraction, isSeeking) {
        if (!isSeeking) {
            sliderFraction = liveFraction
        }
    }

    val displayedPositionMs = if (isSeeking) {
        (sliderFraction * safeDuration).toLong()
    } else {
        clampedPosition
    }

    val endClockText = if (showTimeLeft && safeDuration > 0L) {
        "-${formatDuration((safeDuration - displayedPositionMs).coerceAtLeast(0L))}"
    } else {
        formatDuration(safeDuration)
    }

    BackHandler(onBack = onDismiss)

    // Root container intentionally has NO clickable() so empty space never triggers a ripple.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
            .background(SonoraBg)
            .pointerInput(onDismiss) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val touchSlop = viewConfiguration.touchSlop
                    var pendingDrag = 0f
                    var draggingSheet = false
                    var totalDrag = 0f
                    val completed = verticalDrag(down.id) { change ->
                        if (change.isConsumed) return@verticalDrag
                        val delta = change.positionChange().y
                        if (!draggingSheet) {
                            pendingDrag += delta
                            if (pendingDrag > touchSlop) {
                                draggingSheet = true
                                totalDrag = (pendingDrag - touchSlop).coerceAtLeast(0f)
                                dragOffsetY = totalDrag
                                change.consume()
                            } else if (pendingDrag < -touchSlop) {
                                return@verticalDrag
                            }
                        } else {
                            totalDrag = (totalDrag + delta).coerceAtLeast(0f)
                            dragOffsetY = totalDrag
                            change.consume()
                        }
                    }
                    if (completed && draggingSheet && totalDrag > 180f) {
                        dragOffsetY = 0f
                        onDismiss()
                    } else {
                        dragOffsetY = 0f
                    }
                }
            },
    ) {
        if (ambientBackdrop) {
            Crossfade(
                targetState = state.artworkUri,
                animationSpec = tween(durationMillis = 480),
                label = "ambientBackdrop",
                modifier = Modifier.fillMaxSize(),
            ) { artworkUri ->
                if (artworkUri != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artworkUri)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(72.dp)
                            .alpha(0.36f),
                    )
                }
            }

            // Deep vignette overlay matches Sonora ambient backdrop readability.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                SonoraBg.copy(alpha = 0.62f),
                                SonoraBg.copy(alpha = 0.74f),
                                SonoraBg.copy(alpha = 0.90f),
                                SonoraBg.copy(alpha = 0.98f),
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = ChevronDownIcon,
                        contentDescription = "Collapse player",
                        tint = SonoraTextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (showLyrics) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                        )
                        .then(
                            if (showLyrics) {
                                Modifier.border(1.dp, accentColor.copy(alpha = 0.35f), CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showLyrics = !showLyrics },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LyricsIcon,
                        contentDescription = if (showLyrics) "Show artwork" else "Show lyrics",
                        tint = if (showLyrics) accentColor else SonoraTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Single centered deck column guarantees title/artist, seek bar, and controls
            // align edge-to-edge with the square cover / lyrics viewport.
            Column(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                ) {
                    Crossfade(
                        targetState = showLyrics,
                        animationSpec = tween(durationMillis = 240),
                        label = "coverOrLyrics",
                        modifier = Modifier.fillMaxSize(),
                    ) { lyricsVisible ->
                        if (!lyricsVisible) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = coverScale
                                        scaleY = coverScale
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                                shadowElevation = 24.dp,
                            ) {
                                AlbumArt(
                                    uri = state.artworkUri,
                                    modifier = Modifier.fillMaxSize(),
                                    cornerRadius = 12.dp,
                                    iconSize = 84.dp,
                                    isActive = true,
                                )
                            }
                        } else {
                            LyricsDeck(
                                state = lyricsState,
                                positionMs = clampedPosition,
                                onSeekTo = onSeekTo,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                SonoraScrubber(
                    fraction = sliderFraction.coerceIn(0f, 1f),
                    enabled = safeDuration > 0L,
                    isSeeking = isSeeking,
                    accentColor = accentColor,
                    onSeekStartOrUpdate = { value ->
                        isSeeking = true
                        sliderFraction = value
                    },
                    onSeekCommit = {
                        if (safeDuration > 0L) {
                            onSeekTo((sliderFraction * safeDuration).toLong())
                        }
                        isSeeking = false
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration(displayedPositionMs),
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = SonoraTextSecondary,
                    )
                    Text(
                        text = endClockText,
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = SonoraTextSecondary,
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = ShuffleIcon,
                                contentDescription = "Shuffle",
                                tint = if (shuffleEnabled) accentColor else SonoraTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            if (shuffleEnabled) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = SkipPreviousIcon,
                            contentDescription = "Previous track",
                            tint = SonoraTextPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    // Frosted ghost play/pause control matching fullscreen transport in views/shared/transport.rs.
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onTogglePlayPause,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) PauseIcon else PlayIcon,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = SonoraTextPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = SkipNextIcon,
                            contentDescription = "Next track",
                            tint = SonoraTextPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) {
                                    RepeatOneIcon
                                } else {
                                    RepeatIcon
                                },
                                contentDescription = "Repeat",
                                tint = if (repeatActive) accentColor else SonoraTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            if (repeatActive) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.75f))
        }
    }
}

@Composable
private fun LyricsDeck(
    state: LyricsUiState,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
) {
    when (state) {
        LyricsUiState.Idle,
        LyricsUiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Searching lyrics...",
                    fontSize = 14.sp,
                    color = SonoraTextSecondary,
                )
            }
        }

        LyricsUiState.NotFound -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No lyrics found",
                    fontSize = 14.sp,
                    color = SonoraTextSecondary,
                )
            }
        }

        is LyricsUiState.Loaded -> {
            val data = state.data
            val listState = rememberLazyListState()
            val activeIndex = remember(data, positionMs) {
                if (!data.isSynced || data.lines.isEmpty()) {
                    -1
                } else {
                    var found = -1
                    for (i in data.lines.indices) {
                        if (data.lines[i].timeMs.toLong() <= positionMs + 150L) {
                            found = i
                        } else {
                            break
                        }
                    }
                    found
                }
            }

            LaunchedEffect(activeIndex, data) {
                if (activeIndex >= 0) {
                    val viewportHeight = listState.layoutInfo.viewportSize.height
                    val offset = if (viewportHeight > 0) -(viewportHeight / 3) else 0
                    listState.animateScrollToItem(index = activeIndex, scrollOffset = offset)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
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
                contentPadding = PaddingValues(vertical = 44.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(data.lines) { index, line ->
                    val isActive = data.isSynced && index == activeIndex
                    val targetColor = when {
                        !data.isSynced -> SonoraTextPrimary.copy(alpha = 0.84f)
                        isActive -> SonoraTextPrimary
                        else -> SonoraTextMuted.copy(alpha = 0.48f)
                    }
                    val lineColor by animateColorAsState(
                        targetValue = targetColor,
                        animationSpec = tween(durationMillis = 220),
                        label = "lyricLineColor",
                    )
                    val lineScale by animateFloatAsState(
                        targetValue = if (isActive) 1.05f else 1.0f,
                        animationSpec = tween(durationMillis = 220),
                        label = "lyricLineScale",
                    )
                    Text(
                        text = line.text,
                        fontSize = 18.sp,
                        lineHeight = 25.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = lineColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = lineScale
                                scaleY = lineScale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .then(
                                if (data.isSynced) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        onSeekTo(line.timeMs.toLong())
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SonoraScrubber(
    fraction: Float,
    enabled: Boolean,
    isSeeking: Boolean,
    accentColor: Color,
    onSeekStartOrUpdate: (Float) -> Unit,
    onSeekCommit: () -> Unit,
) {
    val barThickness by animateDpAsState(
        targetValue = if (isSeeking) 6.dp else 3.dp,
        animationSpec = tween(durationMillis = 140),
        label = "scrubberThickness",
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
                .height(8.dp),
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
            val fillWidth = (size.width * fraction).coerceIn(0f, size.width)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, y),
                    size = Size(fillWidth, h),
                    cornerRadius = corner,
                )
            }
        }
    }
}
