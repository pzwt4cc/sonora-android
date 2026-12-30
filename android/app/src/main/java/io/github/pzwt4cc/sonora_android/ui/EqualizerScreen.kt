package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.i18n.EqStrings
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.eqStringsFor

import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import io.github.pzwt4cc.sonora_android.player.AudioRouteDevice
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import io.github.pzwt4cc.sonora_android.player.AudioSignalStatus
import io.github.pzwt4cc.sonora_android.player.AudioRouteMonitor
import io.github.pzwt4cc.sonora_android.player.PlaybackService
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import uniffi.sonora_ffi.EqFilterRecord
import uniffi.sonora_ffi.EqPresetItem
import uniffi.sonora_ffi.EqResponsePoint
import uniffi.sonora_ffi.EqStateSnapshot
import uniffi.sonora_ffi.SonoraException
import uniffi.sonora_ffi.eqAddFilter
import uniffi.sonora_ffi.eqDeleteProfile
import uniffi.sonora_ffi.eqExportApo
import uniffi.sonora_ffi.eqGetPresets
import uniffi.sonora_ffi.eqGetState
import uniffi.sonora_ffi.eqImportApo
import uniffi.sonora_ffi.eqMoveGraphNode
import uniffi.sonora_ffi.eqRedo
import uniffi.sonora_ffi.eqRemoveFilter
import uniffi.sonora_ffi.eqRenameProfile
import uniffi.sonora_ffi.eqSaveProfileAs
import uniffi.sonora_ffi.eqSelectPreset
import uniffi.sonora_ffi.eqSelectProfile
import uniffi.sonora_ffi.eqSetAdvanced
import uniffi.sonora_ffi.eqSetEnabled
import uniffi.sonora_ffi.eqSetLimiter
import uniffi.sonora_ffi.eqSetPreamp
import uniffi.sonora_ffi.eqSetTone
import uniffi.sonora_ffi.eqUndo
import uniffi.sonora_ffi.EqAnalyzerLevel
import uniffi.sonora_ffi.EqDeviceRuleItem
import uniffi.sonora_ffi.EqMeterSnapshot
import uniffi.sonora_ffi.eqGetAnalyzerLevels
import uniffi.sonora_ffi.eqLowerPreamp
import uniffi.sonora_ffi.eqPollMeter
import uniffi.sonora_ffi.eqRemoveDeviceRule
import uniffi.sonora_ffi.eqResetMeter
import uniffi.sonora_ffi.eqSetAnalyzerWatching
import uniffi.sonora_ffi.eqSetDeviceRule
import uniffi.sonora_ffi.eqUpdateFilter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private const val GRAPH_MIN_HZ = 20.0
private const val GRAPH_MAX_HZ = 20_000.0
private const val FILTER_MIN_HZ = 10.0
private const val FILTER_MAX_HZ = 24_000.0
private const val MIN_Q = 0.05
private const val MAX_Q = 50.0
private const val MIN_OCT = 0.01
private const val MAX_OCT = 6.0
private const val SPECTRUM_FLOOR_DB = -90f
private const val SPECTRUM_CEIL_DB = 0f
private const val SPECTRUM_RISE_NS = 700_000_000f
private const val SPECTRUM_GLIDE_NS = 16_000_000f
private const val METER_RANGE_MIN = -48f
private const val METER_RANGE_MAX = 6f
private const val SLIGHT_OVERLOAD_DB = 0.05

private val EqFfiDispatcher = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "sonora-eq-ffi").apply { isDaemon = true }
}.asCoroutineDispatcher()
private val EqWatchScope = CoroutineScope(SupervisorJob() + EqFfiDispatcher)

private data class PendingGraphMove(
    val index: Int,
    val frequencyHz: Double,
    val targetDb: Double,
    val firstStep: Boolean,
)

private val FILTER_KIND_IDS = listOf(
    "peak",
    "low-shelf",
    "high-shelf",
    "low-pass",
    "high-pass",
    "notch",
    "band-pass",
    "all-pass",
)

private sealed interface NumberEditTarget {
    data class Preamp(val initial: Double) : NumberEditTarget
    data class FilterFrequency(val index: Int, val initial: Double) : NumberEditTarget
    data class FilterGain(val index: Int, val initial: Double) : NumberEditTarget
    data class FilterWidth(val index: Int, val initial: Double, val isOctaves: Boolean) : NumberEditTarget
}

private sealed interface ProfileDialogMode {
    data object SaveAs : ProfileDialogMode
    data class Rename(val index: Int, val currentName: String) : ProfileDialogMode
}

@Composable
internal fun EqualizerScreen(
    dataDir: String,
    onBack: () -> Unit,
    onStateUpdated: ((Boolean) -> Unit)? = null,
    isPlaying: Boolean = true,
) {
    val context = LocalContext.current
    val appStrings = LocalAppStrings.current
    val eqStrings = remember(appStrings.localeTag) { eqStringsFor(appStrings.localeTag) }
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<EqStateSnapshot?>(null) }
    var presets by remember { mutableStateOf<List<EqPresetItem>>(emptyList()) }
    var selectedNodeIndex by remember { mutableStateOf<Int?>(null) }
    var isDraggingGraph by remember { mutableStateOf(false) }
    var lockedGraphSpan by remember { mutableFloatStateOf(6f) }

    var meter by remember {
        mutableStateOf(
            EqMeterSnapshot(
                levelDb = -120f,
                peakDb = -120f,
                overloadDb = null,
                overloadFixable = false,
            ),
        )
    }
    val analyzerHolder = remember { AnalyzerRenderHolder() }

    var showSoundPicker by remember { mutableStateOf(false) }
    var profileDialog by remember { mutableStateOf<ProfileDialogMode?>(null) }
    var kindPickerFilterIndex by remember { mutableStateOf<Int?>(null) }
    var numberEditTarget by remember { mutableStateOf<NumberEditTarget?>(null) }

    var selectedRuleDevice by remember { mutableStateOf<RuleDeviceChoice?>(null) }
    var selectedRuleSound by remember { mutableStateOf<RuleSoundChoice?>(null) }
    var showRuleDevicePicker by remember { mutableStateOf(false) }
    var showRuleSoundPicker by remember { mutableStateOf(false) }

    val s5 = remember(appStrings.localeTag) { stage5StringsFor(appStrings.localeTag) }
    val signalStatus by PlaybackService.audioSignalStatus.collectAsState()
    val activeRouteDevice by AudioRouteMonitor.currentDevice.collectAsState()
    val connectedRouteDevices by AudioRouteMonitor.connectedDevices.collectAsState()
    val routeAppliedSnapshot by AudioRouteMonitor.appliedSnapshot.collectAsState()

    LaunchedEffect(dataDir) {
        AudioRouteMonitor.ensureStarted(context, dataDir)
        val loaded = withContext(Dispatchers.IO) {
            eqResetMeter(dataDir)
            eqGetState(dataDir) to eqGetPresets()
        }
        state = loaded.first
        presets = loaded.second
        onStateUpdated?.invoke(loaded.first.enabled)
    }

    LaunchedEffect(routeAppliedSnapshot) {
        val updated = routeAppliedSnapshot ?: return@LaunchedEffect
        state = updated
        onStateUpdated?.invoke(updated.enabled)
        selectedNodeIndex = null
    }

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
    val analyzerActive = isPlaying && isLifecycleStarted

    DisposableEffect(dataDir, analyzerActive) {
        if (analyzerActive) {
            EqWatchScope.launch { runCatching { eqSetAnalyzerWatching(dataDir, true) } }
        }
        onDispose {
            EqWatchScope.launch { runCatching { eqSetAnalyzerWatching(dataDir, false) } }
        }
    }

    LaunchedEffect(dataDir, analyzerActive) {
        if (!analyzerActive) {
            analyzerHolder.pushSample(emptyList(), 0L)
            meter = EqMeterSnapshot(-120f, -120f, null, false)
            return@LaunchedEffect
        }
        while (isActive) {
            val polled = withContext(Dispatchers.IO) {
                eqGetAnalyzerLevels(dataDir) to eqPollMeter(dataDir)
            }
            analyzerHolder.pushSample(polled.first, System.nanoTime())
            meter = polled.second
            delay(33L)
        }
    }

    BackHandler {
        onBack()
    }

    fun applyState(next: EqStateSnapshot) {
        state = next
        onStateUpdated?.invoke(next.enabled)
        val idx = selectedNodeIndex
        if (idx != null && idx >= next.filters.size) {
            selectedNodeIndex = null
        }
    }

    fun runAsync(block: () -> EqStateSnapshot) {
        scope.launch {
            val next = withContext(Dispatchers.IO) { block() }
            applyState(next)
        }
    }

    val current = state
    val soundLabel = remember(current, eqStrings) {
        val presetId = current?.matchingPresetId
        when {
            current == null -> eqStrings.presetFlat
            current.activeProfileName.isNotEmpty() -> current.activeProfileName
            presetId != null -> eqStrings.presetName(presetId)
            else -> eqStrings.custom
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_chevron_left),
                        contentDescription = appStrings.back,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = eqStrings.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (current != null) {
                    IconButton(
                        enabled = current.canUndo,
                        onClick = { runAsync { eqUndo(dataDir) } },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_undo),
                            contentDescription = null,
                            tint = if (current.canUndo) SonoraTextPrimary else SonoraTextMuted.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        enabled = current.canRedo,
                        onClick = { runAsync { eqRedo(dataDir) } },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_redo),
                            contentDescription = null,
                            tint = if (current.canRedo) SonoraTextPrimary else SonoraTextMuted.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Switch(
                        checked = current.enabled,
                        onCheckedChange = { on -> runAsync { eqSetEnabled(dataDir, on) } },
                        colors = eqSwitchColors(),
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }

            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

            if (current != null) {
                val pendingGraphMove = remember { AtomicReference<PendingGraphMove?>(null) }
                var graphDragJob by remember { mutableStateOf<Job?>(null) }
                val pendingToneGlide = remember { AtomicReference<Pair<Double, Double>?>(null) }
                var toneDragJob by remember { mutableStateOf<Job?>(null) }
                val pendingPreampDrag = remember { AtomicReference<Double?>(null) }
                var preampDragJob by remember { mutableStateOf<Job?>(null) }
                val activeSpan = if (isDraggingGraph) lockedGraphSpan else current.recommendedSpan
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SonoraPopover,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { showSoundPicker = true },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MiniCurveSketch(
                                        points = current.responsePoints,
                                        enabled = current.enabled,
                                        modifier = Modifier
                                            .width(38.dp)
                                            .height(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = eqStrings.sound,
                                            fontSize = 11.sp,
                                            color = SonoraTextMuted,
                                        )
                                        Text(
                                            text = soundLabel,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = SonoraTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_chevron_down),
                                        contentDescription = null,
                                        tint = SonoraTextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SonoraSurface)
                                    .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ModeTabPill(
                                    label = eqStrings.simple,
                                    selected = !current.advanced,
                                    onClick = { runAsync { eqSetAdvanced(dataDir, false) } },
                                    modifier = Modifier.weight(1f),
                                )
                                ModeTabPill(
                                    label = eqStrings.advanced,
                                    selected = current.advanced,
                                    onClick = { runAsync { eqSetAdvanced(dataDir, true) } },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = SonoraSurface,
                                border = BorderStroke(1.dp, SonoraBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { profileDialog = ProfileDialogMode.SaveAs },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 42.dp)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = eqStrings.saveAs,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SonoraTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SonoraPopover,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = eqStrings.graphTitle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SonoraTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = SonoraSurface,
                                    border = BorderStroke(1.dp, SonoraBorder),
                                ) {
                                    Text(
                                        text = "${formatKhz(current.sampleRate)} · ${formatSignedDb(current.resolvedPreampDb, eqStrings.unitDb)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SonoraTextSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }

                            EqualizerResponseCanvas(
                                state = current,
                                span = activeSpan,
                                selectedNodeIndex = selectedNodeIndex,
                                enabled = current.enabled,
                                eqStrings = eqStrings,
                                analyzerHolder = analyzerHolder,
                                analyzerActive = analyzerActive,
                                onSelectNode = { idx ->
                                    selectedNodeIndex = idx
                                },
                                onDragStart = { idx ->
                                    selectedNodeIndex = idx
                                    lockedGraphSpan = current.recommendedSpan
                                    isDraggingGraph = true
                                },
                                onDragMove = { idx, freqHz, targetDb, firstStep ->
                                    val prev = pendingGraphMove.getAndSet(
                                        PendingGraphMove(idx, freqHz, targetDb, firstStep),
                                    )
                                    if (firstStep && prev != null && !prev.firstStep) {
                                        // Preserve recordHistory=true if coalescing skipped the first frame.
                                        pendingGraphMove.compareAndSet(
                                            PendingGraphMove(idx, freqHz, targetDb, false),
                                            PendingGraphMove(idx, freqHz, targetDb, true),
                                        )
                                    }
                                    if (graphDragJob?.isActive != true) {
                                        graphDragJob = scope.launch {
                                            while (true) {
                                                val req = pendingGraphMove.getAndSet(null) ?: break
                                                val updated = withContext(EqFfiDispatcher) {
                                                    runCatching {
                                                        eqMoveGraphNode(
                                                            dataDir = dataDir,
                                                            index = req.index.toUInt(),
                                                            frequencyHz = req.frequencyHz,
                                                            targetDb = req.targetDb,
                                                            span = lockedGraphSpan,
                                                            recordHistory = req.firstStep,
                                                            persist = false,
                                                        )
                                                    }.getOrNull()
                                                }
                                                if (updated != null) {
                                                    applyState(updated)
                                                }
                                            }
                                        }
                                    }
                                },
                                onDragEnd = { idx, lastFreqHz, lastTargetDb ->
                                    isDraggingGraph = false
                                    pendingGraphMove.set(null)
                                    scope.launch {
                                        graphDragJob?.join()
                                        val updated = withContext(EqFfiDispatcher) {
                                            runCatching {
                                                eqMoveGraphNode(
                                                    dataDir = dataDir,
                                                    index = idx.toUInt(),
                                                    frequencyHz = lastFreqHz,
                                                    targetDb = lastTargetDb,
                                                    span = lockedGraphSpan,
                                                    recordHistory = false,
                                                    persist = true,
                                                )
                                            }.getOrNull()
                                        }
                                        if (updated != null) {
                                            applyState(updated)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(216.dp),
                            )
                            OutputMeterStrip(
                                meter = meter,
                                eqStrings = eqStrings,
                                onLowerPreamp = { runAsync { eqLowerPreamp(dataDir) } },
                            )
                            SignalPathStrip(
                                signalStatus = signalStatus,
                                eqEnabled = current.enabled,
                                normalisationEnabled = current.normalised,
                                outputDeviceName = activeRouteDevice?.name,
                                s5 = s5,
                            )
                        }
                    }

                    if (!current.advanced) {
                        SimpleToneSection(
                            state = current,
                            eqStrings = eqStrings,
                            onGlideTone = { b, t ->
                                pendingToneGlide.set(b to t)
                                if (toneDragJob?.isActive != true) {
                                    toneDragJob = scope.launch {
                                        while (true) {
                                            val req = pendingToneGlide.getAndSet(null) ?: break
                                            val next = withContext(EqFfiDispatcher) {
                                                runCatching {
                                                    eqSetTone(
                                                        dataDir = dataDir,
                                                        bass = req.first,
                                                        treble = req.second,
                                                        glide = true,
                                                        persist = false,
                                                    )
                                                }.getOrNull()
                                            }
                                            if (next != null) {
                                                applyState(next)
                                            }
                                        }
                                    }
                                }
                            },
                            onCommitTone = { b, t ->
                                pendingToneGlide.set(null)
                                scope.launch {
                                    toneDragJob?.join()
                                    val next = withContext(EqFfiDispatcher) {
                                        runCatching {
                                            eqSetTone(
                                                dataDir = dataDir,
                                                bass = b,
                                                treble = t,
                                                glide = false,
                                                persist = true,
                                            )
                                        }.getOrNull()
                                    }
                                    if (next != null) {
                                        applyState(next)
                                    }
                                }
                            },
                        )
                    } else {
                        PreampSection(
                            state = current,
                            eqStrings = eqStrings,
                            onSetAuto = { auto ->
                                pendingPreampDrag.set(null)
                                scope.launch {
                                    preampDragJob?.join()
                                    val result = withContext(EqFfiDispatcher) {
                                        runCatching {
                                            eqSetPreamp(dataDir, auto, current.manualPreampDb)
                                        }
                                    }
                                    result.onSuccess(::applyState)
                                }
                            },
                            onDragManual = { db ->
                                pendingPreampDrag.set(db)
                                if (preampDragJob?.isActive != true) {
                                    preampDragJob = scope.launch {
                                        while (true) {
                                            val targetDb = pendingPreampDrag.getAndSet(null) ?: break
                                            val next = withContext(EqFfiDispatcher) {
                                                runCatching {
                                                    eqSetPreamp(dataDir, false, targetDb)
                                                }.getOrNull()
                                            }
                                            if (next != null) {
                                                applyState(next)
                                            }
                                        }
                                    }
                                }
                            },
                            onEditManualNumber = {
                                numberEditTarget = NumberEditTarget.Preamp(current.manualPreampDb)
                            },
                            onToggleLimiter = { enabled ->
                                runAsync { eqSetLimiter(dataDir, enabled) }
                            },
                        )

                        FiltersSection(
                            state = current,
                            selectedIndex = selectedNodeIndex,
                            eqStrings = eqStrings,
                            onSelectFilter = { idx ->
                                selectedNodeIndex = if (selectedNodeIndex == idx) null else idx
                            },
                            onAddFilter = {
                                scope.launch {
                                    val added = withContext(Dispatchers.IO) {
                                        runCatching {
                                            eqAddFilter(dataDir, "peak", 1_000.0, 0.0, 1.0, false)
                                        }
                                    }
                                    added.onSuccess { next ->
                                        applyState(next)
                                        selectedNodeIndex = (next.filters.size - 1).coerceAtLeast(0)
                                    }
                                }
                            },
                            onRemoveFilter = { idx ->
                                val selected = selectedNodeIndex
                                if (selected == idx) {
                                    selectedNodeIndex = null
                                } else if (selected != null && selected > idx) {
                                    selectedNodeIndex = selected - 1
                                }
                                runAsync { eqRemoveFilter(dataDir, idx.toUInt()) }
                            },
                            onOpenKindPicker = { idx ->
                                kindPickerFilterIndex = idx
                            },
                            onOpenFrequencyEditor = { idx, freq ->
                                numberEditTarget = NumberEditTarget.FilterFrequency(idx, freq)
                            },
                            onOpenGainEditor = { idx, gain ->
                                numberEditTarget = NumberEditTarget.FilterGain(idx, gain)
                            },
                            onOpenWidthEditor = { idx, width, isOct ->
                                numberEditTarget = NumberEditTarget.FilterWidth(idx, width, isOct)
                            },
                            onLiveUpdateFilter = { idx, f, freq, gain, width, isOct, enabled, firstStep, persist ->
                                if (persist) {
                                    runAsync {
                                        eqUpdateFilter(
                                            dataDir = dataDir,
                                            index = idx.toUInt(),
                                            kindId = f.kindId,
                                            frequency = freq,
                                            gain = gain,
                                            widthValue = width,
                                            isOctaves = isOct,
                                            enabled = enabled,
                                            glide = true,
                                            persist = true,
                                            recordHistory = false,
                                        )
                                    }
                                } else {
                                    runCatching {
                                        eqUpdateFilter(
                                            dataDir = dataDir,
                                            index = idx.toUInt(),
                                            kindId = f.kindId,
                                            frequency = freq,
                                            gain = gain,
                                            widthValue = width,
                                            isOctaves = isOct,
                                            enabled = enabled,
                                            glide = true,
                                            persist = false,
                                            recordHistory = firstStep,
                                        )
                                    }.onSuccess(::applyState)
                                }
                            },
                        )

                        val importApoText: (String, String) -> Unit = { profileName, text ->
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching { eqImportApo(dataDir, profileName, text) }
                                }
                                res.onSuccess { imported ->
                                    applyState(imported.state)
                                    Toast.makeText(
                                        context,
                                        imported.state.activeProfileName,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }.onFailure { err ->
                                    val msg = if (err is SonoraException.Parse && err.reason == "import-too-large") {
                                        eqStrings.importTooLargeToast
                                    } else {
                                        eqStrings.importNothingToast
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        val importApoFileLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument(),
                        ) { uri ->
                            if (uri == null) return@rememberLauncherForActivityResult
                            scope.launch {
                                val loaded = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val maxApoBytes = 1024 * 1024
                                        val content = context.contentResolver.openInputStream(uri)?.use { input ->
                                            val out = java.io.ByteArrayOutputStream()
                                            val buf = ByteArray(8 * 1024)
                                            var total = 0
                                            while (true) {
                                                val n = input.read(buf)
                                                if (n <= 0) break
                                                total += n
                                                if (total > maxApoBytes) error("APO file too large")
                                                out.write(buf, 0, n)
                                            }
                                            out.toString(Charsets.UTF_8.name())
                                        }.orEmpty()
                                        val fileName = uri.lastPathSegment
                                            ?.substringAfterLast('/')
                                            ?.substringBeforeLast('.')
                                            ?.takeIf { it.isNotBlank() }
                                            ?: "APO"
                                        fileName to content
                                    }.getOrNull()
                                }
                                if (loaded == null || loaded.second.isBlank()) {
                                    Toast.makeText(context, eqStrings.importNothingToast, Toast.LENGTH_SHORT).show()
                                } else {
                                    importApoText(loaded.first, loaded.second)
                                }
                            }
                        }
                        val exportApoFileLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.CreateDocument("text/plain"),
                        ) { uri ->
                            if (uri == null) return@rememberLauncherForActivityResult
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val apo = eqExportApo(dataDir)
                                        context.contentResolver.openOutputStream(uri)?.use { out ->
                                            out.write(apo.toByteArray(Charsets.UTF_8))
                                        }
                                        true
                                    }.getOrDefault(false)
                                }
                                if (ok) {
                                    Toast.makeText(context, s5.apoFileExported, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        TransferSection(
                            s5 = s5,
                            onImportFile = { importApoFileLauncher.launch(arrayOf("text/plain", "*/*")) },
                            onExportFile = {
                                val safeName = current.activeProfileName
                                    .replace(SAFE_PROFILE_NAME_REGEX, "_")
                                    .trim()
                                    .ifBlank { "sonora_eq" }
                                exportApoFileLauncher.launch("$safeName.txt")
                            },
                            onImportClipboard = {
                                val clip = clipboard?.primaryClip
                                val text = if (clip != null && clip.itemCount > 0) {
                                    clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                                } else {
                                    ""
                                }
                                if (text.isBlank()) {
                                    Toast.makeText(context, eqStrings.pasteEmptyToast, Toast.LENGTH_SHORT).show()
                                } else {
                                    importApoText("APO", text)
                                }
                            },
                            onExportClipboard = {
                                scope.launch {
                                    val apo = withContext(Dispatchers.IO) { eqExportApo(dataDir) }
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("APO EQ", apo))
                                    Toast.makeText(context, eqStrings.copiedToast, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }

                    DeviceRulesSection(
                        state = current,
                        presets = presets,
                        activeDevice = activeRouteDevice,
                        connectedDevices = connectedRouteDevices,
                        selectedDevice = selectedRuleDevice,
                        selectedSound = selectedRuleSound,
                        eqStrings = eqStrings,
                        onOpenDevicePicker = { showRuleDevicePicker = true },
                        onOpenSoundPicker = { showRuleSoundPicker = true },
                        onAddRule = { dev, sound ->
                            selectedRuleDevice = null
                            selectedRuleSound = null
                            runAsync {
                                eqSetDeviceRule(
                                    dataDir = dataDir,
                                    deviceId = dev.deviceId,
                                    deviceName = dev.deviceName,
                                    soundPresetId = sound.presetId,
                                    soundProfileName = sound.profileName,
                                )
                            }
                        },
                        onRemoveRule = { deviceId ->
                            runAsync { eqRemoveDeviceRule(dataDir, deviceId) }
                        },
                    )
                }
            }
        }
    }

    if (showSoundPicker && current != null) {
        SoundPickerDialog(
            state = current,
            presets = presets,
            eqStrings = eqStrings,
            onSelectPreset = { id ->
                showSoundPicker = false
                selectedNodeIndex = null
                runAsync { eqSelectPreset(dataDir, id) }
            },
            onSelectProfile = { index ->
                showSoundPicker = false
                selectedNodeIndex = null
                runAsync { eqSelectProfile(dataDir, index.toUInt()) }
            },
            onRenameProfile = { index, name ->
                showSoundPicker = false
                profileDialog = ProfileDialogMode.Rename(index, name)
            },
            onDeleteProfile = { index ->
                runAsync { eqDeleteProfile(dataDir, index.toUInt()) }
            },
            onDismiss = { showSoundPicker = false },
        )
    }

    profileDialog?.let { mode ->
        ProfileNameDialog(
            mode = mode,
            eqStrings = eqStrings,
            confirmLabel = appStrings.doneAction,
            cancelLabel = appStrings.cancelAction,
            onConfirm = { name ->
                profileDialog = null
                when (mode) {
                    is ProfileDialogMode.SaveAs -> runAsync { eqSaveProfileAs(dataDir, name) }
                    is ProfileDialogMode.Rename -> runAsync { eqRenameProfile(dataDir, mode.index.toUInt(), name) }
                }
            },
            onDismiss = { profileDialog = null },
        )
    }

    val pickerIdx = kindPickerFilterIndex
    if (pickerIdx != null && current != null && pickerIdx in current.filters.indices) {
        val targetFilter = current.filters[pickerIdx]
        FilterKindDialog(
            selectedKindId = targetFilter.kindId,
            eqStrings = eqStrings,
            onSelectKind = { newKindId ->
                kindPickerFilterIndex = null
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            eqUpdateFilter(
                                dataDir = dataDir,
                                index = pickerIdx.toUInt(),
                                kindId = newKindId,
                                frequency = targetFilter.frequency,
                                gain = targetFilter.gain,
                                widthValue = targetFilter.widthValue,
                                isOctaves = targetFilter.isOctaves,
                                enabled = targetFilter.enabled,
                                glide = false,
                                persist = true,
                                recordHistory = true,
                            )
                        }
                    }
                    res.onSuccess(::applyState)
                }
            },
            onDismiss = { kindPickerFilterIndex = null },
        )
    }

    val editTarget = numberEditTarget
    if (editTarget != null && current != null) {
        NumberInputDialog(
            target = editTarget,
            eqStrings = eqStrings,
            confirmLabel = appStrings.doneAction,
            cancelLabel = appStrings.cancelAction,
            onConfirm = { parsed ->
                numberEditTarget = null
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            when (editTarget) {
                                is NumberEditTarget.Preamp -> {
                                    eqSetPreamp(dataDir, false, parsed)
                                }
                                is NumberEditTarget.FilterFrequency -> {
                                    val f = current.filters[editTarget.index]
                                    eqUpdateFilter(
                                        dataDir = dataDir,
                                        index = editTarget.index.toUInt(),
                                        kindId = f.kindId,
                                        frequency = parsed,
                                        gain = f.gain,
                                        widthValue = f.widthValue,
                                        isOctaves = f.isOctaves,
                                        enabled = f.enabled,
                                        glide = false,
                                        persist = true,
                                        recordHistory = true,
                                    )
                                }
                                is NumberEditTarget.FilterGain -> {
                                    val f = current.filters[editTarget.index]
                                    eqUpdateFilter(
                                        dataDir = dataDir,
                                        index = editTarget.index.toUInt(),
                                        kindId = f.kindId,
                                        frequency = f.frequency,
                                        gain = parsed,
                                        widthValue = f.widthValue,
                                        isOctaves = f.isOctaves,
                                        enabled = f.enabled,
                                        glide = false,
                                        persist = true,
                                        recordHistory = true,
                                    )
                                }
                                is NumberEditTarget.FilterWidth -> {
                                    val f = current.filters[editTarget.index]
                                    eqUpdateFilter(
                                        dataDir = dataDir,
                                        index = editTarget.index.toUInt(),
                                        kindId = f.kindId,
                                        frequency = f.frequency,
                                        gain = f.gain,
                                        widthValue = parsed,
                                        isOctaves = f.isOctaves,
                                        enabled = f.enabled,
                                        glide = false,
                                        persist = true,
                                        recordHistory = true,
                                    )
                                }
                            }
                        }
                    }
                    res.onSuccess(::applyState).onFailure {
                        Toast.makeText(context, eqStrings.valueRefusedToast, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { numberEditTarget = null },
        )
    }

    if (showRuleDevicePicker && current != null) {
        RuleDevicePickerDialog(
            rules = current.rules,
            activeDevice = activeRouteDevice,
            connectedDevices = connectedRouteDevices,
            selected = selectedRuleDevice,
            eqStrings = eqStrings,
            onSelect = { choice ->
                selectedRuleDevice = choice
                showRuleDevicePicker = false
            },
            onDismiss = { showRuleDevicePicker = false },
        )
    }

    if (showRuleSoundPicker && current != null) {
        RuleSoundPickerDialog(
            state = current,
            presets = presets,
            selected = selectedRuleSound,
            eqStrings = eqStrings,
            onSelect = { choice ->
                selectedRuleSound = choice
                showRuleSoundPicker = false
            },
            onDismiss = { showRuleSoundPicker = false },
        )
    }
}

@Composable
private fun eqSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = SonoraOnPrimary,
    checkedTrackColor = SonoraPrimary,
    checkedBorderColor = SonoraPrimary,
    uncheckedThumbColor = SonoraTextSecondary,
    uncheckedTrackColor = SonoraMuted,
    uncheckedBorderColor = SonoraBorder,
)

@Composable
private fun ModeTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) SonoraMuted else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniCurveSketch(
    points: List<EqResponsePoint>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minLog = ln(GRAPH_MIN_HZ)
        val logRange = ln(GRAPH_MAX_HZ) - minLog
        val maxSpan = 12f
        val midY = size.height / 2f
        drawLine(
            color = SonoraBorder,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
        )
        val path = Path()
        points.forEachIndexed { i, pt ->
            val x = (((ln(pt.frequency.coerceIn(GRAPH_MIN_HZ, GRAPH_MAX_HZ)) - minLog) / logRange).toFloat() * size.width)
            val normDb = (pt.db.toFloat() / maxSpan).coerceIn(-1f, 1f)
            val y = midY - normDb * (size.height * 0.44f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = if (enabled) SonoraTextPrimary else SonoraTextMuted,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun EqualizerResponseCanvas(
    state: EqStateSnapshot,
    span: Float,
    selectedNodeIndex: Int?,
    enabled: Boolean,
    eqStrings: EqStrings,
    analyzerHolder: AnalyzerRenderHolder,
    analyzerActive: Boolean,
    onSelectNode: (Int?) -> Unit,
    onDragStart: (Int) -> Unit,
    onDragMove: (Int, Double, Double, Boolean) -> Unit,
    onDragEnd: (Int, Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    var analyzerTick by remember { mutableLongStateOf(0L) }
    val spectrumPath = remember { Path() }
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val freqTicks = remember {
        doubleArrayOf(31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
    }
    val labelFreqs = remember {
        listOf(20.0 to "20", 100.0 to "100", 1000.0 to "1k", 10000.0 to "10k", 20000.0 to "20k")
    }

    LaunchedEffect(analyzerHolder, analyzerActive) {
        if (!analyzerActive) {
            analyzerTick++
            return@LaunchedEffect
        }
        while (isActive) {
            var changed = false
            withFrameNanos { nowNanos ->
                changed = analyzerHolder.step(nowNanos)
                if (changed) {
                    analyzerTick = nowNanos
                }
            }
            if (!changed) {
                delay(48L)
            }
        }
    }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 28.dp.toPx() }
    val labelTextSizePx = with(density) { 10.sp.toPx() }
    val currentState by rememberUpdatedState(state)
    val currentSpan by rememberUpdatedState(span)

    val labelPaint = remember(labelTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(175, 165, 165, 165)
            textSize = labelTextSizePx
            typeface = Typeface.DEFAULT
        }
    }
    val preampPaint = remember(labelTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(215, 220, 220, 220)
            textSize = labelTextSizePx
            textAlign = Paint.Align.RIGHT
        }
    }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(Unit) {
                    val leftPad = 30.dp.toPx()
                    val rightPad = 8.dp.toPx()
                    val topPad = 12.dp.toPx()
                    val bottomPad = 20.dp.toPx()
                    val minLog = ln(GRAPH_MIN_HZ)
                    val logRange = ln(GRAPH_MAX_HZ) - minLog

                    fun freqToX(freq: Double, plotW: Float): Float {
                        val t = ((ln(freq.coerceIn(GRAPH_MIN_HZ, GRAPH_MAX_HZ)) - minLog) / logRange).toFloat()
                        return leftPad + t * plotW
                    }

                    fun dbToY(db: Double, plotH: Float, sp: Float): Float {
                        val t = (db.toFloat() / sp).coerceIn(-1.2f, 1.2f)
                        return topPad + plotH * 0.5f - t * (plotH * 0.5f)
                    }

                    fun xToFreq(x: Float, plotW: Float): Double {
                        val t = ((x - leftPad) / plotW).coerceIn(0f, 1f).toDouble()
                        return Math.E.pow(minLog + t * logRange)
                    }

                    fun yToDb(y: Float, plotH: Float, sp: Float): Double {
                        val t = ((topPad + plotH * 0.5f - y) / (plotH * 0.5f)).coerceIn(-1f, 1f)
                        return (t * sp).toDouble()
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val snap = currentState
                        val sp = currentSpan
                        val hit = snap.nodes.minByOrNull { node ->
                            val nx = freqToX(node.frequency, plotW)
                            val ny = dbToY(node.positionDb, plotH, sp)
                            hypot((down.position.x - nx).toDouble(), (down.position.y - ny).toDouble())
                        }?.let { candidate ->
                            val nx = freqToX(candidate.frequency, plotW)
                            val ny = dbToY(candidate.positionDb, plotH, sp)
                            val dist = hypot((down.position.x - nx).toDouble(), (down.position.y - ny).toDouble())
                            if (dist <= hitRadiusPx) candidate else null
                        }

                        if (hit == null) {
                            onSelectNode(null)
                            return@awaitEachGesture
                        }

                        val nodeIdx = hit.index.toInt()
                        onSelectNode(nodeIdx)
                        onDragStart(nodeIdx)
                        var currentX = freqToX(hit.frequency, plotW)
                        var currentY = dbToY(hit.positionDb, plotH, sp)
                        var firstMove = true
                        var moved = false

                        val completed = drag(down.id) { change ->
                            val delta = change.positionChange()
                            if (abs(delta.x) > 0.25f || abs(delta.y) > 0.25f) {
                                moved = true
                                currentX = (currentX + delta.x).coerceIn(leftPad, leftPad + plotW)
                                currentY = (currentY + delta.y).coerceIn(topPad, topPad + plotH)
                                val nextFreq = xToFreq(currentX, plotW)
                                val nextDb = if (hit.gainAdjustable) yToDb(currentY, plotH, currentSpan) else hit.positionDb
                                onDragMove(nodeIdx, nextFreq, nextDb, firstMove)
                                firstMove = false
                            }
                            change.consume()
                        }

                        val finalFreq = if (moved) xToFreq(currentX, plotW) else hit.frequency
                        val finalDb = if (moved && hit.gainAdjustable) yToDb(currentY, plotH, currentSpan) else hit.positionDb
                        if (completed || moved) {
                            onDragEnd(nodeIdx, finalFreq, finalDb)
                        } else {
                            onDragEnd(nodeIdx, hit.frequency, hit.positionDb)
                        }
                    }
                },
        ) {
            val leftPad = 30.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 12.dp.toPx()
            val bottomPad = 20.dp.toPx()
            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val minLog = ln(GRAPH_MIN_HZ)
            val logRange = ln(GRAPH_MAX_HZ) - minLog

            fun freqToX(freq: Double): Float {
                val t = ((ln(freq.coerceIn(GRAPH_MIN_HZ, GRAPH_MAX_HZ)) - minLog) / logRange).toFloat()
                return leftPad + t * plotW
            }

            fun dbToY(db: Double): Float {
                val t = (db.toFloat() / span)
                return topPad + plotH * 0.5f - t * (plotH * 0.5f)
            }

            for (f in freqTicks) {
                val x = freqToX(f)
                drawLine(
                    color = SonoraRowDivider.copy(alpha = 0.45f),
                    start = Offset(x, topPad),
                    end = Offset(x, topPad + plotH),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }

            val dbTicks = listOf(-span, -span / 2f, 0f, span / 2f, span)
            for (db in dbTicks) {
                val y = dbToY(db.toDouble())
                val isZero = db == 0f
                drawLine(
                    color = if (isZero) SonoraTextSecondary.copy(alpha = 0.35f) else SonoraRowDivider.copy(alpha = 0.45f),
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotW, y),
                    strokeWidth = if (isZero) 1.dp.toPx() else 0.8.dp.toPx(),
                )
                if (db == span || db == 0f || db == -span) {
                    val text = if (db > 0f) "+${db.roundToInt()}" else "${db.roundToInt()}"
                    labelPaint.textAlign = Paint.Align.RIGHT
                    drawContext.canvas.nativeCanvas.drawText(
                        text,
                        leftPad - 5.dp.toPx(),
                        y + labelTextSizePx * 0.35f,
                        labelPaint,
                    )
                }
            }

            for ((f, label) in labelFreqs) {
                val x = freqToX(f)
                labelPaint.textAlign = when (f) {
                    20.0 -> Paint.Align.LEFT
                    20000.0 -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    x,
                    size.height - 4.dp.toPx(),
                    labelPaint,
                )
            }

            analyzerTick
            val specFreqs = analyzerHolder.frequencies
            val specDb = analyzerHolder.shownDb
            if (specFreqs.size >= 2 && specDb.size == specFreqs.size) {
                val nowNs = analyzerHolder.lastFrameNanos
                val rise = analyzerHolder.riseFactor(nowNs)
                val plotBottom = topPad + plotH
                spectrumPath.reset()
                var started = false
                var firstX = leftPad
                var lastX = leftPad
                for (i in specFreqs.indices) {
                    val x = freqToX(specFreqs[i].toDouble())
                    val share = ((specDb[i] - SPECTRUM_FLOOR_DB) / (SPECTRUM_CEIL_DB - SPECTRUM_FLOOR_DB)).coerceIn(0f, 1f) * rise
                    val y = (plotBottom - share * plotH).coerceIn(topPad, plotBottom)
                    if (!started) {
                        firstX = x
                        spectrumPath.moveTo(x, plotBottom)
                        spectrumPath.lineTo(x, y)
                        started = true
                    } else {
                        spectrumPath.lineTo(x, y)
                    }
                    lastX = x
                }
                if (started) {
                    spectrumPath.lineTo(lastX, plotBottom)
                    spectrumPath.close()
                    drawPath(
                        path = spectrumPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                SonoraTextSecondary.copy(alpha = 0.24f),
                                SonoraTextSecondary.copy(alpha = 0.03f),
                            ),
                            startY = topPad,
                            endY = plotBottom,
                        ),
                    )
                }
            }

            val preampY = dbToY(state.resolvedPreampDb).coerceIn(topPad, topPad + plotH)
            drawLine(
                color = SonoraTextPrimary.copy(alpha = if (enabled) 0.42f else 0.2f),
                start = Offset(leftPad, preampY),
                end = Offset(leftPad + plotW, preampY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect,
            )
            drawContext.canvas.nativeCanvas.drawText(
                formatSignedDb(state.resolvedPreampDb, eqStrings.unitDb),
                leftPad + plotW - 4.dp.toPx(),
                (preampY - 4.dp.toPx()).coerceAtLeast(topPad + labelTextSizePx),
                preampPaint,
            )

            val points = state.responsePoints
            if (points.size >= 2) {
                val strokeColor = if (enabled) SonoraTextPrimary else SonoraTextMuted
                linePath.reset()
                fillPath.reset()
                val zeroY = dbToY(0.0)
                points.forEachIndexed { idx, pt ->
                    val x = freqToX(pt.frequency)
                    val y = dbToY(pt.db).coerceIn(topPad - 4f, topPad + plotH + 4f)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, zeroY)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                val lastX = freqToX(points.last().frequency)
                fillPath.lineTo(lastX, zeroY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            strokeColor.copy(alpha = if (enabled) 0.22f else 0.08f),
                            strokeColor.copy(alpha = 0.03f),
                        ),
                        startY = topPad,
                        endY = topPad + plotH,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = strokeColor,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            state.nodes.forEach { node ->
                val idx = node.index.toInt()
                val isSelected = selectedNodeIndex == idx
                val nx = freqToX(node.frequency)
                val ny = dbToY(node.positionDb).coerceIn(topPad, topPad + plotH)
                val nodeColor = when {
                    !enabled || !node.enabled -> SonoraTextMuted
                    isSelected -> SonoraTextPrimary
                    else -> SonoraTextPrimary.copy(alpha = 0.84f)
                }
                if (isSelected) {
                    drawCircle(
                        color = SonoraTextPrimary.copy(alpha = 0.22f),
                        radius = 12.dp.toPx(),
                        center = Offset(nx, ny),
                    )
                }
                drawCircle(
                    color = SonoraBg,
                    radius = if (isSelected) 7.dp.toPx() else 5.5.dp.toPx(),
                    center = Offset(nx, ny),
                )
                drawCircle(
                    color = nodeColor,
                    radius = if (isSelected) 7.dp.toPx() else 5.5.dp.toPx(),
                    center = Offset(nx, ny),
                    style = Stroke(width = if (isSelected) 2.2.dp.toPx() else 1.8.dp.toPx()),
                )
                if (isSelected) {
                    drawCircle(
                        color = SonoraTextPrimary,
                        radius = 2.5.dp.toPx(),
                        center = Offset(nx, ny),
                    )
                }
            }
        }

        val selectedNode = selectedNodeIndex?.let { idx ->
            state.nodes.firstOrNull { it.index.toInt() == idx }
        }
        if (selectedNode != null) {
            val readout = if (selectedNode.gainAdjustable) {
                "${formatHz(selectedNode.frequency, eqStrings.unitHz)} · ${formatSignedDb(selectedNode.readoutDb, eqStrings.unitDb)}"
            } else {
                formatHz(selectedNode.frequency, eqStrings.unitHz)
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = SonoraSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 36.dp, top = 4.dp),
            ) {
                Text(
                    text = readout,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun SimpleToneSection(
    state: EqStateSnapshot,
    eqStrings: EqStrings,
    onGlideTone: (Double, Double) -> Unit,
    onCommitTone: (Double, Double) -> Unit,
) {
    var localBass by remember { mutableFloatStateOf(state.bass.toFloat()) }
    var localTreble by remember { mutableFloatStateOf(state.treble.toFloat()) }
    var draggingBass by remember { mutableStateOf(false) }
    var draggingTreble by remember { mutableStateOf(false) }

    LaunchedEffect(state.bass, state.treble) {
        if (!draggingBass) localBass = state.bass.toFloat()
        if (!draggingTreble) localTreble = state.treble.toFloat()
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ToneSliderRow(
                label = eqStrings.bass,
                value = localBass,
                unitDb = eqStrings.unitDb,
                onValueChange = { v ->
                    draggingBass = true
                    localBass = (v * 2f).roundToInt() / 2f
                    onGlideTone(localBass.toDouble(), localTreble.toDouble())
                },
                onValueChangeFinished = {
                    draggingBass = false
                    onCommitTone(localBass.toDouble(), localTreble.toDouble())
                },
                onReset = {
                    localBass = 0f
                    onCommitTone(0.0, localTreble.toDouble())
                },
            )

            HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)

            ToneSliderRow(
                label = eqStrings.treble,
                value = localTreble,
                unitDb = eqStrings.unitDb,
                onValueChange = { v ->
                    draggingTreble = true
                    localTreble = (v * 2f).roundToInt() / 2f
                    onGlideTone(localBass.toDouble(), localTreble.toDouble())
                },
                onValueChangeFinished = {
                    draggingTreble = false
                    onCommitTone(localBass.toDouble(), localTreble.toDouble())
                },
                onReset = {
                    localTreble = 0f
                    onCommitTone(localBass.toDouble(), 0.0)
                },
            )

            if (localBass != 0f || localTreble != 0f) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            localBass = 0f
                            localTreble = 0f
                            onCommitTone(0.0, 0.0)
                        },
                ) {
                    Text(
                        text = eqStrings.toneReset,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToneSliderRow(
    label: String,
    value: Float,
    unitDb: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )
            Text(
                text = formatSignedDb(value.toDouble(), unitDb),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (value != 0f) SonoraTextPrimary else SonoraTextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .then(if (value != 0f) Modifier.clickable(onClick = onReset) else Modifier)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        SonoraSlider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = -12f..12f,
            defaultValue = 0f,
            snapThresholdFraction = 0.03125f, // desktop TONE_REST = 0.75 dB on 24 dB span
        )
    }
}

@Composable
private fun PreampSection(
    state: EqStateSnapshot,
    eqStrings: EqStrings,
    onSetAuto: (Boolean) -> Unit,
    onDragManual: (Double) -> Unit,
    onEditManualNumber: () -> Unit,
    onToggleLimiter: (Boolean) -> Unit,
) {
    var localDb by remember { mutableFloatStateOf(state.manualPreampDb.toFloat()) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(state.manualPreampDb, state.preampAuto) {
        if (!dragging) localDb = state.manualPreampDb.toFloat()
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = eqStrings.preamp,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (state.preampAuto) SonoraMuted else SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { onSetAuto(true) },
                ) {
                    Text(
                        text = eqStrings.preampAuto,
                        fontSize = 12.sp,
                        fontWeight = if (state.preampAuto) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (state.preampAuto) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (!state.preampAuto) SonoraMuted else SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { onSetAuto(false) },
                ) {
                    Text(
                        text = eqStrings.preampManual,
                        fontSize = 12.sp,
                        fontWeight = if (!state.preampAuto) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (!state.preampAuto) SonoraTextPrimary else SonoraTextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            if (state.preampAuto) {
                Text(
                    text = formatSignedDb(state.resolvedPreampDb, eqStrings.unitDb),
                    fontSize = 13.sp,
                    color = SonoraTextSecondary,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SonoraSlider(
                        value = localDb,
                        onValueChange = { v ->
                            dragging = true
                            localDb = (v * 10f).roundToInt() / 10f
                        },
                        onValueChangeFinished = {
                            dragging = false
                            onDragManual(localDb.toDouble())
                        },
                        valueRange = -30f..12f,
                        defaultValue = 0f,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(onClick = onEditManualNumber),
                    ) {
                        Text(
                            text = formatSignedDb(localDb.toDouble(), eqStrings.unitDb),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = eqStrings.limiter,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                    )
                    Text(
                        text = eqStrings.limiterDetail,
                        fontSize = 12.sp,
                        color = SonoraTextSecondary,
                        lineHeight = 16.sp,
                    )
                }
                Switch(
                    checked = state.limiter,
                    onCheckedChange = onToggleLimiter,
                    colors = eqSwitchColors(),
                )
            }
        }
    }
}

@Composable
private fun FiltersSection(
    state: EqStateSnapshot,
    selectedIndex: Int?,
    eqStrings: EqStrings,
    onSelectFilter: (Int) -> Unit,
    onAddFilter: () -> Unit,
    onRemoveFilter: (Int) -> Unit,
    onOpenKindPicker: (Int) -> Unit,
    onOpenFrequencyEditor: (Int, Double) -> Unit,
    onOpenGainEditor: (Int, Double) -> Unit,
    onOpenWidthEditor: (Int, Double, Boolean) -> Unit,
    onLiveUpdateFilter: (Int, EqFilterRecord, Double, Double, Double, Boolean, Boolean, Boolean, Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${eqStrings.filters} (${state.filters.size}/20)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (state.filters.size < 20) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = SonoraTextPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(onClick = onAddFilter),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_plus),
                                contentDescription = null,
                                tint = SonoraBg,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = eqStrings.addFilter,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SonoraBg,
                            )
                        }
                    }
                }
            }

            if (state.filters.isEmpty()) {
                Text(
                    text = eqStrings.noFilters,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = SonoraTextMuted,
                )
            } else {
                state.filters.forEachIndexed { index, filter ->
                    FilterRowCard(
                        index = index,
                        filter = filter,
                        selected = selectedIndex == index,
                        eqStrings = eqStrings,
                        onSelect = { onSelectFilter(index) },
                        onOpenKindPicker = { onOpenKindPicker(index) },
                        onOpenFrequencyEditor = { onOpenFrequencyEditor(index, filter.frequency) },
                        onOpenGainEditor = { onOpenGainEditor(index, filter.gain) },
                        onOpenWidthEditor = { onOpenWidthEditor(index, filter.widthValue, filter.isOctaves) },
                        onRemove = { onRemoveFilter(index) },
                        onLiveUpdate = { freq, gain, width, isOct, enabled, firstStep, persist ->
                            onLiveUpdateFilter(index, filter, freq, gain, width, isOct, enabled, firstStep, persist)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterRowCard(
    index: Int,
    filter: EqFilterRecord,
    selected: Boolean,
    eqStrings: EqStrings,
    onSelect: () -> Unit,
    onOpenKindPicker: () -> Unit,
    onOpenFrequencyEditor: () -> Unit,
    onOpenGainEditor: () -> Unit,
    onOpenWidthEditor: () -> Unit,
    onRemove: () -> Unit,
    onLiveUpdate: (Double, Double, Double, Boolean, Boolean, Boolean, Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = SonoraSurface,
        border = BorderStroke(
            width = if (selected) 1.3.dp else 1.dp,
            color = if (selected) SonoraTextPrimary.copy(alpha = 0.6f) else SonoraBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onSelect),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (filter.enabled) SonoraMuted else SonoraBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (filter.enabled) SonoraTextPrimary else SonoraTextMuted,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SonoraPopover,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenKindPicker),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = eqStrings.kindName(filter.kindId),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_chevron_down),
                            contentDescription = null,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                Switch(
                    checked = filter.enabled,
                    onCheckedChange = { on ->
                        onLiveUpdate(
                            filter.frequency,
                            filter.gain,
                            filter.widthValue,
                            filter.isOctaves,
                            on,
                            true,
                            true,
                        )
                    },
                    colors = eqSwitchColors(),
                )

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_trash),
                        contentDescription = eqStrings.removeFilter,
                        tint = SonoraTextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (filter.enabled) 1f else 0.5f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ValueChip(
                    text = formatHz(filter.frequency, eqStrings.unitHz),
                    onClick = onOpenFrequencyEditor,
                    modifier = Modifier.weight(1f),
                )
                ValueChip(
                    text = if (filter.hasGain) {
                        formatSignedDb(filter.gain, eqStrings.unitDb)
                    } else {
                        "—"
                    },
                    enabled = filter.hasGain,
                    onClick = onOpenGainEditor,
                    modifier = Modifier.weight(1f),
                )
                ValueChip(
                    text = if (filter.isOctaves) {
                        "${formatNum(filter.widthValue, 2)} ${eqStrings.unitOct}"
                    } else {
                        "${eqStrings.unitQ} ${formatNum(filter.widthValue, 2)}"
                    },
                    onClick = onOpenWidthEditor,
                    modifier = Modifier.weight(1f),
                )
            }

            if (selected) {
                var startedDrag by remember { mutableStateOf(false) }
                val minFreqLog = ln(FILTER_MIN_HZ)
                val freqLogRange = ln(FILTER_MAX_HZ) - minFreqLog
                val freqPos = ((ln(filter.frequency.coerceIn(FILTER_MIN_HZ, FILTER_MAX_HZ)) - minFreqLog) / freqLogRange).toFloat()

                SonoraSlider(
                    value = freqPos,
                    onValueChange = { t ->
                        val f = Math.E.pow(minFreqLog + t.toDouble() * freqLogRange)
                        val rounded = (f * 10.0).roundToInt() / 10.0
                        onLiveUpdate(
                            rounded.coerceIn(FILTER_MIN_HZ, FILTER_MAX_HZ),
                            filter.gain,
                            filter.widthValue,
                            filter.isOctaves,
                            filter.enabled,
                            !startedDrag,
                            false,
                        )
                        startedDrag = true
                    },
                    onValueChangeFinished = {
                        startedDrag = false
                        onLiveUpdate(
                            filter.frequency,
                            filter.gain,
                            filter.widthValue,
                            filter.isOctaves,
                            filter.enabled,
                            false,
                            true,
                        )
                    },
                )

                if (filter.hasGain) {
                    SonoraSlider(
                        value = filter.gain.toFloat().coerceIn(-24f, 24f),
                        onValueChange = { g ->
                            val rounded = ((g * 10f).roundToInt() / 10.0).coerceIn(-24.0, 24.0)
                            onLiveUpdate(
                                filter.frequency,
                                rounded,
                                filter.widthValue,
                                filter.isOctaves,
                                filter.enabled,
                                !startedDrag,
                                false,
                            )
                            startedDrag = true
                        },
                        onValueChangeFinished = {
                            startedDrag = false
                            onLiveUpdate(
                                filter.frequency,
                                filter.gain,
                                filter.widthValue,
                                filter.isOctaves,
                                filter.enabled,
                                false,
                                true,
                            )
                        },
                        valueRange = -24f..24f,
                        defaultValue = 0f,
                    )
                }

                val (wMin, wMax) = if (filter.isOctaves) MIN_OCT to MAX_OCT else MIN_Q to MAX_Q
                val wMinLog = ln(wMin)
                val wLogRange = ln(wMax) - wMinLog
                val wPos = ((ln(filter.widthValue.coerceIn(wMin, wMax)) - wMinLog) / wLogRange).toFloat()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SonoraSlider(
                        value = wPos,
                        onValueChange = { t ->
                            val raw = Math.E.pow(wMinLog + t.toDouble() * wLogRange)
                            val rounded = ((raw * 100.0).roundToInt() / 100.0).coerceIn(wMin, wMax)
                            onLiveUpdate(
                                filter.frequency,
                                filter.gain,
                                rounded,
                                filter.isOctaves,
                                filter.enabled,
                                !startedDrag,
                                false,
                            )
                            startedDrag = true
                        },
                        onValueChangeFinished = {
                            startedDrag = false
                            onLiveUpdate(
                                filter.frequency,
                                filter.gain,
                                filter.widthValue,
                                filter.isOctaves,
                                filter.enabled,
                                false,
                                true,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (filter.allowsOctaves) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SonoraPopover,
                            border = BorderStroke(1.dp, SonoraBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    val nextIsOct = !filter.isOctaves
                                    val converted = if (nextIsOct) {
                                        val s = 1.0 / (2.0 * filter.widthValue.coerceAtLeast(0.05))
                                        val oct = (2.0 / ln(2.0)) * kotlin.math.asinh(s)
                                        ((oct * 100.0).roundToInt() / 100.0).coerceIn(MIN_OCT, MAX_OCT)
                                    } else {
                                        val q = 1.0 / (2.0 * kotlin.math.sinh((ln(2.0) / 2.0) * filter.widthValue))
                                        ((q * 100.0).roundToInt() / 100.0).coerceIn(MIN_Q, MAX_Q)
                                    }
                                    onLiveUpdate(
                                        filter.frequency,
                                        filter.gain,
                                        converted,
                                        nextIsOct,
                                        filter.enabled,
                                        true,
                                        true,
                                    )
                                },
                        ) {
                            Text(
                                text = if (filter.isOctaves) eqStrings.unitOct else eqStrings.unitQ,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val SAFE_PROFILE_NAME_REGEX = Regex("[^\\p{L}\\p{N}_ -]+")

@Composable
private fun ValueChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) SonoraTextPrimary else SonoraTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TransferSection(
    s5: io.github.pzwt4cc.sonora_android.i18n.Stage5Strings,
    onImportFile: () -> Unit,
    onExportFile: () -> Unit,
    onImportClipboard: () -> Unit,
    onExportClipboard: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TransferActionButton(
                label = s5.importApoFile,
                onClick = onImportFile,
                modifier = Modifier.weight(1f),
            )
            TransferActionButton(
                label = s5.exportApoFile,
                onClick = onExportFile,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TransferActionButton(
                label = s5.importApoClipboard,
                onClick = onImportClipboard,
                modifier = Modifier.weight(1f),
            )
            TransferActionButton(
                label = s5.exportApoClipboard,
                onClick = onExportClipboard,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TransferActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalPathStrip(
    signalStatus: AudioSignalStatus,
    eqEnabled: Boolean,
    normalisationEnabled: Boolean,
    outputDeviceName: String?,
    s5: io.github.pzwt4cc.sonora_android.i18n.Stage5Strings,
) {
    val dspActive = eqEnabled || normalisationEnabled
    val (statusLabel, dotColor) = when {
        !signalStatus.active -> s5.signalIdle to SonoraTextMuted
        signalStatus.bitPerfectMixerActive && !dspActive -> s5.signalBitPerfect to Color(0xFF22C55E)
        dspActive -> s5.signalDspActive to Color(0xFFF59E0B)
        else -> s5.signalDirectPcm to SonoraPrimary
    }
    val detailParts = buildList {
        if (signalStatus.active && signalStatus.sampleRateHz > 0) {
            add(String.format(Locale.US, "%.1f kHz", signalStatus.sampleRateHz / 1000.0))
        }
        if (signalStatus.active && signalStatus.bitDepth > 0) {
            add("${signalStatus.bitDepth}-bit")
        }
        if (signalStatus.active && signalStatus.channels > 0) {
            add("${signalStatus.channels}ch")
        }
        if (eqEnabled) add("EQ")
        if (normalisationEnabled) add("Norm")
        outputDeviceName?.takeIf { it.isNotBlank() }?.let { add(it) }
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SonoraBg.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, SonoraBorder.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = statusLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                )
            }
            if (detailParts.isNotEmpty()) {
                Text(
                    text = detailParts.joinToString(" · "),
                    fontSize = 11.sp,
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EqPickerDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SonoraPopover,
            border = BorderStroke(1.dp, SonoraPopupBorderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                content()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                        Text(
                            text = LocalAppStrings.current.cancelAction,
                            color = SonoraTextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundPickerDialog(
    state: EqStateSnapshot,
    presets: List<EqPresetItem>,
    eqStrings: EqStrings,
    onSelectPreset: (String) -> Unit,
    onSelectProfile: (Int) -> Unit,
    onRenameProfile: (Int, String) -> Unit,
    onDeleteProfile: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    EqPickerDialog(title = eqStrings.sound, onDismiss = onDismiss) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(state.profiles, key = { "profile-${it.index}" }) { profile ->
                    val idx = profile.index.toInt()
                    val selected = idx == state.activeProfileIndex.toInt()
                    val label = profile.name.ifEmpty { eqStrings.profileDefault }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) SonoraMuted else SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectProfile(idx) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiniCurveSketch(
                                points = profile.sketchPoints,
                                enabled = true,
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(16.dp),
                            )
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (profile.name.isNotEmpty()) {
                                IconButton(
                                    onClick = { onRenameProfile(idx, profile.name) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_edit),
                                        contentDescription = eqStrings.rename,
                                        tint = SonoraTextSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            if (state.profiles.size > 1) {
                                IconButton(
                                    onClick = { onDeleteProfile(idx) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_trash),
                                        contentDescription = eqStrings.delete,
                                        tint = SonoraTextSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }

                items(presets, key = { "preset-${it.id}" }) { preset ->
                    val selected = state.activeProfileName.isEmpty() && state.matchingPresetId == preset.id
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) SonoraMuted else SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectPreset(preset.id) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiniCurveSketch(
                                points = preset.sketchPoints,
                                enabled = true,
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(16.dp),
                            )
                            Text(
                                text = eqStrings.presetName(preset.id),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                }
    }
}

@Composable
private fun ProfileNameDialog(
    mode: ProfileDialogMode,
    eqStrings: EqStrings,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(mode) {
        mutableStateOf(
            when (mode) {
                is ProfileDialogMode.SaveAs -> ""
                is ProfileDialogMode.Rename -> mode.currentName
            },
        )
    }
    SonoraModalDialog(
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        title = {
            Text(
                text = when (mode) {
                    is ProfileDialogMode.SaveAs -> eqStrings.saveAs
                    is ProfileDialogMode.Rename -> eqStrings.rename
                },
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    if (text.isEmpty()) {
                        Text(
                            text = eqStrings.profileNameHint,
                            fontSize = 14.sp,
                            color = SonoraTextMuted,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        textStyle = TextStyle(color = SonoraTextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(SonoraTextPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (text.isNotBlank()) onConfirm(text)
                        }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            SonoraDialogButtonRow(
                dismissLabel = cancelLabel,
                onDismiss = onDismiss,
                confirmLabel = confirmLabel,
                confirmEnabled = text.isNotBlank(),
                confirmColor = SonoraTextPrimary,
                onConfirm = { onConfirm(text) },
            )
        },
    )
}

@Composable
private fun FilterKindDialog(
    selectedKindId: String,
    eqStrings: EqStrings,
    onSelectKind: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    EqPickerDialog(title = eqStrings.filters, onDismiss = onDismiss) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (kindId in FILTER_KIND_IDS) {
                    val selected = kindId == selectedKindId
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) SonoraMuted else SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectKind(kindId) },
                    ) {
                        Text(
                            text = eqStrings.kindName(kindId),
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = SonoraTextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
    }
}

@Composable
private fun NumberInputDialog(
    target: NumberEditTarget,
    eqStrings: EqStrings,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, unit, initialValue) = when (target) {
        is NumberEditTarget.Preamp -> Triple(eqStrings.preamp, eqStrings.unitDb, formatNum(target.initial, 1))
        is NumberEditTarget.FilterFrequency -> Triple(eqStrings.filters, eqStrings.unitHz, formatNum(target.initial, 1))
        is NumberEditTarget.FilterGain -> Triple(eqStrings.filters, eqStrings.unitDb, formatNum(target.initial, 1))
        is NumberEditTarget.FilterWidth -> Triple(
            eqStrings.filters,
            if (target.isOctaves) eqStrings.unitOct else eqStrings.unitQ,
            formatNum(target.initial, 2),
        )
    }
    var text by remember(target) { mutableStateOf(initialValue) }

    fun submit() {
        val parsed = text.trim().replace(',', '.').toDoubleOrNull()
        if (parsed != null && parsed.isFinite()) {
            onConfirm(parsed)
        }
    }

    SonoraModalDialog(
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        title = {
            Text(
                text = "$title ($unit)",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraTextPrimary,
            )
        },
        text = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        textStyle = TextStyle(color = SonoraTextPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(SonoraTextPrimary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            SonoraDialogButtonRow(
                dismissLabel = cancelLabel,
                onDismiss = onDismiss,
                confirmLabel = confirmLabel,
                confirmColor = SonoraTextPrimary,
                onConfirm = ::submit,
            )
        },
    )
}

private fun formatNum(value: Double, decimals: Int): String =
    String.format(Locale.US, "%.${decimals}f", value)

private fun formatSignedDb(db: Double, unitDb: String): String {
    val rounded = (db * 10.0).roundToInt() / 10.0
    val prefix = if (rounded > 0.0) "+" else ""
    return "$prefix${String.format(Locale.US, "%.1f", rounded)} $unitDb"
}

private fun formatHz(hz: Double, unitHz: String): String =
    if (hz >= 1000.0) {
        "${String.format(Locale.US, "%.2f", hz / 1000.0)} k$unitHz"
    } else if (hz >= 100.0) {
        "${hz.roundToInt()} $unitHz"
    } else {
        "${String.format(Locale.US, "%.1f", hz)} $unitHz"
    }

private fun formatKhz(rateHz: UInt): String =
    "${String.format(Locale.US, "%.1f", rateHz.toDouble() / 1000.0)} kHz"


private sealed interface RuleDeviceChoice {
    val deviceId: String?
    val deviceName: String

    data class Output(override val deviceId: String, override val deviceName: String) : RuleDeviceChoice
    data class Other(override val deviceName: String) : RuleDeviceChoice {
        override val deviceId: String? = null
    }
}

private data class RuleSoundChoice(
    val presetId: String?,
    val profileName: String?,
    val label: String,
    val sketchPoints: List<EqResponsePoint>,
)

private class AnalyzerRenderHolder {
    var frequencies: FloatArray = FloatArray(0)
        private set
    var shownDb: FloatArray = FloatArray(0)
        private set
    private var fromDb: FloatArray = FloatArray(0)
    private var targetDb: FloatArray = FloatArray(0)
    private var arrivalNanos: Long = 0L
    private var firstSignalNanos: Long = 0L
    var lastFrameNanos: Long = 0L
        private set

    fun hasData(): Boolean = frequencies.isNotEmpty()

    fun pushSample(levels: List<EqAnalyzerLevel>, nowNanos: Long) {
        if (levels.isEmpty()) {
            firstSignalNanos = 0L
            frequencies = FloatArray(0)
            shownDb = FloatArray(0)
            fromDb = FloatArray(0)
            targetDb = FloatArray(0)
            return
        }
        val count = levels.size
        if (frequencies.size != count) {
            frequencies = FloatArray(count) { levels[it].frequency }
            shownDb = FloatArray(count) { levels[it].dbfs }
            fromDb = FloatArray(count) { levels[it].dbfs }
            targetDb = FloatArray(count) { levels[it].dbfs }
            firstSignalNanos = nowNanos
            arrivalNanos = nowNanos
            return
        }
        for (i in 0 until count) {
            fromDb[i] = shownDb[i]
            targetDb[i] = levels[i].dbfs
        }
        arrivalNanos = nowNanos
        if (firstSignalNanos == 0L) {
            firstSignalNanos = nowNanos
        }
    }

    fun step(nowNanos: Long): Boolean {
        if (frequencies.isEmpty()) return false
        lastFrameNanos = nowNanos
        val t = if (arrivalNanos == 0L) {
            1f
        } else {
            ((nowNanos - arrivalNanos).coerceAtLeast(0L).toFloat() / SPECTRUM_GLIDE_NS).coerceIn(0f, 1f)
        }
        var changed = false
        for (i in shownDb.indices) {
            val next = fromDb[i] + (targetDb[i] - fromDb[i]) * t
            if (abs(next - shownDb[i]) > 0.02f) {
                changed = true
            }
            shownDb[i] = next
        }
        return changed || riseFactor(nowNanos) < 1f || t < 1f
    }

    fun riseFactor(nowNanos: Long): Float {
        if (firstSignalNanos == 0L || nowNanos <= firstSignalNanos) return 0f
        val u = ((nowNanos - firstSignalNanos).toFloat() / SPECTRUM_RISE_NS).coerceIn(0f, 1f)
        val inv = 1f - u
        return 1f - inv * inv * inv
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutputMeterStrip(
    meter: EqMeterSnapshot,
    eqStrings: EqStrings,
    onLowerPreamp: () -> Unit,
) {
    val dangerColor = Color(0xFFEF4444)
    val dangerText = Color(0xFFF87171)
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = eqStrings.levelLabel,
                fontSize = 11.sp,
                color = SonoraTextMuted,
            )
            Canvas(
                modifier = Modifier
                    .width(96.dp)
                    .height(5.dp),
            ) {
                val w = size.width
                val h = size.height
                val span = METER_RANGE_MAX - METER_RANGE_MIN
                fun share(db: Float): Float = ((db - METER_RANGE_MIN) / span).coerceIn(0f, 1f)
                val full = share(0f)
                val level = share(meter.levelDb)
                val peak = share(meter.peakDb)

                drawRoundRect(
                    color = SonoraMuted,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f),
                )
                drawRect(
                    color = dangerColor.copy(alpha = 0.25f),
                    topLeft = Offset(w * full, 0f),
                    size = androidx.compose.ui.geometry.Size(w * (1f - full), h),
                )
                val primaryShare = minOf(level, full)
                if (primaryShare > 0f) {
                    drawRect(
                        color = SonoraTextPrimary,
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(w * primaryShare, h),
                    )
                }
                if (level > full) {
                    drawRect(
                        color = dangerColor,
                        topLeft = Offset(w * full, 0f),
                        size = androidx.compose.ui.geometry.Size(w * (level - full), h),
                    )
                }
                if (peak > 0f) {
                    val tickW = 2.dp.toPx()
                    val tickX = (w * peak - tickW * 0.5f).coerceIn(0f, w - tickW)
                    drawRect(
                        color = if (peak > full) dangerColor else SonoraTextPrimary,
                        topLeft = Offset(tickX, 0f),
                        size = androidx.compose.ui.geometry.Size(tickW, h),
                    )
                }
            }
        }

        val overloadDb = meter.overloadDb
        if (overloadDb != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Canvas(modifier = Modifier.size(12.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.5f, 1.dp.toPx())
                        lineTo(size.width - 1.dp.toPx(), size.height - 1.5.dp.toPx())
                        lineTo(1.dp.toPx(), size.height - 1.5.dp.toPx())
                        close()
                    }
                    drawPath(
                        path = path,
                        color = dangerText,
                        style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round),
                    )
                }
                val label = if (overloadDb < SLIGHT_OVERLOAD_DB) {
                    eqStrings.overloadSlight
                } else {
                    eqStrings.overloadText(formatNum(overloadDb, 1))
                }
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = dangerText,
                )
            }
            if (meter.overloadFixable) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onLowerPreamp),
                ) {
                    Text(
                        text = eqStrings.lowerPreamp,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceRulesSection(
    state: EqStateSnapshot,
    presets: List<EqPresetItem>,
    activeDevice: AudioRouteDevice?,
    connectedDevices: List<AudioRouteDevice>,
    selectedDevice: RuleDeviceChoice?,
    selectedSound: RuleSoundChoice?,
    eqStrings: EqStrings,
    onOpenDevicePicker: () -> Unit,
    onOpenSoundPicker: () -> Unit,
    onAddRule: (RuleDeviceChoice, RuleSoundChoice) -> Unit,
    onRemoveRule: (String?) -> Unit,
) {
    val activeId = activeDevice?.id
    val hasExactRule = activeId != null && state.rules.any { it.deviceId == activeId }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SonoraPopover,
        border = BorderStroke(1.dp, SonoraBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = eqStrings.rulesTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = SonoraTextPrimary,
            )

            if (state.rules.isNotEmpty()) {
                state.rules.forEach { rule ->
                    val isPlayingRule = when {
                        activeId == null -> false
                        hasExactRule -> rule.deviceId == activeId
                        else -> rule.deviceId == null
                    }
                    val isConnected = rule.deviceId == null ||
                        rule.deviceId == activeId ||
                        connectedDevices.any { it.id == rule.deviceId }
                    val deviceLabel = if (rule.deviceId == null) eqStrings.ruleOther else rule.deviceName
                    val soundLabel = ruleRuleSoundLabel(rule, eqStrings)
                    val statusLabel = when {
                        isPlayingRule -> eqStrings.rulePlaying
                        !isConnected -> eqStrings.notConnected
                        else -> null
                    }
                    val sketchPoints = remember(rule, state.profiles, presets) {
                        when {
                            rule.soundPresetId != null ->
                                presets.firstOrNull { it.id == rule.soundPresetId }?.sketchPoints.orEmpty()
                            rule.soundProfileName != null ->
                                state.profiles.firstOrNull { it.name == rule.soundProfileName }?.sketchPoints.orEmpty()
                            else -> emptyList()
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = deviceLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isConnected) SonoraTextPrimary else SonoraTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (statusLabel != null) {
                                    Text(
                                        text = statusLabel,
                                        fontSize = 11.sp,
                                        color = if (isPlayingRule) SonoraTextPrimary else SonoraTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (sketchPoints.size >= 2) {
                                MiniCurveSketch(
                                    points = sketchPoints,
                                    enabled = true,
                                    modifier = Modifier
                                        .width(26.dp)
                                        .height(14.dp),
                                )
                            }
                            Text(
                                text = soundLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { onRemoveRule(rule.deviceId) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_close),
                                    contentDescription = eqStrings.ruleRemove,
                                    tint = SonoraTextSecondary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenDevicePicker),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = selectedDevice?.deviceName ?: eqStrings.ruleChooseDevice,
                            fontSize = 12.sp,
                            color = if (selectedDevice != null) SonoraTextPrimary else SonoraTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_chevron_down),
                            contentDescription = null,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenSoundPicker),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = selectedSound?.label ?: eqStrings.ruleChooseSound,
                            fontSize = 12.sp,
                            color = if (selectedSound != null) SonoraTextPrimary else SonoraTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_chevron_down),
                            contentDescription = null,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            val deviceToAdd = selectedDevice
            val soundToAdd = selectedSound
            val canAdd = deviceToAdd != null && soundToAdd != null
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (canAdd) SonoraTextPrimary else SonoraSurface,
                border = if (canAdd) null else BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .then(
                        if (deviceToAdd != null && soundToAdd != null) {
                            Modifier.clickable { onAddRule(deviceToAdd, soundToAdd) }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = eqStrings.ruleAdd,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canAdd) SonoraBg else SonoraTextMuted,
                    )
                }
            }
        }
    }
}

private fun ruleRuleSoundLabel(rule: EqDeviceRuleItem, eqStrings: EqStrings): String {
    val presetId = rule.soundPresetId
    val profileName = rule.soundProfileName
    return when {
        presetId != null -> eqStrings.presetName(presetId)
        profileName != null -> profileName.ifEmpty { eqStrings.profileDefault }
        else -> eqStrings.profileDefault
    }
}

@Composable
private fun RuleDevicePickerDialog(
    rules: List<EqDeviceRuleItem>,
    activeDevice: AudioRouteDevice?,
    connectedDevices: List<AudioRouteDevice>,
    selected: RuleDeviceChoice?,
    eqStrings: EqStrings,
    onSelect: (RuleDeviceChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    data class RowEntry(
        val choice: RuleDeviceChoice,
        val detail: String?,
        val selected: Boolean,
    )

    val entries = remember(rules, activeDevice, connectedDevices, selected, eqStrings) {
        val seenIds = HashSet<String>()
        val list = ArrayList<RowEntry>()
        fun addOutput(id: String, name: String, connected: Boolean) {
            if (!seenIds.add(id)) return
            val hasRule = rules.any { it.deviceId == id }
            val isPlaying = activeDevice?.id == id
            val detail = when {
                hasRule -> eqStrings.ruleReplaces
                isPlaying -> eqStrings.rulePlaying
                !connected -> eqStrings.notConnected
                else -> null
            }
            list.add(
                RowEntry(
                    choice = RuleDeviceChoice.Output(id, name),
                    detail = detail,
                    selected = selected?.deviceId == id,
                ),
            )
        }
        if (activeDevice != null) {
            addOutput(activeDevice.id, activeDevice.name, true)
        }
        connectedDevices.forEach { dev ->
            addOutput(dev.id, dev.name, true)
        }
        rules.forEach { rule ->
            val rid = rule.deviceId
            if (rid != null) {
                addOutput(rid, rule.deviceName, false)
            }
        }
        val hasOtherRule = rules.any { it.deviceId == null }
        list.add(
            RowEntry(
                choice = RuleDeviceChoice.Other(eqStrings.ruleOther),
                detail = if (hasOtherRule) eqStrings.ruleReplaces else null,
                selected = selected is RuleDeviceChoice.Other,
            ),
        )
        list
    }

    EqPickerDialog(title = eqStrings.ruleDevice, onDismiss = onDismiss) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(entries, key = { it.choice.deviceId ?: "__other__" }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (entry.selected) SonoraMuted else SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(entry.choice) },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = entry.choice.deviceName,
                                fontSize = 13.sp,
                                fontWeight = if (entry.selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.detail != null) {
                                Text(
                                    text = entry.detail,
                                    fontSize = 11.sp,
                                    color = SonoraTextMuted,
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

@Composable
private fun RuleSoundPickerDialog(
    state: EqStateSnapshot,
    presets: List<EqPresetItem>,
    selected: RuleSoundChoice?,
    eqStrings: EqStrings,
    onSelect: (RuleSoundChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    EqPickerDialog(title = eqStrings.sound, onDismiss = onDismiss) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(state.profiles, key = { "rule-prof-${it.index}" }) { profile ->
                    val label = profile.name.ifEmpty { eqStrings.profileDefault }
                    val isSelected = selected?.profileName == profile.name
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) SonoraMuted else SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onSelect(
                                    RuleSoundChoice(
                                        presetId = null,
                                        profileName = profile.name,
                                        label = label,
                                        sketchPoints = profile.sketchPoints,
                                    ),
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiniCurveSketch(
                                points = profile.sketchPoints,
                                enabled = true,
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(16.dp),
                            )
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                item {
                    HorizontalDivider(
                        color = SonoraRowDivider,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                items(presets, key = { "rule-preset-${it.id}" }) { preset ->
                    val label = eqStrings.presetName(preset.id)
                    val isSelected = selected?.presetId == preset.id
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) SonoraMuted else SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onSelect(
                                    RuleSoundChoice(
                                        presetId = preset.id,
                                        profileName = null,
                                        label = label,
                                        sketchPoints = preset.sketchPoints,
                                    ),
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiniCurveSketch(
                                points = preset.sketchPoints,
                                enabled = true,
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(16.dp),
                            )
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
    }
}
