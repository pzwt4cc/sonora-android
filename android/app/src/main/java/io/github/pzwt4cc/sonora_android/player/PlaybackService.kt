package io.github.pzwt4cc.sonora_android.player

import io.github.pzwt4cc.sonora_android.MainActivity
import io.github.pzwt4cc.sonora_android.data.LOCAL_ARTWORK_SCHEME
import io.github.pzwt4cc.sonora_android.data.LocalMusicScanner
import io.github.pzwt4cc.sonora_android.ui.SonoraPrefs

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackProvider
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.sun.jna.Native
import com.sun.jna.Pointer
import uniffi.sonora_ffi.deezerDecryptStripes
import uniffi.sonora_ffi.eqAudioConfigure
import uniffi.sonora_ffi.eqAudioProcessPcmPtr
import uniffi.sonora_ffi.eqAudioReset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Callable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal sealed interface SleepTimerMode {
    data object Off : SleepTimerMode
    data class Countdown(val endElapsedMs: Long) : SleepTimerMode
    data object EndOfTrack : SleepTimerMode
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        LocalMusicScanner.ensureImageLoader(this)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val prefs = SonoraPrefs.load(this)
        val httpFactory = DataSource.Factory {
            HeaderAwareHttpDataSource { uri ->
                streamHeaders[uri.toString()].orEmpty()
            }
        }
        val cachedHttpFactory = SonoraMediaCache.wrapHttpFactory(
            this,
            httpFactory,
            prefs.keepTracks,
            prefs.cacheGb,
        )
        val dataSourceFactory = DefaultDataSource.Factory(this, cachedHttpFactory)
        val eqDataDir = filesDir.absolutePath
        AudioRouteMonitor.ensureStarted(this, eqDataDir)
        val trackProvider = BitPerfectAudioTrackProvider(this)
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val delegate = DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(SonoraEqualizerAudioProcessor(eqDataDir)))
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioTrackProvider(trackProvider)
                    .build()
                return SonoraAudioSink(delegate, eqDataDir, trackProvider)
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(
                        TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED,
                    )
                    .build(),
            )
            .build()

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        player.addListener(
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED &&
                        _sleepTimerMode.value == SleepTimerMode.EndOfTrack
                    ) {
                        sleepStoppedByEndOfTrack.set(true)
                        cancelSleepTimer()
                        player.pause()
                    }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                        _sleepTimerMode.value == SleepTimerMode.EndOfTrack
                    ) {
                        cancelSleepTimer()
                        player.pause()
                    }
                }

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                        _sleepTimerMode.value == SleepTimerMode.EndOfTrack
                    ) {
                        cancelSleepTimer()
                        player.pause()
                    }
                }
            },
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(SonoraBitmapLoader(this))
            .build()
        activeInstance = this
        AudioRouteMonitor.onPreferredDeviceLost = {
            mainHandler.post {
                (activeInstance?.mediaSession?.player as? ExoPlayer)?.setPreferredAudioDevice(null)
            }
        }
        AudioRouteMonitor.preferredDeviceId.value?.let { id ->
            AudioRouteMonitor.audioDeviceInfoFor(id)?.let { info ->
                player.setPreferredAudioDevice(info)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
            AudioRouteMonitor.onPreferredDeviceLost = null
        }
        cancelSleepTimer()
        AudioRouteMonitor.stop()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        private val streamHeaders = ConcurrentHashMap<String, Map<String, String>>()
        private val mainHandler = Handler(Looper.getMainLooper())
        private val _sleepTimerMode = MutableStateFlow<SleepTimerMode>(SleepTimerMode.Off)
        internal val sleepTimerMode: StateFlow<SleepTimerMode> = _sleepTimerMode.asStateFlow()
        private val sleepStoppedByEndOfTrack = AtomicBoolean(false)
        @Volatile
        private var activeInstance: PlaybackService? = null
        private var sleepRunnable: Runnable? = null

        fun registerStreamHeaders(url: String, headers: Map<String, String>) {
            if (headers.isEmpty()) {
                streamHeaders.remove(url)
            } else {
                streamHeaders[url] = headers.toMap()
            }
        }

        fun startSleepCountdown(minutes: Int) {
            val mins = minutes.coerceAtLeast(1)
            clearSleepCallback()
            sleepStoppedByEndOfTrack.set(false)
            val delayMs = mins.toLong() * 60_000L
            val endElapsed = SystemClock.elapsedRealtime() + delayMs
            val runnable = Runnable {
                sleepRunnable = null
                _sleepTimerMode.value = SleepTimerMode.Off
                activeInstance?.mediaSession?.player?.pause()
            }
            sleepRunnable = runnable
            _sleepTimerMode.value = SleepTimerMode.Countdown(endElapsed)
            mainHandler.postDelayed(runnable, delayMs)
        }

        fun startSleepEndOfTrack() {
            clearSleepCallback()
            sleepStoppedByEndOfTrack.set(false)
            _sleepTimerMode.value = SleepTimerMode.EndOfTrack
        }

        fun cancelSleepTimer() {
            clearSleepCallback()
            sleepStoppedByEndOfTrack.set(false)
            _sleepTimerMode.value = SleepTimerMode.Off
        }

        fun consumeSleepEndOfTrackStop(): Boolean = sleepStoppedByEndOfTrack.getAndSet(false)

        fun setPreferredOutputDevice(deviceId: String?) {
            val info = deviceId?.let(AudioRouteMonitor::audioDeviceInfoFor)
            val effectiveId = if (info != null) deviceId else null
            AudioRouteMonitor.setPreferredDeviceId(effectiveId)
            mainHandler.post {
                (activeInstance?.mediaSession?.player as? ExoPlayer)?.setPreferredAudioDevice(info)
            }
        }

        private fun clearSleepCallback() {
            sleepRunnable?.let { mainHandler.removeCallbacks(it) }
            sleepRunnable = null
        }
    }
}

@OptIn(UnstableApi::class)
private class BitPerfectAudioTrackProvider(
    context: Context,
) : DefaultAudioSink.AudioTrackProvider {
    private val appContext = context.applicationContext
    private val delegate = DefaultAudioTrackProvider()
    @Volatile
    var preferredDevice: AudioDeviceInfo? = null
    private var appliedDevice: AudioDeviceInfo? = null
    private var appliedAttrs: android.media.AudioAttributes? = null

    @Synchronized
    override fun getAudioTrack(
        audioTrackConfig: AudioSink.AudioTrackConfig,
        audioAttributes: AudioAttributes,
        audioSessionId: Int,
    ): AudioTrack {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            applyPreferredMixerAttributes(audioTrackConfig, audioAttributes)
        }
        return delegate.getAudioTrack(audioTrackConfig, audioAttributes, audioSessionId)
    }

    @Synchronized
    fun clearPreferredMixer() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val manager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val prevDev = appliedDevice
        val prevAttrs = appliedAttrs
        if (prevDev != null && prevAttrs != null) {
            runCatching { manager.clearPreferredMixerAttributes(prevAttrs, prevDev) }
        }
        appliedDevice = null
        appliedAttrs = null
    }

    private fun applyPreferredMixerAttributes(
        config: AudioSink.AudioTrackConfig,
        media3Attrs: AudioAttributes,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val manager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val androidAttrs = media3Attrs.audioAttributesV21.audioAttributes
        val targetDevice = preferredDevice
            ?: AudioRouteMonitor.activeOutputDeviceInfo()
            ?: runCatching { manager.getAudioDevicesForAttributes(androidAttrs).firstOrNull() }.getOrNull()

        if (targetDevice == null || config.offload) {
            clearIfDifferent(manager, null, null)
            return
        }

        val matchingAttr = runCatching {
            manager.getSupportedMixerAttributes(targetDevice).firstOrNull { attr ->
                attr.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                    mixerFormatMatches(attr.format, config)
            }
        }.getOrNull()

        if (matchingAttr != null) {
            clearIfDifferent(manager, targetDevice, androidAttrs)
            val setOk = runCatching {
                manager.setPreferredMixerAttributes(androidAttrs, targetDevice, matchingAttr)
            }.getOrDefault(false)
            if (setOk) {
                appliedDevice = targetDevice
                appliedAttrs = androidAttrs
            } else {
                appliedDevice = null
                appliedAttrs = null
            }
        } else {
            clearIfDifferent(manager, null, null)
        }
    }

    private fun clearIfDifferent(
        manager: AudioManager,
        nextDevice: AudioDeviceInfo?,
        nextAttrs: android.media.AudioAttributes?,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val prevDev = appliedDevice ?: return
        val prevAttrs = appliedAttrs ?: return
        if (prevDev.id != nextDevice?.id || prevAttrs != nextAttrs) {
            runCatching { manager.clearPreferredMixerAttributes(prevAttrs, prevDev) }
            appliedDevice = null
            appliedAttrs = null
        }
    }

    private fun mixerFormatMatches(
        format: android.media.AudioFormat,
        config: AudioSink.AudioTrackConfig,
    ): Boolean {
        if (format.encoding != config.encoding) return false
        if (format.sampleRate != config.sampleRate) return false
        val configChannels = Integer.bitCount(config.channelConfig)
        return format.channelCount == configChannels ||
            (format.channelMask != 0 && format.channelMask == config.channelConfig)
    }
}

@OptIn(UnstableApi::class)
private class SonoraAudioSink(
    delegate: AudioSink,
    private val eqDataDir: String,
    private val trackProvider: BitPerfectAudioTrackProvider,
) : ForwardingAudioSink(delegate) {
    private var highResBypassedChain = false
    private var configuredEncodingCode = 0
    private var configuredChannels = 0
    private var directScratch: ByteBuffer? = null
    private var lastSourceBuffer: ByteBuffer? = null
    private var lastSourcePos = -1
    private var lastSourceLimit = -1
    private var pendingDirectBuffer: ByteBuffer? = null

    override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) {
        trackProvider.preferredDevice = audioDeviceInfo
        super.setPreferredDevice(audioDeviceInfo)
    }

    override fun configure(
        inputFormat: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?,
    ) {
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
        clearPendingBuffer()
        val isHighResPcm = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW &&
            Util.isEncodingHighResolutionPcm(inputFormat.pcmEncoding)
        if (!isHighResPcm) {
            highResBypassedChain = false
            configuredEncodingCode = 0
            configuredChannels = 0
            return
        }
        highResBypassedChain = true
        configuredChannels = inputFormat.channelCount
        configuredEncodingCode = when (inputFormat.pcmEncoding) {
            C.ENCODING_PCM_FLOAT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT -> 4
            else -> 0
        }
        if (configuredEncodingCode != 0 &&
            inputFormat.sampleRate > 0 &&
            configuredChannels > 0
        ) {
            eqAudioConfigure(
                dataDir = eqDataDir,
                sampleRate = inputFormat.sampleRate.toUInt(),
                channels = configuredChannels.toUInt(),
            )
        }
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        val code = configuredEncodingCode
        val channels = configuredChannels
        if (!highResBypassedChain || code == 0 || channels <= 0) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        val remaining = buffer.remaining()
        if (remaining == 0) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        val pos = buffer.position()
        val lim = buffer.limit()
        val directOut = if (pendingDirectBuffer != null &&
            buffer === lastSourceBuffer &&
            pos == lastSourcePos &&
            lim == lastSourceLimit
        ) {
            pendingDirectBuffer!!
        } else {
            val scratch = ensureDirectScratch(remaining)
            scratch.clear()
            scratch.put(buffer.duplicate())
            scratch.flip()
            val ptr = Pointer.nativeValue(Native.getDirectBufferPointer(scratch)).toULong()
            eqAudioProcessPcmPtr(
                ptr = ptr,
                byteLen = remaining.toUInt(),
                encoding = code.toUInt(),
                channels = channels.toUInt(),
            )
            lastSourceBuffer = buffer
            lastSourcePos = pos
            lastSourceLimit = lim
            pendingDirectBuffer = scratch
            scratch
        }
        val consumed = super.handleBuffer(directOut, presentationTimeUs, encodedAccessUnitCount)
        if (consumed) {
            buffer.position(lim)
            clearPendingBuffer()
        }
        return consumed
    }

    override fun flush() {
        clearPendingBuffer()
        if (highResBypassedChain) {
            eqAudioReset()
        }
        super.flush()
    }

    override fun reset() {
        clearPendingBuffer()
        if (highResBypassedChain) {
            eqAudioReset()
        }
        highResBypassedChain = false
        configuredEncodingCode = 0
        configuredChannels = 0
        super.reset()
    }

    override fun release() {
        clearPendingBuffer()
        trackProvider.clearPreferredMixer()
        super.release()
    }

    private fun ensureDirectScratch(capacity: Int): ByteBuffer {
        val current = directScratch
        if (current != null && current.capacity() >= capacity) {
            return current
        }
        val allocated = ByteBuffer.allocateDirect(capacity).order(ByteOrder.LITTLE_ENDIAN)
        directScratch = allocated
        return allocated
    }

    private fun clearPendingBuffer() {
        lastSourceBuffer = null
        lastSourcePos = -1
        lastSourceLimit = -1
        pendingDirectBuffer = null
    }
}

@OptIn(UnstableApi::class)
private class SonoraBitmapLoader(
    private val context: Context,
) : BitmapLoader {
    private val executor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val delegate = DataSourceBitmapLoader(executor, DefaultDataSource.Factory(context))

    override fun supportsMimeType(mimeType: String): Boolean =
        delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        delegate.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        if (uri.scheme == LOCAL_ARTWORK_SCHEME) {
            return executor.submit(
                Callable {
                    LocalMusicScanner.loadLocalArtworkBitmap(context, uri, maxEdgePx = 512)
                        ?: throw IllegalStateException("No local artwork for $uri")
                },
            )
        }
        return delegate.loadBitmap(uri)
    }
}

@OptIn(UnstableApi::class)
private class HeaderAwareHttpDataSource(
    private val headersForUri: (Uri) -> Map<String, String>,
) : DataSource {
    private var active: HttpDataSource? = null
    private val listeners = mutableListOf<TransferListener>()
    private var deezerKey: String? = null
    private var deezerOffset: Long = 0L
    private var deezerSkipBytes: Int = 0
    private val rawBuf = ByteArray(DEEZER_BLOCK * 16)
    private var rawBufLen: Int = 0
    private var clearQueue = ByteArray(0)
    private var clearPos: Int = 0
    private var clearEnd: Int = 0
    private var eofReached: Boolean = false
    private var remainingLength: Long = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        active?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val headers = headersForUri(dataSpec.uri)
        val userAgent = headers.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
        val dzKey = headers.entries
            .firstOrNull { it.key.equals(DEEZER_KEY_HEADER, ignoreCase = true) }
            ?.value
            ?.trim()
            ?.takeIf { it.length == 32 }
        val extraProperties = headers.filterKeys {
            !it.equals("User-Agent", ignoreCase = true) &&
                !it.equals(DEEZER_KEY_HEADER, ignoreCase = true)
        }

        val factory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .apply {
                if (userAgent != null) {
                    setUserAgent(userAgent)
                }
                if (extraProperties.isNotEmpty()) {
                    setDefaultRequestProperties(extraProperties)
                }
            }

        val dataSource = factory.createDataSource()
        listeners.forEach { dataSource.addTransferListener(it) }
        active = dataSource

        rawBufLen = 0
        clearQueue = ByteArray(0)
        clearPos = 0
        clearEnd = 0
        eofReached = false

        if (dzKey == null) {
            deezerKey = null
            deezerOffset = 0L
            deezerSkipBytes = 0
            remainingLength = C.LENGTH_UNSET.toLong()
            return dataSource.open(dataSpec)
        }

        val alignedPos = (dataSpec.position / DEEZER_BLOCK.toLong()) * DEEZER_BLOCK.toLong()
        val skip = (dataSpec.position - alignedPos).toInt()
        val upstreamLen = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            C.LENGTH_UNSET.toLong()
        } else {
            dataSpec.length + skip.toLong()
        }
        val upstreamSpec = dataSpec.buildUpon()
            .setPosition(alignedPos)
            .setLength(upstreamLen)
            .build()
        val opened = dataSource.open(upstreamSpec)
        deezerKey = dzKey
        deezerOffset = alignedPos
        deezerSkipBytes = skip
        remainingLength = dataSpec.length

        return when {
            opened == C.LENGTH_UNSET.toLong() -> C.LENGTH_UNSET.toLong()
            dataSpec.length != C.LENGTH_UNSET.toLong() ->
                minOf(dataSpec.length, (opened - skip.toLong()).coerceAtLeast(0L))
            else -> (opened - skip.toLong()).coerceAtLeast(0L)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val ds = active ?: return C.RESULT_END_OF_INPUT
        val key = deezerKey ?: return ds.read(buffer, offset, length)
        if (length == 0) return 0
        if (remainingLength == 0L) return C.RESULT_END_OF_INPUT

        while (clearPos >= clearEnd) {
            if (eofReached) return C.RESULT_END_OF_INPUT
            val space = rawBuf.size - rawBufLen
            val n = ds.read(rawBuf, rawBufLen, space)
            if (n == C.RESULT_END_OF_INPUT) {
                eofReached = true
                if (rawBufLen > 0) {
                    val tail = rawBuf.copyOf(rawBufLen)
                    val decrypted = deezerDecryptStripes(
                        key,
                        (deezerOffset / DEEZER_BLOCK.toLong()).toULong(),
                        tail,
                    )
                    deezerOffset += rawBufLen.toLong()
                    rawBufLen = 0
                    if (deezerSkipBytes >= decrypted.size) {
                        deezerSkipBytes -= decrypted.size
                    } else {
                        clearQueue = decrypted
                        clearPos = deezerSkipBytes
                        clearEnd = decrypted.size
                        deezerSkipBytes = 0
                    }
                } else {
                    return C.RESULT_END_OF_INPUT
                }
            } else if (n > 0) {
                rawBufLen += n
                val completeBytes = (rawBufLen / DEEZER_BLOCK) * DEEZER_BLOCK
                if (completeBytes > 0) {
                    val chunk = rawBuf.copyOfRange(0, completeBytes)
                    val decrypted = deezerDecryptStripes(
                        key,
                        (deezerOffset / DEEZER_BLOCK.toLong()).toULong(),
                        chunk,
                    )
                    val leftover = rawBufLen - completeBytes
                    if (leftover > 0) {
                        System.arraycopy(rawBuf, completeBytes, rawBuf, 0, leftover)
                    }
                    rawBufLen = leftover
                    deezerOffset += completeBytes.toLong()
                    if (deezerSkipBytes >= decrypted.size) {
                        deezerSkipBytes -= decrypted.size
                    } else {
                        clearQueue = decrypted
                        clearPos = deezerSkipBytes
                        clearEnd = decrypted.size
                        deezerSkipBytes = 0
                    }
                }
            }
        }

        var toCopy = minOf(length, clearEnd - clearPos)
        if (remainingLength != C.LENGTH_UNSET.toLong()) {
            toCopy = minOf(toCopy.toLong(), remainingLength).toInt()
        }
        System.arraycopy(clearQueue, clearPos, buffer, offset, toCopy)
        clearPos += toCopy
        if (remainingLength != C.LENGTH_UNSET.toLong()) {
            remainingLength -= toCopy.toLong()
        }
        return toCopy
    }

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
            deezerKey = null
            clearQueue = ByteArray(0)
            rawBufLen = 0
        }
    }

    companion object {
        private const val DEEZER_BLOCK = 2048
        private const val DEEZER_KEY_HEADER = "X-Sonora-Deezer-Key"
    }
}
