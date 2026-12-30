package dev.lunaspede.musicmedia.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Smooth, click-free track fade envelope applied directly in the PCM pipeline.
 *
 * Two layers:
 * - [setTargetGain] moves a base gain smoothly (per-frame ramp) — used for tail fade-out
 *   and short pre-transition fade-outs.
 * - [beginFadeIn] starts an equal-power fade-in from silence on a new track so quiet
 *   transitions never feel abrupt.
 *
 * Operating in the audio sink avoids MediaController.volume races and keeps transitions
 * steady even during buffering or app recreation.
 */
class FadeAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var targetGain: Float = 1f

    @Volatile
    private var currentGain: Float = 1f

    @Volatile
    private var fadeInFramesLeft: Int = 0

    @Volatile
    private var fadeInFramesTotal: Int = 1

    @Volatile
    private var enabled: Boolean = true

    fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) {
            targetGain = 1f
            currentGain = 1f
            fadeInFramesLeft = 0
        }
    }

    fun setTargetGain(value: Float) {
        targetGain = value.coerceIn(0f, 1f)
    }

    fun currentTargetGain(): Float = targetGain

    fun beginFadeIn(durationMs: Int = 220) {
        val sr = if (inputAudioFormat.sampleRate > 0) inputAudioFormat.sampleRate else 48000
        fadeInFramesTotal = max(1, (sr * durationMs) / 1000)
        fadeInFramesLeft = fadeInFramesTotal
        // Clear any leftover fade-out target before the sink flushes for the new track.
        targetGain = 1f
        currentGain = 0f
        rampPerFrame = 0f
    }

    fun beginFadeOut(durationMs: Int = 120) {
        setTargetGain(0f)
        val sr = if (inputAudioFormat.sampleRate > 0) inputAudioFormat.sampleRate else 48000
        fadeInFramesLeft = 0
        // currentGain will ramp to 0 over ~10ms; cap ramp speed for longer fade-outs
        rampPerFrame = 1f / max(1f, (sr * durationMs) / 1000f)
    }

    @Volatile
    private var rampPerFrame: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        ) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun onReset() {
        currentGain = if (enabled) targetGain else 1f
        fadeInFramesLeft = 0
        rampPerFrame = 0f
    }

    override fun onFlush() {
        currentGain = if (enabled) targetGain else 1f
        fadeInFramesLeft = 0
        rampPerFrame = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        if (!enabled) {
            output.put(inputBuffer)
        } else {
            when (inputAudioFormat.encoding) {
                C.ENCODING_PCM_FLOAT -> processFloat(inputBuffer, output)
                C.ENCODING_PCM_16BIT -> processPcm16(inputBuffer, output)
                else -> output.put(inputBuffer)
            }
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    private fun advanceGain(): Float {
        // Smooth base gain ramp (~10ms by default) to avoid clicks on any target change.
        val step = if (rampPerFrame > 0f) rampPerFrame else 1f / max(1f, inputAudioFormat.sampleRate / 90f)
        if (currentGain != targetGain) {
            val delta = targetGain - currentGain
            currentGain += if (abs(delta) <= step) delta else if (delta > 0) step else -step
        }
        // Equal-power fade-in curve: stays perceptually steady instead of sounding quiet.
        val fadeInFactor = if (fadeInFramesLeft > 0) {
            val progress = 1f - (fadeInFramesLeft.toFloat() / fadeInFramesTotal.toFloat())
            fadeInFramesLeft--
            sin((progress * Math.PI / 2).toFloat())
        } else 1f
        return (currentGain * fadeInFactor).coerceIn(0f, 1f)
    }

    private fun processFloat(input: ByteBuffer, output: ByteBuffer) {
        val inOrder = input.order()
        val outOrder = output.order()
        input.order(ByteOrder.nativeOrder())
        output.order(ByteOrder.nativeOrder())
        val channels = max(1, inputAudioFormat.channelCount)
        while (input.remaining() >= 4 * channels) {
            val gain = advanceGain()
            for (c in 0 until channels) {
                val s = input.float * gain
                output.putFloat(s.coerceIn(-1f, 1f))
            }
        }
        input.order(inOrder)
        output.order(outOrder)
    }

    private fun processPcm16(input: ByteBuffer, output: ByteBuffer) {
        val inOrder = input.order()
        val outOrder = output.order()
        input.order(ByteOrder.LITTLE_ENDIAN)
        output.order(ByteOrder.LITTLE_ENDIAN)
        val channels = max(1, inputAudioFormat.channelCount)
        while (input.remaining() >= 2 * channels) {
            val gain = advanceGain()
            for (c in 0 until channels) {
                val s = (input.short.toInt() / 32768f) * gain
                output.putShort((s.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            }
        }
        input.order(inOrder)
        output.order(outOrder)
    }
}
