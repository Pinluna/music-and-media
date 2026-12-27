package dev.lunaspede.musicmedia.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Modular audio boost (0..200%) inspired by VLC's software gain stage, with extra safety.
 *
 * What makes it loud but smooth:
 * - Gain is applied in the PCM pipeline (software amplification), in float when possible.
 * - 0..100% is a natural loudness curve (gentle). 100..200% adds extra makeup gain but is controlled.
 * - A lightweight dynamic limiter/compressor (envelope follower + soft knee) automatically reduces peaks
 *   before they clip, so "200%" gets louder without harsh digital distortion.
 * - Final stage uses soft saturation (tanh) as a safety net, not as the main limiter.
 * - Gain/limiter changes are smoothed to avoid clicks/pumping artifacts.
 */
object AudioBoost {
    const val MIN_PERCENT = 0
    const val MAX_PERCENT = 200

    fun clampPercent(value: Int): Int = value.coerceIn(MIN_PERCENT, MAX_PERCENT)

    /**
     * Perceptual/loudness-friendly gain curve.
     * 0% -> 0.0, 100% -> 1.0, 200% -> ~2.2 (loud but manageable with limiter).
     */
    fun percentToGain(percent: Int): Float {
        val p = clampPercent(percent) / 100f
        return when {
            p <= 0f -> 0f
            p <= 1f -> p.pow(1.15f) // near-linear, slightly gentle
            else -> {
                val over = p - 1f // 0..1
                1f + (over.pow(0.75f) * 1.2f)
            }
        }
    }

    fun softClip(sample: Float): Float {
        val a = abs(sample)
        if (a <= 1f) return sample
        // Smooth saturation safety net.
        return tanh(sample.toDouble()).toFloat()
    }
}

class BoostAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var targetGain: Float = 1f

    @Volatile
    private var currentGain: Float = 1f

    // Limiter state
    private var envelope = 0f
    private var limiterGain = 1f

    fun setBoostPercent(percent: Int) {
        targetGain = AudioBoost.percentToGain(percent)
    }

    fun boostPercent(): Int {
        // Approximate inverse for UI display is not needed; we store percent externally.
        // Return nearest from targetGain by scanning common range is overkill; keep simple.
        return (targetGain * 100f).toInt().coerceIn(0, 200)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
            || inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        ) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun onReset() {
        currentGain = targetGain
        envelope = 0f
        limiterGain = 1f
    }

    override fun onFlush() {
        currentGain = targetGain
        envelope = 0f
        limiterGain = 1f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_FLOAT -> processFloat(inputBuffer, output)
            C.ENCODING_PCM_16BIT -> processPcm16(inputBuffer, output)
            else -> output.put(inputBuffer)
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    private fun processFloat(input: ByteBuffer, output: ByteBuffer) {
        val inOrder = input.order()
        val outOrder = output.order()
        input.order(ByteOrder.nativeOrder())
        output.order(ByteOrder.nativeOrder())
        val channels = max(1, inputAudioFormat.channelCount)
        val sr = max(8000, inputAudioFormat.sampleRate)
        // smoothing
        val gainRamp = max(1, sr / 100) // ~10ms
        val attack = exp(-1.0 / (sr * 0.003)).toFloat()   // 3ms attack
        val release = exp(-1.0 / (sr * 0.120)).toFloat()  // 120ms release
        val threshold = 0.92f
        val knee = 0.18f

        while (input.hasRemaining()) {
            // smooth user gain
            if (currentGain != targetGain) {
                val delta = targetGain - currentGain
                val step = 1f / gainRamp
                currentGain += when {
                    abs(delta) <= step -> delta
                    delta > 0 -> step
                    else -> -step
                }
            }

            // Read one frame (all channels), compute peak.
            if (input.remaining() < 4 * channels) break
            var peak = 0f
            val framePos = input.position()
            for (c in 0 until channels) {
                val s = abs(input.getFloat(framePos + c * 4) * currentGain)
                if (s > peak) peak = s
            }
            // Envelope follower
            envelope = if (peak > envelope) attack * envelope + (1 - attack) * peak else release * envelope + (1 - release) * peak

            // Compute limiter gain with soft knee
            val needed = limiterGainFor(envelope, threshold, knee)
            // smooth limiter gain (fast down, slower up)
            limiterGain = if (needed < limiterGain) {
                0.15f * limiterGain + 0.85f * needed
            } else {
                0.98f * limiterGain + 0.02f * needed
            }

            val finalGain = currentGain * limiterGain
            for (c in 0 until channels) {
                val sample = input.float
                val boosted = sample * finalGain
                output.putFloat(AudioBoost.softClip(boosted))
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
        val sr = max(8000, inputAudioFormat.sampleRate)
        val gainRamp = max(1, sr / 100)
        val attack = exp(-1.0 / (sr * 0.003)).toFloat()
        val release = exp(-1.0 / (sr * 0.120)).toFloat()
        val threshold = 0.92f
        val knee = 0.18f

        while (input.remaining() >= 2 * channels) {
            if (currentGain != targetGain) {
                val delta = targetGain - currentGain
                val step = 1f / gainRamp
                currentGain += when {
                    abs(delta) <= step -> delta
                    delta > 0 -> step
                    else -> -step
                }
            }

            val framePos = input.position()
            var peak = 0f
            for (c in 0 until channels) {
                val s = abs(input.getShort(framePos + c * 2).toInt() / 32768f * currentGain)
                if (s > peak) peak = s
            }
            envelope = if (peak > envelope) attack * envelope + (1 - attack) * peak else release * envelope + (1 - release) * peak
            val needed = limiterGainFor(envelope, threshold, knee)
            limiterGain = if (needed < limiterGain) 0.15f * limiterGain + 0.85f * needed else 0.98f * limiterGain + 0.02f * needed

            val finalGain = currentGain * limiterGain
            for (c in 0 until channels) {
                val sample = input.short.toInt() / 32768f
                val boosted = sample * finalGain
                val clipped = AudioBoost.softClip(boosted)
                output.putShort((clipped.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            }
        }
        input.order(inOrder)
        output.order(outOrder)
    }

    private fun limiterGainFor(level: Float, threshold: Float, knee: Float): Float {
        if (level <= 0.0001f) return 1f
        val kneeStart = threshold - knee / 2f
        val kneeEnd = threshold + knee / 2f
        return when {
            level <= kneeStart -> 1f
            level >= kneeEnd -> (threshold / level).coerceIn(0.05f, 1f)
            else -> {
                // soft knee region: interpolate compression ratio smoothly
                val x = (level - kneeStart) / knee
                val compressed = kneeStart + (level - kneeStart) * (1f - 0.7f * x)
                (compressed / level).coerceIn(0.05f, 1f)
            }
        }
    }
}

class AudioBoostPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("audio_boost_prefs", Context.MODE_PRIVATE)

    fun boostPercent(): Int = AudioBoost.clampPercent(prefs.getInt("boost_percent", 100))
    fun setBoostPercent(percent: Int) {
        prefs.edit().putInt("boost_percent", AudioBoost.clampPercent(percent)).apply()
    }
}
