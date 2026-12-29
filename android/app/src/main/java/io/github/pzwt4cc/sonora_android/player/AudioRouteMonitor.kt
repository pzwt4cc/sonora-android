package io.github.pzwt4cc.sonora_android.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import uniffi.sonora_ffi.EqStateSnapshot
import uniffi.sonora_ffi.eqOnOutputDeviceChanged
import uniffi.sonora_ffi.eqSetSpectrumVolume
import kotlin.math.pow

internal data class AudioRouteDevice(
    val id: String,
    val name: String,
    val type: Int,
)

internal object AudioRouteMonitor {
    private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mediaAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val _currentDevice = MutableStateFlow<AudioRouteDevice?>(null)
    val currentDevice: StateFlow<AudioRouteDevice?> = _currentDevice.asStateFlow()

    private val _connectedDevices = MutableStateFlow<List<AudioRouteDevice>>(emptyList())
    val connectedDevices: StateFlow<List<AudioRouteDevice>> = _connectedDevices.asStateFlow()

    private val _appliedSnapshot = MutableStateFlow<EqStateSnapshot?>(null)
    val appliedSnapshot: StateFlow<EqStateSnapshot?> = _appliedSnapshot.asStateFlow()

    private val _preferredDeviceId = MutableStateFlow<String?>(null)
    val preferredDeviceId: StateFlow<String?> = _preferredDeviceId.asStateFlow()

    private val rawDevicesById = ConcurrentHashMap<String, AudioDeviceInfo>()
    @Volatile
    var onPreferredDeviceLost: (() -> Unit)? = null

    private val stateLock = Any()
    @Volatile private var appContext: Context? = null
    @Volatile private var audioManager: AudioManager? = null
    @Volatile private var appDataDir: String? = null
    @Volatile private var lastNotifiedId: String? = null
    @Volatile private var lastVolumeBits: Int = -1
    @Volatile private var callback: AudioDeviceCallback? = null
    @Volatile private var volumeReceiver: BroadcastReceiver? = null

    fun ensureStarted(context: Context, dataDir: String) {
        val appCtx = context.applicationContext
        appContext = appCtx
        appDataDir = dataDir
        val manager = audioManager
            ?: (appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
            ?: return
        audioManager = manager

        if (volumeReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != ACTION_VOLUME_CHANGED) return
                    val stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                    if (stream == AudioManager.STREAM_MUSIC) {
                        syncVolume()
                    }
                }
            }
            volumeReceiver = receiver
            runCatching {
                ContextCompat.registerReceiver(
                    appCtx,
                    receiver,
                    IntentFilter(ACTION_VOLUME_CHANGED),
                    ContextCompat.RECEIVER_EXPORTED,
                )
            }
        }

        if (callback != null) {
            refreshDevices()
            syncVolume()
            return
        }
        val deviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                refreshDevices()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                refreshDevices()
            }
        }
        callback = deviceCallback
        manager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        refreshDevices()
        syncVolume()
    }

    fun stop() {
        val manager: AudioManager?
        val cb: AudioDeviceCallback?
        val ctx: Context?
        val vr: BroadcastReceiver?
        synchronized(stateLock) {
            manager = audioManager
            cb = callback
            callback = null
            ctx = appContext
            vr = volumeReceiver
            volumeReceiver = null
        }
        if (manager != null && cb != null) {
            runCatching { manager.unregisterAudioDeviceCallback(cb) }
        }
        if (ctx != null && vr != null) {
            runCatching { ctx.unregisterReceiver(vr) }
        }
    }

    fun syncVolume() {
        val manager = audioManager ?: return
        val dir = appDataDir ?: return
        val gain = computeMediaVolumeGain(manager)
        val bits = gain.toRawBits()
        if (bits == lastVolumeBits) return
        lastVolumeBits = bits
        ioScope.launch {
            runCatching { eqSetSpectrumVolume(dir, gain) }
        }
    }

    fun audioDeviceInfoFor(id: String): AudioDeviceInfo? = rawDevicesById[id]

    fun activeOutputDeviceInfo(): AudioDeviceInfo? =
        _preferredDeviceId.value?.let(rawDevicesById::get)
            ?: _currentDevice.value?.id?.let(rawDevicesById::get)

    fun setPreferredDeviceId(id: String?) {
        _preferredDeviceId.value = id
        refreshDevices()
    }

    fun refreshDevices() {
        val manager = audioManager ?: return
        val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter(::isSupportedMediaOutput)
        val nextRaw = HashMap<String, AudioDeviceInfo>()
        val mapped = outputs
            .mapNotNull { info ->
                val dev = toRouteDevice(info)
                if (dev.id !in nextRaw) {
                    nextRaw[dev.id] = info
                    dev
                } else {
                    null
                }
            }
            .sortedWith(compareBy<AudioRouteDevice> { typePriority(it.type) }.thenBy { it.name.lowercase() })
        rawDevicesById.keys.retainAll(nextRaw.keys)
        rawDevicesById.putAll(nextRaw)
        _connectedDevices.value = mapped

        val preferredId = _preferredDeviceId.value
        val preferredMatch = preferredId?.let { target -> mapped.firstOrNull { it.id == target } }
        if (preferredId != null && preferredMatch == null) {
            _preferredDeviceId.value = null
            onPreferredDeviceLost?.invoke()
        }

        val activeInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { manager.getAudioDevicesForAttributes(mediaAttributes) }
                .getOrNull()
                ?.firstOrNull(::isSupportedMediaOutput)
        } else {
            null
        } ?: outputs.minByOrNull { typePriority(it.type) }

        val activeDevice = preferredMatch ?: activeInfo?.let(::toRouteDevice) ?: mapped.firstOrNull()
        _currentDevice.value = activeDevice

        val dir = appDataDir
        if (activeDevice != null && dir != null && activeDevice.id != lastNotifiedId) {
            lastNotifiedId = activeDevice.id
            ioScope.launch {
                val updated = runCatching { eqOnOutputDeviceChanged(dir, activeDevice.id) }.getOrNull()
                if (updated != null) {
                    _appliedSnapshot.value = updated
                }
            }
        }
        syncVolume()
    }

    private fun computeMediaVolumeGain(manager: AudioManager): Float {
        if (manager.isStreamMute(AudioManager.STREAM_MUSIC)) return 0f
        val cur = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        } else {
            0
        }
        if (cur <= min) return 0f
        val denom = (max - min).coerceAtLeast(1)
        val level = ((cur - min).toFloat() / denom).coerceIn(0f, 1f)
        return (0.65f + 0.35f * level).coerceIn(0f, 1f)
    }

    private fun isSupportedMediaOutput(info: AudioDeviceInfo): Boolean {
        if (!info.isSink) return false
        return when (info.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_AUX_LINE,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_HEARING_AID -> true
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HDMI_EARC -> true
            else -> false
        }
    }

    private fun typePriority(type: Int): Int = when (type) {
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> 0
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 1
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        AudioDeviceInfo.TYPE_HEARING_AID -> 2
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 3
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        AudioDeviceInfo.TYPE_HDMI_EARC,
        AudioDeviceInfo.TYPE_AUX_LINE,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> 4
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 5
        else -> 6
    }

    private fun toRouteDevice(info: AudioDeviceInfo): AudioRouteDevice {
        val rawAddr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { info.address.trim() }.getOrDefault("")
        } else {
            ""
        }
        val validAddr = rawAddr.takeIf {
            it.isNotEmpty() && it != "00:00:00:00:00:00" && !it.equals("dummy", ignoreCase = true)
        }
        val product = info.productName?.toString()?.trim().orEmpty()
        val key = validAddr ?: product.ifEmpty { "default" }
        val name = when (info.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> product.ifEmpty { "Speaker" }
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> product.ifEmpty { "Wired headphones" }
            else -> product.ifEmpty { "Output ${info.type}" }
        }
        return AudioRouteDevice(
            id = "type:${info.type}:$key",
            name = name,
            type = info.type,
        )
    }
}
