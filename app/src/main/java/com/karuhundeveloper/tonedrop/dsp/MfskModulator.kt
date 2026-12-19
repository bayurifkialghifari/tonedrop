package com.karuhundeveloper.tonedrop.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Generates 48 kHz 16-FSK PCM audio with a linear chirp preamble and raised-cosine pulse shaping.
 */
object MfskModulator {

    private const val PEAK_AMPLITUDE = 0.85

    /**
     * Generates a unit-norm (`||c||_2 = 1`) linear up-chirp template for [profile].
     * Shared identically between modulator and demodulator matched filter.
     */
    fun buildChirpTemplate(profile: ModemProfile): FloatArray {
        val len = ModemProfile.CHIRP_SAMPLES
        val fs = ModemProfile.SAMPLE_RATE.toDouble()
        val f0 = (profile.toneBins.first() - 1) * ModemProfile.BIN_WIDTH_HZ
        val f1 = (profile.toneBins.last() + 1) * ModemProfile.BIN_WIDTH_HZ
        val duration = len / fs
        val slope = (f1 - f0) / duration
        val taper = len / 10

        val out = FloatArray(len)
        var energy = 0.0
        for (n in 0 until len) {
            val t = n / fs
            val phase = 2.0 * PI * (f0 * t + 0.5 * slope * t * t)
            val env = when {
                n < taper -> 0.5 * (1.0 - cos(PI * n / taper))
                n >= len - taper -> 0.5 * (1.0 - cos(PI * (len - 1 - n) / taper))
                else -> 1.0
            }
            val sample = sin(phase) * env
            out[n] = sample.toFloat()
            energy += sample * sample
        }
        val norm = kotlin.math.sqrt(energy).coerceAtLeast(1e-12)
        for (n in 0 until len) {
            out[n] = (out[n] / norm).toFloat()
        }
        return out
    }

    /**
     * Generates an unnormalized linear up-chirp scaled to [PEAK_AMPLITUDE] for speaker output.
     */
    private fun buildTxChirp(profile: ModemProfile): FloatArray {
        val unit = buildChirpTemplate(profile)
        var maxAbs = 0f
        for (v in unit) {
            val a = kotlin.math.abs(v)
            if (a > maxAbs) maxAbs = a
        }
        val gain = if (maxAbs > 0f) (PEAK_AMPLITUDE / maxAbs).toFloat() else 0f
        return FloatArray(unit.size) { unit[it] * gain }
    }

    /**
     * Modulates [payload] using [profile] into normalized float samples in `[-1, 1]`.
     */
    fun modulateToFloats(payload: ByteArray, profile: ModemProfile): FloatArray {
        val frame = PacketCodec.encode(payload, profile)
        return modulateFrameToFloats(frame)
    }

    fun modulateFrameToFloats(frame: EncodedFrame): FloatArray {
        val bytes = frame.toCombinedBytes()
        val symbolCount = bytes.size * ModemProfile.SYMBOLS_PER_BYTE
        val totalSamples = ModemProfile.CHIRP_SAMPLES +
            ModemProfile.GAP_SAMPLES +
            symbolCount * ModemProfile.SYMBOL_TOTAL_SAMPLES +
            ModemProfile.TAIL_SAMPLES

        val out = FloatArray(totalSamples)
        val chirp = buildTxChirp(frame.profile)
        System.arraycopy(chirp, 0, out, 0, chirp.size)

        var cursor = ModemProfile.CHIRP_SAMPLES + ModemProfile.GAP_SAMPLES
        val toneBins = frame.profile.toneBins
        val ramp = ModemProfile.RAMP_SAMPLES
        val activeLen = ModemProfile.SYMBOL_FFT_SIZE
        val totalSym = ModemProfile.SYMBOL_TOTAL_SAMPLES
        val twoPiOverFs = 2.0 * PI / ModemProfile.SAMPLE_RATE

        for (b in bytes) {
            val unsigned = b.toInt() and 0xFF
            val hi = (unsigned ushr 4) and 0x0F
            val lo = unsigned and 0x0F

            writeToneSymbol(out, cursor, toneBins[hi] * ModemProfile.BIN_WIDTH_HZ, activeLen, ramp, twoPiOverFs)
            cursor += totalSym
            writeToneSymbol(out, cursor, toneBins[lo] * ModemProfile.BIN_WIDTH_HZ, activeLen, ramp, twoPiOverFs)
            cursor += totalSym
        }
        return out
    }

    /**
     * Modulates [payload] into 16-bit signed PCM samples suitable for Android `AudioTrack`.
     */
    fun modulateToPcm16(payload: ByteArray, profile: ModemProfile): ShortArray {
        val floats = modulateToFloats(payload, profile)
        return ShortArray(floats.size) { i ->
            (floats[i] * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private fun writeToneSymbol(
        out: FloatArray,
        offset: Int,
        freqHz: Double,
        activeLen: Int,
        rampLen: Int,
        twoPiOverFs: Double,
    ) {
        val omega = freqHz * twoPiOverFs
        for (n in 0 until activeLen) {
            val env = when {
                n < rampLen -> 0.5 * (1.0 - cos(PI * n / rampLen))
                n >= activeLen - rampLen -> 0.5 * (1.0 - cos(PI * (activeLen - 1 - n) / rampLen))
                else -> 1.0
            }
            out[offset + n] = (PEAK_AMPLITUDE * env * sin(omega * n)).toFloat()
        }
    }
}
