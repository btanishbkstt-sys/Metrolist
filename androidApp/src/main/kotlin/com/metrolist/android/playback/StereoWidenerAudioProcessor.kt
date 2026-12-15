package com.metrolist.music.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

@UnstableApi
class StereoWidenerAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var width: Float = 1.0f

    @Volatile
    private var enabled: Boolean = true

    fun setWidth(newWidth: Float) {
        width = newWidth.coerceIn(1.0f, 2.0f)
    }

    fun getWidth(): Float = width

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        return super.isActive() &&
            enabled &&
            inputAudioFormat.channelCount == 2 &&
            width > 1.001f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val w = width
        if (!enabled || inputAudioFormat.channelCount != 2 || w <= 1.001f) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val frameCount = remaining / 4
        if (frameCount == 0) return

        val byteCount = frameCount * 4
        val out = replaceOutputBuffer(byteCount)
        val inShorts = inputBuffer.order(ByteOrder.nativeOrder()).asShortBuffer()
        val outShorts = out.order(ByteOrder.nativeOrder()).asShortBuffer()

        val widthD = w.toDouble()

        for (frame in 0 until frameCount) {
            val idx = frame * 2
            val l = inShorts.get(idx).toDouble()
            val r = inShorts.get(idx + 1).toDouble()

            val mid = 0.5 * (l + r)
            val side = 0.5 * (l - r) * widthD

            var outL = mid + side
            var outR = mid - side

            val peak = max(abs(outL), abs(outR))
            if (peak > 32767.0) {
                val scale = 32767.0 / peak
                outL *= scale
                outR *= scale
            }

            outShorts.put(idx, outL.toInt().coerceIn(-32768, 32767).toShort())
            outShorts.put(idx + 1, outR.toInt().coerceIn(-32768, 32767).toShort())
        }

        inputBuffer.position(inputBuffer.position() + byteCount)
        out.position(byteCount)
        out.flip()
    }
}

