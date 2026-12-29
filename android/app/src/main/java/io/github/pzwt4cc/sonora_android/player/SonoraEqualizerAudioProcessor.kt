package io.github.pzwt4cc.sonora_android.player

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.sun.jna.Native
import com.sun.jna.Pointer
import uniffi.sonora_ffi.eqAudioConfigure
import uniffi.sonora_ffi.eqAudioIsPassthrough
import uniffi.sonora_ffi.eqAudioProcessPcmPtr
import uniffi.sonora_ffi.eqAudioReset
import java.nio.ByteBuffer

@OptIn(UnstableApi::class)
internal class SonoraEqualizerAudioProcessor(
    private val dataDir: String,
) : BaseAudioProcessor() {
    @Volatile
    private var encodingCode: Int = 0
    private var lastPassthrough: Boolean = true
    private var lastPassthroughCheckNs: Long = 0L

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.sampleRate == Format.NO_VALUE || inputAudioFormat == AudioProcessor.AudioFormat.NOT_SET) {
            encodingCode = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val code = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> 1
            C.ENCODING_PCM_FLOAT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT -> 4
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        encodingCode = code
        runCatching {
            eqAudioConfigure(
                dataDir = dataDir,
                sampleRate = inputAudioFormat.sampleRate.toUInt(),
                channels = inputAudioFormat.channelCount.toUInt(),
            )
        }.onFailure { err ->
            Log.e("SonoraEqProcessor", "eqAudioConfigure failed", err)
            encodingCode = 0
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) {
            return
        }
        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
        val code = encodingCode
        val channels = outputAudioFormat.channelCount
        if (code != 0 && channels > 0 && out.isDirect) {
            runCatching {
                val nowNs = System.nanoTime()
                val passthrough = if (lastPassthrough && nowNs - lastPassthroughCheckNs < 100_000_000L) {
                    true
                } else {
                    lastPassthroughCheckNs = nowNs
                    eqAudioIsPassthrough().also { lastPassthrough = it }
                }
                if (!passthrough) {
                    val ptr = Pointer.nativeValue(Native.getDirectBufferPointer(out)).toULong()
                    eqAudioProcessPcmPtr(
                        ptr = ptr,
                        byteLen = remaining.toUInt(),
                        encoding = code.toUInt(),
                        channels = channels.toUInt(),
                    )
                }
            }.onFailure { err ->
                Log.e("SonoraEqProcessor", "eqAudioProcessPcmPtr failed", err)
                encodingCode = 0
            }
        }
    }

    override fun onFlush() {
        runCatching { eqAudioReset() }
    }

    override fun onReset() {
        encodingCode = 0
        runCatching { eqAudioReset() }
    }
}
